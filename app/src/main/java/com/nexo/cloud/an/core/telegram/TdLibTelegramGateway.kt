package com.nexo.cloud.an.core.telegram

import android.content.Context
import android.os.Build
import com.nexo.cloud.an.BuildConfig
import com.nexo.cloud.an.core.model.MediaCategory
import com.nexo.cloud.an.core.model.PeerType
import com.nexo.cloud.an.core.model.StoragePeer
import com.nexo.cloud.an.core.model.TelegramAuthState
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeout
import org.drinkless.tdlib.Client
import org.drinkless.tdlib.TdApi
import java.io.File
import java.security.SecureRandom
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import kotlin.coroutines.resume

class TdLibTelegramGateway(private val context: Context) : TelegramGateway {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _authState = MutableStateFlow<TelegramAuthState>(TelegramAuthState.Uninitialized)
    override val authState: StateFlow<TelegramAuthState> = _authState.asStateFlow()

    private val _availablePeers = MutableStateFlow<List<StoragePeer>>(emptyList())
    override val availablePeers: StateFlow<List<StoragePeer>> = _availablePeers.asStateFlow()

    private val _fileProgressEvents = MutableSharedFlow<TelegramFileProgress>(
        extraBufferCapacity = 256,
        onBufferOverflow = BufferOverflow.DROP_OLDEST
    )
    override val fileProgressEvents: Flow<TelegramFileProgress> = _fileProgressEvents.asSharedFlow()

    private val _deletedMessagesEvents = MutableSharedFlow<Pair<Long, List<Long>>>(
        extraBufferCapacity = 64,
        onBufferOverflow = BufferOverflow.DROP_OLDEST
    )
    override val deletedMessagesEvents: Flow<Pair<Long, List<Long>>> = _deletedMessagesEvents.asSharedFlow()

    private var client: Client? = null
    private val pendingDownloadWaiters = ConcurrentHashMap<Int, CompletableDeferred<Result<String>>>()
    private val pendingSendWaiters = ConcurrentHashMap<Long, CompletableDeferred<Result<TelegramUploadedMessage>>>()
    private val pendingSendFileIds = ConcurrentHashMap<Long, Int>()

    private val apiId: Int
        get() = BuildConfig.API_ID.trim().toIntOrNull() ?: 0

    private val apiHash: String
        get() = BuildConfig.API_HASH.trim()

    private val hasValidCredentials: Boolean
        get() = apiId > 0 && apiHash.isNotBlank() && apiHash != "YOUR_TELEGRAM_API_HASH"

    @Synchronized
    override fun initialize() {
        if (client != null) return
        if (!hasValidCredentials) {
            _authState.value = TelegramAuthState.MissingCredentials
            return
        }
        runCatching {
            val created = Client.create(
                { obj -> handleUpdate(obj) },
                { /* suppress noisy native update log exceptions */ },
                { /* suppress default handler errors */ }
            )
            client = created
            created.send(TdApi.SetLogVerbosityLevel(1)) { }
        }.onFailure { err ->
            _authState.value = TelegramAuthState.Error(err.message ?: "TDLib initialization failed")
        }
    }

