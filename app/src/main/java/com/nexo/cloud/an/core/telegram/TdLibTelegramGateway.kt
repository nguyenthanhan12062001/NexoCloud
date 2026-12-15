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

import com.nexo.cloud.an.core.data.preferences.SettingsStore
import kotlinx.coroutines.flow.first

class TdLibTelegramGateway(
    private val context: Context,
    private val settingsStore: SettingsStore? = null
) : TelegramGateway {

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

    private val _newMessageEvents = MutableSharedFlow<TelegramRemoteMedia>(
        extraBufferCapacity = 64,
        onBufferOverflow = BufferOverflow.DROP_OLDEST
    )
    override val newMessageEvents: Flow<TelegramRemoteMedia> = _newMessageEvents.asSharedFlow()

    private val _isPremiumUser = MutableStateFlow(false)
    override val isPremiumUser: StateFlow<Boolean> = _isPremiumUser.asStateFlow()

    private var client: Client? = null
    private val pendingDownloadWaiters = ConcurrentHashMap<Int, CompletableDeferred<Result<String>>>()
    private val pendingSendWaiters = ConcurrentHashMap<Long, CompletableDeferred<Result<TelegramUploadedMessage>>>()
    private val pendingSendFileIds = ConcurrentHashMap<Long, Int>()
    private val recentlyUploadedByApp = ConcurrentHashMap<String, Long>()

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
                recordAppUploadedMessage(msg.chatId, msg.id)
                val media = extractRemoteMedia(msg)
                val safeCachedPath = media?.localPathIfCached
                    ?.takeIf { !it.contains("upload_staging") && File(it).exists() && File(it).length() > 0L }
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
                    localPathIfCached = safeCachedPath
                )
                pendingSendFileIds.remove(oldId)
                pendingSendWaiters.remove(oldId)?.complete(Result.success(uploaded))
            }
            is TdApi.UpdateMessageSendFailed -> {
                val oldId = obj.oldMessageId
                pendingSendFileIds.remove(oldId)
                val code = obj.error?.code ?: -1
                val reason = obj.error?.message ?: "Send failed ($code)"
                val floodSec = parseFloodWaitSeconds(code, obj.error?.message)
                val ex = if (floodSec != null) {
                    TelegramFloodWaitException(floodSec, reason)
                } else {
                    IllegalStateException(reason)
                }
                pendingSendWaiters.remove(oldId)?.complete(Result.failure(ex))
            }
            is TdApi.UpdateNewMessage -> {
                val msg = obj.message
                if (msg.sendingState == null && !isRecentlyAppUploaded(msg.chatId, msg.id)) {
                    extractRemoteMedia(msg)?.let { _newMessageEvents.tryEmit(it) }
                }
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
                    val isPremium = me.isPremium
                    _isPremiumUser.value = isPremium
                    settingsStore?.setTelegramPremium(isPremium)
                    _authState.value = TelegramAuthState.Connected(
                        userId = me.id,
                        displayName = fullName.ifBlank { "Telegram User" },
                        username = username,
                        isPremium = isPremium
                    )
                    refreshPeers()
                } else {
                    _isPremiumUser.value = false
                    _authState.value = TelegramAuthState.Connected(0L, "Telegram User", null, false)
                }
            }
            is TdApi.AuthorizationStateLoggingOut -> {
                _authState.value = TelegramAuthState.LoggingOut
            }
            is TdApi.AuthorizationStateClosed -> {
                client = null
                _isPremiumUser.value = false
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
                    val msg = obj.message ?: "TDLib error ${obj.code}"
                    val floodSec = parseFloodWaitSeconds(obj.code, obj.message)
                    val ex = if (floodSec != null) {
                        TelegramFloodWaitException(floodSec, msg)
                    } else {
                        IllegalStateException(msg)
                    }
                    cont.resume(Result.failure(ex))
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

        val pinnedSharedIds = settingsStore?.preferences?.first()?.pinnedSharedPeerIds ?: emptySet()
        candidateChatIds.addAll(pinnedSharedIds)

        val privateChannels = mutableListOf<StoragePeer>()
        val sharedGroups = mutableListOf<StoragePeer>()
        for (chatId in candidateChatIds) {
            if (chatId == savedChatId || chatId == 0L) continue
            val chat = sendRaw(TdApi.GetChat(chatId)).getOrNull() as? TdApi.Chat ?: continue
            when (val type = chat.type) {
                is TdApi.ChatTypeSupergroup -> {
                    val sg = sendRaw(TdApi.GetSupergroup(type.supergroupId)).getOrNull() as? TdApi.Supergroup ?: continue
                    val activeUsernames = sg.usernames?.activeUsernames?.toList()
                    if (type.isChannel) {
                        val isCreator = sg.status is TdApi.ChatMemberStatusCreator
                        if (isCreatorOwnedPrivateChannel(true, isCreator, activeUsernames)) {
                            privateChannels.add(
                                StoragePeer(
                                    peerId = chat.id,
                                    title = chat.title.ifBlank { "Private Channel" },
                                    type = PeerType.PRIVATE_CHANNEL,
                                    username = null
                                )
                            )
                        }
                    } else {
                        val isActiveMember = sg.status is TdApi.ChatMemberStatusCreator ||
                            sg.status is TdApi.ChatMemberStatusAdministrator ||
                            sg.status is TdApi.ChatMemberStatusMember
                        if (isActiveMember && activeUsernames.isNullOrEmpty()) {
                            val description = if (pinnedSharedIds.contains(chat.id)) {
                                SHARED_CLOUD_TAG
                            } else {
                                (sendRaw(TdApi.GetSupergroupFullInfo(type.supergroupId)).getOrNull()
                                    as? TdApi.SupergroupFullInfo)?.description
                            }
                            if (
                                isSharedCloudSupergroup(
                                    isChannel = false,
                                    isActiveMember = true,
                                    activeUsernames = activeUsernames,
                                    description = description,
                                    chatId = chat.id,
                                    pinnedSharedPeerIds = pinnedSharedIds
                                )
                            ) {
                                sharedGroups.add(
                                    StoragePeer(
                                        peerId = chat.id,
                                        title = chat.title.ifBlank { "Shared Cloud" },
                                        type = PeerType.SHARED_GROUP,
                                        username = null
                                    )
                                )
                            }
                        }
                    }
                }
                is TdApi.ChatTypeBasicGroup -> {
                    if (pinnedSharedIds.contains(chat.id)) {
                        sharedGroups.add(
                            StoragePeer(
                                peerId = chat.id,
                                title = chat.title.ifBlank { "Shared Cloud" },
                                type = PeerType.SHARED_GROUP,
                                username = null
                            )
                        )
                    }
                }
                else -> Unit
            }
        }

        resultPeers.addAll(privateChannels.sortedBy { it.title.lowercase() })
        resultPeers.addAll(sharedGroups.sortedBy { it.title.lowercase() })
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

    override suspend fun createSharedCloudGroup(title: String): Result<StoragePeer> {
        val cleanTitle = title.trim()
        if (cleanTitle.isEmpty()) {
            return Result.failure(IllegalArgumentException("Shared Cloud name cannot be empty"))
        }
        val req = TdApi.CreateNewSupergroupChat(
            cleanTitle,
            false,          // isForum
            false,          // isChannel = false -> Private Supergroup where members can upload/download
            SHARED_CLOUD_TAG,
            null,           // location
            0,              // messageAutoDeleteTime
            false           // forImport
        )
        val res = sendRaw(req)
        if (res.isFailure) {
            return Result.failure(res.exceptionOrNull() ?: IllegalStateException("Unable to create Shared Cloud group"))
        }
        val chat = res.getOrNull() as? TdApi.Chat
            ?: return Result.failure(IllegalStateException("Unexpected group response"))

        // Ensure all members can upload media & documents and sync pinned metadata
        runCatching {
            val perms = TdApi.ChatPermissions().apply {
                canSendBasicMessages = true
                canSendAudios = true
                canSendDocuments = true
                canSendPhotos = true
                canSendVideos = true
                canSendVideoNotes = true
                canSendVoiceNotes = true
                canSendPolls = false
                canSendOtherMessages = true
                canAddLinkPreviews = true
                canReactToMessages = true
                canEditTag = false
                canChangeInfo = false
                canInviteUsers = true
                canPinMessages = true
                canCreateTopics = false
            }
            sendRaw(TdApi.SetChatPermissions(chat.id, perms))
        }

        settingsStore?.addPinnedSharedPeer(chat.id)
        val created = StoragePeer(
            peerId = chat.id,
            title = chat.title.ifBlank { cleanTitle },
            type = PeerType.SHARED_GROUP,
            username = null
        )
        val refreshed = refreshPeers()
        if (refreshed.none { it.peerId == created.peerId }) {
            _availablePeers.value = refreshed + created
        }
        return Result.success(created)
    }

    override suspend fun joinSharedCloudByInviteLink(inviteLink: String): Result<StoragePeer> {
        val raw = inviteLink.trim()
        if (raw.isEmpty()) {
            return Result.failure(IllegalArgumentException("Invite link cannot be empty"))
        }
        val normalized = if (raw.startsWith("http://", ignoreCase = true) || raw.startsWith("https://", ignoreCase = true)) {
            raw
        } else if (raw.startsWith("t.me/", ignoreCase = true) || raw.startsWith("telegram.me/", ignoreCase = true)) {
            "https://$raw"
        } else {
            raw
        }

        val checkRes = sendRaw(TdApi.CheckChatInviteLink(normalized))
        val info = checkRes.getOrNull() as? TdApi.ChatInviteLinkInfo
        if (info != null) {
            if (info.type is TdApi.InviteLinkChatTypeChannel) {
                return Result.failure(IllegalStateException("This invite link points to a read-only channel, not a Shared Cloud group"))
            }
            if (info.chatId != 0L) {
                settingsStore?.addPinnedSharedPeer(info.chatId)
                val chat = sendRaw(TdApi.GetChat(info.chatId)).getOrNull() as? TdApi.Chat
                val joined = StoragePeer(
                    peerId = info.chatId,
                    title = chat?.title?.ifBlank { info.title } ?: info.title.ifBlank { "Shared Cloud" },
                    type = PeerType.SHARED_GROUP,
                    username = null
                )
                refreshPeers()
                return Result.success(joined)
            }
        }

        val joinRes = sendRaw(TdApi.JoinChatByInviteLink(normalized))
        if (joinRes.isFailure) {
            return Result.failure(joinRes.exceptionOrNull() ?: IllegalStateException("Unable to join Shared Cloud"))
        }
        val joinObj = joinRes.getOrNull()
        return when (joinObj) {
            is TdApi.ChatJoinResultSuccess -> {
                val chatId = joinObj.chatId
                settingsStore?.addPinnedSharedPeer(chatId)
                val chat = sendRaw(TdApi.GetChat(chatId)).getOrNull() as? TdApi.Chat
                val peer = StoragePeer(
                    peerId = chatId,
                    title = chat?.title?.ifBlank { info?.title ?: "Shared Cloud" } ?: "Shared Cloud",
                    type = PeerType.SHARED_GROUP,
                    username = null
                )
                val refreshed = refreshPeers()
                if (refreshed.none { it.peerId == peer.peerId }) {
                    _availablePeers.value = refreshed + peer
                }
                Result.success(peer)
            }
            is TdApi.ChatJoinResultRequestSent -> {
                Result.failure(IllegalStateException("Join request sent — please wait for group admin approval"))
            }
            else -> {
                Result.failure(IllegalStateException("Unable to join via this invite link"))
            }
        }
    }

    override suspend fun getOrCreateInviteLink(peerId: Long): Result<String> {
        val chat = sendRaw(TdApi.GetChat(peerId)).getOrNull() as? TdApi.Chat
            ?: return Result.failure(IllegalStateException("Chat not found"))
        val type = chat.type
        if (type is TdApi.ChatTypeSupergroup) {
            val full = sendRaw(TdApi.GetSupergroupFullInfo(type.supergroupId)).getOrNull() as? TdApi.SupergroupFullInfo
            val existing = full?.inviteLink
            if (existing != null && !existing.isRevoked && !existing.createsJoinRequest && existing.inviteLink.isNotBlank()) {
                return Result.success(existing.inviteLink)
            }
        }
        val created = sendRaw(TdApi.CreateChatInviteLink(peerId, "NexoCloud Shared", 0, 0, false))
        return created.mapCatching { obj ->
            val link = obj as? TdApi.ChatInviteLink ?: error("Unable to create invite link")
            link.inviteLink.takeIf { it.isNotBlank() } ?: error("Empty invite link returned")
        }
    }

    override suspend fun getPinnedMessageMedia(peerId: Long): Result<TelegramRemoteMedia?> {
        val res = sendRaw(TdApi.GetChatPinnedMessage(peerId))
        if (res.isFailure) {
            val msg = res.exceptionOrNull()?.message.orEmpty()
            if (msg.contains("not found", ignoreCase = true) || msg.contains("404")) {
                return Result.success(null)
            }
            return Result.failure(res.exceptionOrNull() ?: IllegalStateException("Failed to inspect pinned message"))
        }
        val pinned = res.getOrNull() as? TdApi.Message ?: return Result.success(null)
        val media = extractRemoteMedia(pinned) ?: return Result.success(null)
        val isMeta = media.fileName.contains("nexocloud_shared_meta", ignoreCase = true) ||
            media.caption?.contains("#NexoCloudSharedMeta", ignoreCase = true) == true
        return Result.success(if (isMeta) media else null)
    }

    override suspend fun pinMessage(peerId: Long, messageId: Long, disableNotification: Boolean): Result<Unit> {
        return sendRaw(TdApi.PinChatMessage(peerId, messageId, disableNotification, false)).map { }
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

    override fun isRecentlyAppUploaded(peerId: Long, messageId: Long): Boolean {
        val key = "$peerId:$messageId"
        val ts = recentlyUploadedByApp[key] ?: return false
        if (System.currentTimeMillis() - ts > 120_000L) {
            recentlyUploadedByApp.remove(key)
            return false
        }
        return true
    }

    private fun recordAppUploadedMessage(peerId: Long, messageId: Long) {
        val now = System.currentTimeMillis()
        recentlyUploadedByApp["$peerId:$messageId"] = now
        if (recentlyUploadedByApp.size > 200) {
            val cutoff = now - 120_000L
            recentlyUploadedByApp.entries.removeIf { it.value < cutoff }
        }
    }

    override suspend fun downloadTelegramFile(tdFileId: Int, priority: Int): Result<String> {
        if (tdFileId == 0) return Result.failure(IllegalArgumentException("Invalid Telegram file id"))

        val currentFile = sendRaw(TdApi.GetFile(tdFileId)).getOrNull() as? TdApi.File
        if (currentFile != null &&
            currentFile.local.isDownloadingCompleted &&
            currentFile.local.path.isNotBlank() &&
            !currentFile.local.path.contains("upload_staging")
        ) {
            val f = File(currentFile.local.path)
            if (f.exists() && f.length() > 0L) {
                return Result.success(currentFile.local.path)
            }
        }

        val syncRes = runCatching {
            withTimeout(15 * 60 * 1000L) {
                sendRaw(TdApi.DownloadFile(tdFileId, priority, 0, 0, true)).getOrThrow()
            }
        }
        if (syncRes.isSuccess) {
            val downloaded = syncRes.getOrNull() as? TdApi.File
            val path = downloaded?.local?.path
            if (downloaded != null &&
                downloaded.local.isDownloadingCompleted &&
                !path.isNullOrBlank() &&
                !path.contains("upload_staging")
            ) {
                val f = File(path)
                if (f.exists() && f.length() > 0L) {
                    return Result.success(path)
                }
            }
            if (downloaded != null && !downloaded.local.canBeDownloaded) {
                return Result.failure(IllegalStateException("File cannot be downloaded from Telegram"))
            }
        } else {
            return Result.failure(syncRes.exceptionOrNull() ?: IllegalStateException("Download failed"))
        }

        return Result.failure(IllegalStateException("Downloaded file not ready on disk"))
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
        sendPhotosAsDocument: Boolean,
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
        val effectiveMime = mimeType
            ?.takeIf { it.isNotBlank() && !it.equals("application/octet-stream", ignoreCase = true) }
            ?: guessMimeFromName(fileName)
        val formattedCaption = caption?.takeIf { it.isNotBlank() }?.let { TdApi.FormattedText(it, null) }
        val inputContent: TdApi.InputMessageContent = when {
            effectiveMime.startsWith("image/") && !sendPhotosAsDocument -> TdApi.InputMessagePhoto().apply {
                photo = TdApi.InputPhoto().apply { this.photo = inputFile }
                this.caption = formattedCaption
            }
            effectiveMime.startsWith("video/") -> TdApi.InputMessageVideo().apply {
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
            effectiveMime.startsWith("audio/") -> TdApi.InputMessageAudio().apply {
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

        val tempFileId = extractMessageFileId(tempMsg)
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

    override suspend fun optimizeStorage(maxSizeBytes: Long): Result<Unit> {
        val req = TdApi.OptimizeStorage().apply {
            size = maxSizeBytes.coerceAtLeast(128L * 1024L * 1024L)
            ttl = 7 * 86400
            count = -1
            immunityDelay = 86400
            returnDeletedFileStatistics = false
            chatLimit = 25
        }
        return sendRaw(req).map { }
    }

    private fun extractMessageFileId(msg: TdApi.Message): Int {
        return when (val c = msg.content) {
            is TdApi.MessagePhoto -> c.photo.sizes.maxByOrNull { it.width * it.height }?.photo?.id ?: 0
            is TdApi.MessageVideo -> c.video.video.id
            is TdApi.MessageDocument -> c.document.document.id
            is TdApi.MessageAudio -> c.audio.audio.id
            is TdApi.MessageAnimation -> c.animation.animation.id
            is TdApi.MessageVoiceNote -> c.voiceNote.voice.id
            else -> 0
        }
    }

    private fun TdApi.File.safeCompletedPath(): String? {
        if (!local.isDownloadingCompleted || local.path.isBlank()) return null
        if (local.path.contains("upload_staging")) return null
        val file = File(local.path)
        return if (file.exists() && file.length() > 0L) local.path else null
    }

    private fun extractRemoteMedia(msg: TdApi.Message): TelegramRemoteMedia? {
        if (msg.sendingState != null) return null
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
                    localPathIfCached = best.photo.safeCompletedPath()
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
                    mimeType = v.mimeType.ifBlank { guessMimeFromName(name) },
                    fileSize = maxOf(v.video.size, v.video.expectedSize),
                    category = MediaCategory.VIDEO,
                    uploadedAtMillis = uploadedAt,
                    durationSec = v.duration,
                    width = v.width,
                    height = v.height,
                    caption = c.caption.text.takeIf { it.isNotBlank() },
                    localPathIfCached = v.video.safeCompletedPath()
                )
            }
            is TdApi.MessageDocument -> {
                val d = c.document
                val name = d.fileName.ifBlank { "DOC_${msg.id}" }
                val mime = d.mimeType.takeIf {
                    it.isNotBlank() && !it.equals("application/octet-stream", ignoreCase = true)
                } ?: guessMimeFromName(name)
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
                    localPathIfCached = d.document.safeCompletedPath()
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
                    localPathIfCached = a.audio.safeCompletedPath()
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
                    localPathIfCached = anim.animation.safeCompletedPath()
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
                    localPathIfCached = vn.voice.safeCompletedPath()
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
                "gif" -> "image/gif"
                "heic", "heif" -> "image/heic"
                "bmp" -> "image/bmp"
                "mp4", "m4v" -> "video/mp4"
                "mkv" -> "video/x-matroska"
                "mov" -> "video/quicktime"
                "webm" -> "video/webm"
                "avi" -> "video/x-msvideo"
                "3gp" -> "video/3gpp"
                "pdf" -> "application/pdf"
                "zip", "rar", "7z", "tar", "gz", "bz2", "xz" -> "application/zip"
                "mp3" -> "audio/mpeg"
                "m4a", "aac" -> "audio/mp4"
                "wav" -> "audio/wav"
                "ogg", "opus" -> "audio/ogg"
                "flac" -> "audio/flac"
                "txt", "md", "log", "csv" -> "text/plain"
                "json" -> "application/json"
                "apk" -> "application/vnd.android.package-archive"
                else -> "application/octet-stream"
            }
        }

        fun categorizeFile(name: String, mime: String?): MediaCategory {
            val ext = name.substringAfterLast('.', "").lowercase()
            val lowerMime = mime.orEmpty().lowercase()
            return when {
                lowerMime.startsWith("image/") || ext in listOf("jpg", "jpeg", "png", "webp", "heic", "heif", "gif", "bmp", "dng", "raw", "svg") -> MediaCategory.PHOTO
                lowerMime.startsWith("video/") || ext in listOf("mp4", "mkv", "mov", "avi", "webm", "3gp", "m4v", "flv", "ts", "wmv") -> MediaCategory.VIDEO
                lowerMime.startsWith("audio/") || ext in listOf("mp3", "m4a", "wav", "ogg", "opus", "flac", "aac", "wma", "aiff") -> MediaCategory.AUDIO
                ext in listOf("zip", "rar", "7z", "tar", "gz", "bz2", "xz") || lowerMime.contains("zip") || lowerMime.contains("compressed") || lowerMime.contains("archive") -> MediaCategory.ARCHIVE
                ext in listOf("pdf", "doc", "docx", "xls", "xlsx", "ppt", "pptx", "txt", "md", "csv", "json", "xml", "yaml", "yml", "epub", "rtf", "log") ||
                    lowerMime.contains("pdf") || lowerMime.startsWith("text/") || lowerMime.contains("document") || lowerMime.contains("msword") || lowerMime.contains("officedocument") -> MediaCategory.DOCUMENT
                else -> MediaCategory.OTHER
            }
        }

        const val SHARED_CLOUD_TAG = "[NexoCloud:Shared]"

        fun isCreatorOwnedPrivateChannel(
            isChannel: Boolean,
            isCreator: Boolean,
            activeUsernames: List<String>?
        ): Boolean {
            return isChannel && isCreator && activeUsernames.isNullOrEmpty()
        }

        fun isSharedCloudSupergroup(
            isChannel: Boolean,
            isActiveMember: Boolean,
            activeUsernames: List<String>?,
            description: String?,
            chatId: Long,
            pinnedSharedPeerIds: Set<Long>
        ): Boolean {
            if (isChannel || !isActiveMember || !activeUsernames.isNullOrEmpty()) return false
            val hasTag = description?.contains(SHARED_CLOUD_TAG, ignoreCase = true) == true
            return hasTag || pinnedSharedPeerIds.contains(chatId)
        }

        private val FLOOD_WAIT_REGEX = Regex("(?:FLOOD_WAIT_|SLOWMODE_WAIT_|retry after )(\\d+)", RegexOption.IGNORE_CASE)

        fun parseFloodWaitSeconds(code: Int, message: String?): Int? {
            val match = message?.let { FLOOD_WAIT_REGEX.find(it) }
            if (match != null) {
                return match.groupValues[1].toIntOrNull()?.coerceAtLeast(1) ?: 30
            }
            if (code == 420 || code == 429 || message?.contains("TOO_MANY_REQUESTS", ignoreCase = true) == true) {
                return 30
            }
            return null
        }
    }
}
