package com.nexo.cloud.an.core.telegram

import com.nexo.cloud.an.core.model.MediaCategory
import com.nexo.cloud.an.core.model.StoragePeer
import com.nexo.cloud.an.core.model.TelegramAuthState
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

class TelegramFloodWaitException(
    val waitSeconds: Int,
    message: String
) : IllegalStateException(message)

data class TelegramRemoteMedia(
    val telegramPeerId: Long,
    val telegramMessageId: Long,
    val telegramFileId: Int,
    val thumbnailFileId: Int?,
    val fileName: String,
    val mimeType: String?,
    val fileSize: Long,
    val category: MediaCategory,
    val uploadedAtMillis: Long,
    val durationSec: Int? = null,
    val width: Int? = null,
    val height: Int? = null,
    val caption: String? = null,
    val localPathIfCached: String? = null
)

data class TelegramFileProgress(
    val telegramFileId: Int,
    val isDownloading: Boolean,
    val isUploading: Boolean,
    val isDownloadCompleted: Boolean,
    val isUploadCompleted: Boolean,
    val transferredBytes: Long,
    val totalBytes: Long,
    val localPath: String?
)

data class TelegramUploadedMessage(
    val telegramPeerId: Long,
    val telegramMessageId: Long,
    val telegramFileId: Int,
    val uploadedAtMillis: Long,
    val finalFileSize: Long,
    val thumbnailFileId: Int? = null,
    val durationSec: Int? = null,
    val width: Int? = null,
    val height: Int? = null,
    val localPathIfCached: String? = null
)

interface TelegramGateway {
    val authState: StateFlow<TelegramAuthState>
    val availablePeers: StateFlow<List<StoragePeer>>
    val fileProgressEvents: Flow<TelegramFileProgress>
    val deletedMessagesEvents: Flow<Pair<Long, List<Long>>>
    val newMessageEvents: Flow<TelegramRemoteMedia>
    val isPremiumUser: StateFlow<Boolean>

    fun initialize()
    suspend fun sendPhoneNumber(phone: String): Result<Unit>
    suspend fun checkAuthCode(code: String): Result<Unit>
    suspend fun checkPassword(password: String): Result<Unit>
    suspend fun logout(): Result<Unit>
    suspend fun refreshPeers(): List<StoragePeer>
    suspend fun createPrivateStorageChannel(title: String, description: String = ""): Result<StoragePeer>
    suspend fun createSharedCloudGroup(title: String): Result<StoragePeer>
    suspend fun joinSharedCloudByInviteLink(inviteLink: String): Result<StoragePeer>
    suspend fun getOrCreateInviteLink(peerId: Long): Result<String>
    suspend fun getPinnedMessageMedia(peerId: Long): Result<TelegramRemoteMedia?>
    suspend fun pinMessage(peerId: Long, messageId: Long, disableNotification: Boolean = true): Result<Unit>

    suspend fun fetchHistoryBatch(
        peerId: Long,
        fromMessageId: Long = 0L,
        limit: Int = 50
    ): Result<List<TelegramRemoteMedia>>

    suspend fun verifyMessageExists(peerId: Long, messageId: Long): Boolean
    suspend fun retrieveMessageMedia(peerId: Long, messageId: Long): Result<TelegramRemoteMedia>
    suspend fun downloadTelegramFile(tdFileId: Int, priority: Int = 16): Result<String>
    suspend fun cancelTelegramDownload(tdFileId: Int)
    suspend fun uploadMediaToPeer(
        peerId: Long,
        localPath: String,
        fileName: String,
        mimeType: String?,
        caption: String? = null,
        thumbPath: String? = null,
        thumbWidth: Int? = null,
        thumbHeight: Int? = null,
        durationSec: Int? = null,
        sendPhotosAsDocument: Boolean = true,
        onTdFileAssigned: (Int) -> Unit = {}
    ): Result<TelegramUploadedMessage>

    suspend fun cancelTelegramUpload(tdFileId: Int, peerId: Long = 0L, tempMessageId: Long = 0L)
    suspend fun deleteMessageFromCloud(peerId: Long, messageId: Long): Result<Unit>
    suspend fun findLatestBackupDocument(savedMessagesPeerId: Long): Result<TelegramRemoteMedia?>
    suspend fun optimizeStorage(maxSizeBytes: Long): Result<Unit>
    fun isRecentlyAppUploaded(peerId: Long, messageId: Long): Boolean = false
}