    private fun handleUpdate(obj: TdApi.Object) {
        when (obj) {
            is TdApi.UpdateAuthorizationState -> {
                scope.launch { handleAuthorizationState(obj.authorizationState) }
            }
            is TdApi.UpdateFile -> {
                val f = obj.file
                val progress = TelegramFileProgress(
                    telegramFileId = f.id,
                    isDownloading = f.local.isDownloadingActive,
                    isUploading = f.remote.isUploadingActive,
                    isDownloadCompleted = f.local.isDownloadingCompleted,
                    isUploadCompleted = f.remote.isUploadingCompleted,
                    transferredBytes = if (f.remote.isUploadingActive || f.remote.isUploadingCompleted) {
                        f.remote.uploadedSize
                    } else {
                        f.local.downloadedSize
                    },
                    totalBytes = maxOf(f.size, f.expectedSize),
                    localPath = f.local.path.takeIf { it.isNotBlank() }
                )
                _fileProgressEvents.tryEmit(progress)
                if (f.local.isDownloadingCompleted && f.local.path.isNotBlank()) {
                    pendingDownloadWaiters.remove(f.id)?.complete(Result.success(f.local.path))
                }
            }
            is TdApi.UpdateMessageSendSucceeded -> {
                val msg = obj.message
                val oldId = obj.oldMessageId
                val media = extractRemoteMedia(msg)
                val uploaded = TelegramUploadedMessage(
                    telegramPeerId = msg.chatId,
                    telegramMessageId = msg.id,
                    telegramFileId = media?.telegramFileId ?: (pendingSendFileIds[oldId] ?: 0),
                    uploadedAtMillis = msg.date.toLong() * 1000L,
                    finalFileSize = media?.fileSize ?: 0L,
                    thumbnailFileId = media?.thumbnailFileId,
                    durationSec = media?.durationSec,
                    width = media?.width,
                    height = media?.height,
                    localPathIfCached = media?.localPathIfCached
                )
                pendingSendFileIds.remove(oldId)
                pendingSendWaiters.remove(oldId)?.complete(Result.success(uploaded))
            }
            is TdApi.UpdateMessageSendFailed -> {
                val oldId = obj.oldMessageId
                pendingSendFileIds.remove(oldId)
                val reason = obj.error?.message ?: "Send failed (${obj.error?.code ?: -1})"
                pendingSendWaiters.remove(oldId)?.complete(Result.failure(IllegalStateException(reason)))
            }
            is TdApi.UpdateDeleteMessages -> {
                if (obj.isPermanent) {
                    _deletedMessagesEvents.tryEmit(obj.chatId to obj.messageIds.toList())
                }
            }
        }
    }

    private suspend fun handleAuthorizationState(state: TdApi.AuthorizationState) {
        when (state) {
            is TdApi.AuthorizationStateWaitTdlibParameters -> {
                val params = TdApi.SetTdlibParameters().apply {
                    useTestDc = false
                    databaseDirectory = File(context.filesDir, "tdlib_db").apply { mkdirs() }.absolutePath
                    filesDirectory = File(context.filesDir, "tdlib_files").apply { mkdirs() }.absolutePath
                    databaseEncryptionKey = getOrCreateDatabaseKey()
                    useFileDatabase = true
                    useChatInfoDatabase = true
                    useMessageDatabase = true
                    useSecretChats = false
                    apiId = this@TdLibTelegramGateway.apiId
                    apiHash = this@TdLibTelegramGateway.apiHash
                    systemLanguageCode = Locale.getDefault().language.ifBlank { "en" }
                    deviceModel = Build.MODEL ?: "Android"
                    systemVersion = Build.VERSION.RELEASE ?: "14"
                    applicationVersion = BuildConfig.VERSION_NAME
                }
                sendRaw(params)
            }
            is TdApi.AuthorizationStateWaitPhoneNumber -> {
                _authState.value = TelegramAuthState.WaitPhoneNumber
            }
            is TdApi.AuthorizationStateWaitCode -> {
                _authState.value = TelegramAuthState.WaitCode(state.codeInfo?.type?.toString())
            }
            is TdApi.AuthorizationStateWaitPassword -> {
                _authState.value = TelegramAuthState.WaitPassword
            }
            is TdApi.AuthorizationStateReady -> {
                val meRes = sendRaw(TdApi.GetMe())
                val me = meRes.getOrNull() as? TdApi.User
                if (me != null) {
                    val fullName = listOf(me.firstName, me.lastName).filter { it.isNotBlank() }.joinToString(" ")
                    val username = me.usernames?.activeUsernames?.firstOrNull()
                    _authState.value = TelegramAuthState.Connected(
                        userId = me.id,
                        displayName = fullName.ifBlank { "Telegram User" },
                        username = username
                    )
                    refreshPeers()
                } else {
                    _authState.value = TelegramAuthState.Connected(0L, "Telegram User", null)
                }
            }
            is TdApi.AuthorizationStateLoggingOut -> {
                _authState.value = TelegramAuthState.LoggingOut
            }
            is TdApi.AuthorizationStateClosed -> {
                client = null
                _availablePeers.value = emptyList()
                _authState.value = TelegramAuthState.WaitPhoneNumber
                initialize()
            }
            else -> Unit
        }
    }

    private fun getOrCreateDatabaseKey(): ByteArray {
        val prefs = context.getSharedPreferences("nexo_td_sec", Context.MODE_PRIVATE)
        val existing = prefs.getString("db_k", null)
        if (!existing.isNullOrBlank()) {
            return existing.chunked(2).map { it.toInt(16).toByte() }.toByteArray()
        }
        val bytes = ByteArray(32)
        SecureRandom().nextBytes(bytes)
        val hex = bytes.joinToString("") { "%02x".format(it) }
        prefs.edit().putString("db_k", hex).apply()
        return bytes
    }

    private suspend fun sendRaw(function: TdApi.Function<*>): Result<TdApi.Object> {
        val c = client ?: return Result.failure(IllegalStateException("TDLib not initialized"))
        return suspendCancellableCoroutine { cont ->
            c.send(function) { obj ->
                if (!cont.isActive) return@send
                if (obj is TdApi.Error) {
                    cont.resume(Result.failure(IllegalStateException(obj.message ?: "TDLib error ${obj.code}")))
                } else {
                    cont.resume(Result.success(obj))
                }
            }
        }
    }

    override suspend fun sendPhoneNumber(phone: String): Result<Unit> {
        if (!hasValidCredentials) return Result.failure(IllegalStateException("Missing API_ID / API_HASH"))
        initialize()
        val settings = TdApi.PhoneNumberAuthenticationSettings()
        return sendRaw(TdApi.SetAuthenticationPhoneNumber(phone.trim(), settings)).map { }
    }

    override suspend fun checkAuthCode(code: String): Result<Unit> {
        return sendRaw(TdApi.CheckAuthenticationCode(code.trim())).map { }
    }

    override suspend fun checkPassword(password: String): Result<Unit> {
        return sendRaw(TdApi.CheckAuthenticationPassword(password)).map { }
    }

    override suspend fun logout(): Result<Unit> {
        return sendRaw(TdApi.LogOut()).map { }
    }

    private suspend fun preloadChatList(chatList: TdApi.ChatList) {
        repeat(5) {
            val res = sendRaw(TdApi.LoadChats(chatList, 100))
            if (res.isFailure) return
        }
    }

    override suspend fun refreshPeers(): List<StoragePeer> {
        val resultPeers = mutableListOf<StoragePeer>()
        var savedChatId: Long? = null
        val meObj = sendRaw(TdApi.GetMe()).getOrNull() as? TdApi.User
        if (meObj != null) {
            val savedChat = sendRaw(TdApi.CreatePrivateChat(meObj.id, false)).getOrNull() as? TdApi.Chat
            if (savedChat != null) {
                savedChatId = savedChat.id
                resultPeers.add(
                    StoragePeer(
                        peerId = savedChat.id,
                        title = "Saved Messages",
                        type = PeerType.SAVED_MESSAGES,
                        username = meObj.usernames?.activeUsernames?.firstOrNull()
                    )
                )
            }
        }

        preloadChatList(TdApi.ChatListMain())
        preloadChatList(TdApi.ChatListArchive())

        val candidateChatIds = LinkedHashSet<Long>()
        val mainChats = sendRaw(TdApi.GetChats(TdApi.ChatListMain(), 100)).getOrNull() as? TdApi.Chats
        mainChats?.chatIds?.forEach { candidateChatIds.add(it) }
        val archiveChats = sendRaw(TdApi.GetChats(TdApi.ChatListArchive(), 100)).getOrNull() as? TdApi.Chats
        archiveChats?.chatIds?.forEach { candidateChatIds.add(it) }

        val privateChannels = mutableListOf<StoragePeer>()
        for (chatId in candidateChatIds) {
            if (chatId == savedChatId) continue
            val chat = sendRaw(TdApi.GetChat(chatId)).getOrNull() as? TdApi.Chat ?: continue
            val type = chat.type
            if (type is TdApi.ChatTypeSupergroup && type.isChannel) {
                val sg = sendRaw(TdApi.GetSupergroup(type.supergroupId)).getOrNull() as? TdApi.Supergroup
                val isCreator = sg?.status is TdApi.ChatMemberStatusCreator
                val activeUsernames = sg?.usernames?.activeUsernames?.toList()
                if (isCreatorOwnedPrivateChannel(type.isChannel, isCreator, activeUsernames)) {
                    privateChannels.add(
                        StoragePeer(
                            peerId = chat.id,
                            title = chat.title.ifBlank { "Private Channel" },
                            type = PeerType.PRIVATE_CHANNEL,
                            username = null
                        )
                    )
                }
            }
        }

        resultPeers.addAll(privateChannels.sortedBy { it.title.lowercase() })
        _availablePeers.value = resultPeers
        return resultPeers
    }

    override suspend fun createPrivateStorageChannel(
        title: String,
        description: String
    ): Result<StoragePeer> {
        val cleanTitle = title.trim()
        if (cleanTitle.isEmpty()) {
            return Result.failure(IllegalArgumentException("Channel name cannot be empty"))
        }
        val req = TdApi.CreateNewSupergroupChat(
            cleanTitle,
            false, // isForum
            true,  // isChannel
            description.trim(),
            null,  // location
            0,     // messageAutoDeleteTime
            false  // forImport
        )
        val res = sendRaw(req)
        if (res.isFailure) {
            return Result.failure(res.exceptionOrNull() ?: IllegalStateException("Unable to create channel"))
        }
        val chat = res.getOrNull() as? TdApi.Chat
            ?: return Result.failure(IllegalStateException("Unexpected channel response"))
        val created = StoragePeer(
            peerId = chat.id,
            title = chat.title.ifBlank { cleanTitle },
            type = PeerType.PRIVATE_CHANNEL,
            username = null
        )
        val refreshed = refreshPeers()
        if (refreshed.none { it.peerId == created.peerId }) {
            _availablePeers.value = refreshed + created
        }
        return Result.success(created)
    }

    override suspend fun fetchHistoryBatch(
        peerId: Long,
        fromMessageId: Long,
        limit: Int
    ): Result<List<TelegramRemoteMedia>> {
        val res = sendRaw(TdApi.GetChatHistory(peerId, fromMessageId, 0, limit, false))
        return res.map { obj ->
            val messages = (obj as? TdApi.Messages)?.messages ?: emptyArray()
            messages.mapNotNull { extractRemoteMedia(it) }
        }
    }

    override suspend fun verifyMessageExists(peerId: Long, messageId: Long): Boolean {
        val res = sendRaw(TdApi.GetMessage(peerId, messageId))
        return res.isSuccess && res.getOrNull() is TdApi.Message
    }

    override suspend fun retrieveMessageMedia(peerId: Long, messageId: Long): Result<TelegramRemoteMedia> {
        val res = sendRaw(TdApi.GetMessage(peerId, messageId))
        return res.mapCatching { obj ->
            val msg = obj as? TdApi.Message ?: error("Message not found")
            extractRemoteMedia(msg) ?: error("Message has no supported media")
        }
    }

    override suspend fun downloadTelegramFile(tdFileId: Int, priority: Int): Result<String> {
        if (tdFileId == 0) return Result.failure(IllegalArgumentException("Invalid Telegram file id"))
        val deferred = CompletableDeferred<Result<String>>()
        pendingDownloadWaiters[tdFileId] = deferred
        val initialRes = sendRaw(TdApi.DownloadFile(tdFileId, priority, 0, 0, false))
        val initialFile = initialRes.getOrNull() as? TdApi.File
        if (initialRes.isFailure) {
            pendingDownloadWaiters.remove(tdFileId)
            return Result.failure(initialRes.exceptionOrNull() ?: IllegalStateException("Download failed"))
        }
        if (initialFile != null && initialFile.local.isDownloadingCompleted && initialFile.local.path.isNotBlank()) {
            pendingDownloadWaiters.remove(tdFileId)
            return Result.success(initialFile.local.path)
        }
        return runCatching {
            withTimeout(15 * 60 * 1000L) {
                deferred.await().getOrThrow()
            }
        }.also {
            pendingDownloadWaiters.remove(tdFileId)
        }
    }

    override suspend fun cancelTelegramDownload(tdFileId: Int) {
        if (tdFileId != 0) {
            pendingDownloadWaiters.remove(tdFileId)?.complete(Result.failure(IllegalStateException("Cancelled")))
            sendRaw(TdApi.CancelDownloadFile(tdFileId, false))
        }
    }

    override suspend fun uploadMediaToPeer(
        peerId: Long,
        localPath: String,
        fileName: String,
        mimeType: String?,
        caption: String?,
        thumbPath: String?,
        thumbWidth: Int?,
        thumbHeight: Int?,
        durationSec: Int?,
        onTdFileAssigned: (Int) -> Unit
    ): Result<TelegramUploadedMessage> {
        val inputFile = TdApi.InputFileLocal(localPath)
        val inputThumb = thumbPath?.takeIf { File(it).exists() }?.let { path ->
            TdApi.InputThumbnail().apply {
                thumbnail = TdApi.InputFileLocal(path)
                width = thumbWidth ?: 0
                height = thumbHeight ?: 0
            }
        }
        val formattedCaption = caption?.takeIf { it.isNotBlank() }?.let { TdApi.FormattedText(it, null) }
        val inputContent: TdApi.InputMessageContent = when {
            mimeType?.startsWith("image/") == true -> TdApi.InputMessagePhoto().apply {
                photo = TdApi.InputPhoto().apply { this.photo = inputFile }
                this.caption = formattedCaption
            }
            mimeType?.startsWith("video/") == true -> TdApi.InputMessageVideo().apply {
                video = TdApi.InputVideo().apply {
                    this.video = inputFile
                    this.thumbnail = inputThumb
                    this.duration = durationSec ?: 0
                    this.width = thumbWidth ?: 0
                    this.height = thumbHeight ?: 0
                    this.supportsStreaming = true
                }
                this.caption = formattedCaption
            }
            mimeType?.startsWith("audio/") == true -> TdApi.InputMessageAudio().apply {
                audio = TdApi.InputAudio().apply {
                    this.audio = inputFile
                    this.albumCoverThumbnail = inputThumb
                    this.duration = durationSec ?: 0
                    this.title = fileName.substringBeforeLast('.')
                }
                this.caption = formattedCaption
            }
            else -> TdApi.InputMessageDocument().apply {
                document = TdApi.InputDocument().apply {
                    this.document = inputFile
                    this.thumbnail = inputThumb
                }
                this.caption = formattedCaption
            }
        }
        val sendRequest = TdApi.SendMessage().apply {
            chatId = peerId
            inputMessageContent = inputContent
        }
        val initialRes = sendRaw(sendRequest)
        if (initialRes.isFailure) {
            return Result.failure(initialRes.exceptionOrNull() ?: IllegalStateException("Upload initiation failed"))
        }
        val tempMsg = initialRes.getOrNull() as? TdApi.Message
            ?: return Result.failure(IllegalStateException("Unexpected SendMessage response"))

        val tempFileId = extractRemoteMedia(tempMsg)?.telegramFileId ?: 0
        if (tempFileId != 0) {
            pendingSendFileIds[tempMsg.id] = tempFileId
            onTdFileAssigned(tempFileId)
        }

        val deferred = CompletableDeferred<Result<TelegramUploadedMessage>>()
        pendingSendWaiters[tempMsg.id] = deferred

        return runCatching {
            withTimeout(30 * 60 * 1000L) {
                deferred.await().getOrThrow()
            }
        }.also {
            pendingSendWaiters.remove(tempMsg.id)
            pendingSendFileIds.remove(tempMsg.id)
        }
    }

    override suspend fun cancelTelegramUpload(tdFileId: Int, peerId: Long, tempMessageId: Long) {
        if (tdFileId != 0) {
            sendRaw(TdApi.CancelPreliminaryUploadFile(tdFileId))
        }
        if (peerId != 0L && tempMessageId != 0L) {
            pendingSendWaiters.remove(tempMessageId)?.complete(Result.failure(IllegalStateException("Cancelled")))
            sendRaw(TdApi.DeleteMessages(peerId, longArrayOf(tempMessageId), true))
        }
    }

    override suspend fun deleteMessageFromCloud(peerId: Long, messageId: Long): Result<Unit> {
        return sendRaw(TdApi.DeleteMessages(peerId, longArrayOf(messageId), true)).map { }
    }

    override suspend fun findLatestBackupDocument(savedMessagesPeerId: Long): Result<TelegramRemoteMedia?> {
        val searchReq = TdApi.SearchChatMessages().apply {
            chatId = savedMessagesPeerId
            query = "#NexoCloudBackup"
            limit = 10
        }
        return sendRaw(searchReq).map { obj ->
            val found = (obj as? TdApi.FoundChatMessages)?.messages ?: emptyArray()
            found.mapNotNull { extractRemoteMedia(it) }
                .firstOrNull { it.fileName.contains("nexocloud_metadata_backup", ignoreCase = true) }
        }
    }

    private fun extractRemoteMedia(msg: TdApi.Message): TelegramRemoteMedia? {
        val uploadedAt = msg.date.toLong() * 1000L
        return when (val c = msg.content) {
            is TdApi.MessagePhoto -> {
                val best = c.photo.sizes.maxByOrNull { it.width * it.height } ?: return null
                val thumb = c.photo.sizes.minByOrNull { it.width * it.height }
                val caption = c.caption.text.takeIf { it.isNotBlank() }
                TelegramRemoteMedia(
                    telegramPeerId = msg.chatId,
                    telegramMessageId = msg.id,
                    telegramFileId = best.photo.id,
                    thumbnailFileId = thumb?.photo?.id,
                    fileName = "IMG_${msg.id}.jpg",
                    mimeType = "image/jpeg",
                    fileSize = maxOf(best.photo.size, best.photo.expectedSize),
                    category = MediaCategory.PHOTO,
                    uploadedAtMillis = uploadedAt,
                    width = best.width,
                    height = best.height,
                    caption = caption,
                    localPathIfCached = best.photo.local.path.takeIf { best.photo.local.isDownloadingCompleted }
                )
            }
            is TdApi.MessageVideo -> {
                val v = c.video
                val name = v.fileName.ifBlank { "VID_${msg.id}.mp4" }
                TelegramRemoteMedia(
                    telegramPeerId = msg.chatId,
                    telegramMessageId = msg.id,
                    telegramFileId = v.video.id,
                    thumbnailFileId = v.thumbnail?.file?.id,
                    fileName = name,
                    mimeType = v.mimeType.ifBlank { "video/mp4" },
                    fileSize = maxOf(v.video.size, v.video.expectedSize),
                    category = MediaCategory.VIDEO,
                    uploadedAtMillis = uploadedAt,
                    durationSec = v.duration,
                    width = v.width,
                    height = v.height,
                    caption = c.caption.text.takeIf { it.isNotBlank() },
                    localPathIfCached = v.video.local.path.takeIf { v.video.local.isDownloadingCompleted }
                )
            }
            is TdApi.MessageDocument -> {
                val d = c.document
                val name = d.fileName.ifBlank { "DOC_${msg.id}" }
                val mime = d.mimeType.ifBlank { guessMimeFromName(name) }
                TelegramRemoteMedia(
                    telegramPeerId = msg.chatId,
                    telegramMessageId = msg.id,
                    telegramFileId = d.document.id,
                    thumbnailFileId = d.thumbnail?.file?.id,
                    fileName = name,
                    mimeType = mime,
                    fileSize = maxOf(d.document.size, d.document.expectedSize),
                    category = categorizeFile(name, mime),
                    uploadedAtMillis = uploadedAt,
                    caption = c.caption.text.takeIf { it.isNotBlank() },
                    localPathIfCached = d.document.local.path.takeIf { d.document.local.isDownloadingCompleted }
                )
            }
            is TdApi.MessageAudio -> {
                val a = c.audio
                val name = a.fileName.ifBlank { "${a.title.ifBlank { "Audio_${msg.id}" }}.mp3" }
                TelegramRemoteMedia(
                    telegramPeerId = msg.chatId,
                    telegramMessageId = msg.id,
                    telegramFileId = a.audio.id,
                    thumbnailFileId = a.albumCoverThumbnail?.file?.id,
                    fileName = name,
                    mimeType = a.mimeType.ifBlank { "audio/mpeg" },
                    fileSize = maxOf(a.audio.size, a.audio.expectedSize),
                    category = MediaCategory.AUDIO,
                    uploadedAtMillis = uploadedAt,
                    durationSec = a.duration,
                    caption = c.caption.text.takeIf { it.isNotBlank() },
                    localPathIfCached = a.audio.local.path.takeIf { a.audio.local.isDownloadingCompleted }
                )
            }
            is TdApi.MessageAnimation -> {
                val anim = c.animation
                val name = anim.fileName.ifBlank { "ANIM_${msg.id}.mp4" }
                TelegramRemoteMedia(
                    telegramPeerId = msg.chatId,
                    telegramMessageId = msg.id,
                    telegramFileId = anim.animation.id,
                    thumbnailFileId = anim.thumbnail?.file?.id,
                    fileName = name,
                    mimeType = anim.mimeType.ifBlank { "video/mp4" },
                    fileSize = maxOf(anim.animation.size, anim.animation.expectedSize),
                    category = MediaCategory.VIDEO,
                    uploadedAtMillis = uploadedAt,
                    durationSec = anim.duration,
                    width = anim.width,
                    height = anim.height,
                    caption = c.caption.text.takeIf { it.isNotBlank() },
                    localPathIfCached = anim.animation.local.path.takeIf { anim.animation.local.isDownloadingCompleted }
                )
            }
            is TdApi.MessageVoiceNote -> {
                val vn = c.voiceNote
                TelegramRemoteMedia(
                    telegramPeerId = msg.chatId,
                    telegramMessageId = msg.id,
                    telegramFileId = vn.voice.id,
                    thumbnailFileId = null,
                    fileName = "Voice_${msg.id}.ogg",
                    mimeType = vn.mimeType.ifBlank { "audio/ogg" },
                    fileSize = maxOf(vn.voice.size, vn.voice.expectedSize),
                    category = MediaCategory.AUDIO,
                    uploadedAtMillis = uploadedAt,
                    durationSec = vn.duration,
                    caption = c.caption.text.takeIf { it.isNotBlank() },
                    localPathIfCached = vn.voice.local.path.takeIf { vn.voice.local.isDownloadingCompleted }
                )
            }
            else -> null
        }
    }

    companion object {
        fun guessMimeFromName(name: String): String {
            return when (name.substringAfterLast('.', "").lowercase()) {
                "jpg", "jpeg" -> "image/jpeg"
                "png" -> "image/png"
                "webp" -> "image/webp"
                "mp4", "mkv", "mov" -> "video/mp4"
                "pdf" -> "application/pdf"
                "zip", "rar", "7z", "tar", "gz" -> "application/zip"
                "mp3", "m4a", "wav", "ogg", "flac" -> "audio/mpeg"
                else -> "application/octet-stream"
            }
        }

        fun categorizeFile(name: String, mime: String?): MediaCategory {
            val ext = name.substringAfterLast('.', "").lowercase()
            return when {
                mime?.startsWith("image/") == true || ext in listOf("jpg", "jpeg", "png", "webp", "heic", "gif") -> MediaCategory.PHOTO
                mime?.startsWith("video/") == true || ext in listOf("mp4", "mkv", "mov", "avi", "webm") -> MediaCategory.VIDEO
                mime?.startsWith("audio/") == true || ext in listOf("mp3", "m4a", "wav", "ogg", "flac", "aac") -> MediaCategory.AUDIO
                ext in listOf("zip", "rar", "7z", "tar", "gz", "bz2") || mime?.contains("zip") == true -> MediaCategory.ARCHIVE
                ext in listOf("pdf", "doc", "docx", "xls", "xlsx", "ppt", "pptx", "txt", "md", "csv", "json") ||
                    mime?.contains("pdf") == true || mime?.startsWith("text/") == true -> MediaCategory.DOCUMENT
                else -> MediaCategory.OTHER
            }
        }

        fun isCreatorOwnedPrivateChannel(
            isChannel: Boolean,
            isCreator: Boolean,
            activeUsernames: List<String>?
        ): Boolean {
            return isChannel && isCreator && activeUsernames.isNullOrEmpty()
        }
    }
}
