package com.nexo.cloud.an.core.sync

import com.nexo.cloud.an.core.data.local.ActivityDao
import com.nexo.cloud.an.core.data.local.ActivityEntity
import com.nexo.cloud.an.core.data.local.FileDao
import com.nexo.cloud.an.core.data.local.FileEntity
import com.nexo.cloud.an.core.data.local.SyncCheckpointDao
import com.nexo.cloud.an.core.data.local.SyncCheckpointEntity
import com.nexo.cloud.an.core.model.LinkStatus
import com.nexo.cloud.an.core.model.TelegramAuthState
import com.nexo.cloud.an.core.telegram.TelegramGateway
import com.nexo.cloud.an.core.telegram.TelegramRemoteMedia
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.UUID

class SyncEngine(
    private val gateway: TelegramGateway,
    private val fileDao: FileDao,
    private val activityDao: ActivityDao,
    private val checkpointDao: SyncCheckpointDao
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val syncMutex = Mutex()

    private val _isSyncing = MutableStateFlow(false)
    val isSyncing: StateFlow<Boolean> = _isSyncing.asStateFlow()

    init {
        // Real-time reconciliation when Telegram messages are permanently deleted
        scope.launch {
            gateway.deletedMessagesEvents.collect { (peerId, msgIds) ->
                msgIds.forEach { msgId ->
                    val existing = fileDao.getByTelegramRef(peerId, msgId)
                    if (existing != null) {
                        fileDao.updateLinkStatus(existing.clientFileId, LinkStatus.MISSING_ON_CLOUD)
                    }
                }
            }
        }
    }

    suspend fun syncPeer(peerId: Long, fullRescan: Boolean = false): Result<Int> {
        if (peerId == 0L) return Result.success(0)
        if (gateway.authState.value !is TelegramAuthState.Connected) {
            return Result.failure(IllegalStateException("Telegram not connected"))
        }

        return syncMutex.withLock {
            _isSyncing.value = true
            try {
                val checkpoint = checkpointDao.getForPeer(peerId)
                val lastSyncedId = if (fullRescan) 0L else (checkpoint?.lastSyncedMessageId ?: 0L)

                var fromMessageId = 0L
                var highestMessageIdSeen = lastSyncedId
                var importedCount = 0
                var reachedCheckpoint = false
                var pages = 0
                val maxPages = if (lastSyncedId == 0L) 20 else 6

                while (!reachedCheckpoint && pages < maxPages) {
                    pages++
                    val batchResult = gateway.fetchHistoryBatch(
                        peerId = peerId,
                        fromMessageId = fromMessageId,
                        limit = 50
                    )
                    if (batchResult.isFailure) {
                        return@withLock Result.failure(
                            batchResult.exceptionOrNull() ?: IllegalStateException("Sync failed")
                        )
                    }
                    val batch = batchResult.getOrThrow()
                    if (batch.isEmpty()) break

                    for (remote in batch) {
                        if (remote.telegramMessageId > highestMessageIdSeen) {
                            highestMessageIdSeen = remote.telegramMessageId
                        }
                        if (lastSyncedId > 0L && remote.telegramMessageId <= lastSyncedId) {
                            reachedCheckpoint = true
                            continue
                        }
                        if (isInternalBackupFile(remote)) continue

                        val existing = fileDao.getByTelegramRef(remote.telegramPeerId, remote.telegramMessageId)
                        if (existing == null) {
                            val entity = FileEntity(
                                clientFileId = UUID.randomUUID().toString(),
                                telegramPeerId = remote.telegramPeerId,
                                telegramMessageId = remote.telegramMessageId,
                                telegramFileId = remote.telegramFileId,
                                fileName = remote.fileName,
                                originalFileName = remote.fileName,
                                mimeType = remote.mimeType,
                                fileSize = remote.fileSize,
                                category = remote.category,
                                folderId = null,
                                isFavorite = false,
                                tagsCsv = "",
                                uploadedAt = remote.uploadedAtMillis,
                                durationSec = remote.durationSec,
                                width = remote.width,
                                height = remote.height,
                                thumbnailCachePath = null,
                                localFilePath = remote.localPathIfCached,
                                isUserDownloaded = false,
                                linkStatus = LinkStatus.LINKED
                            )
                            fileDao.upsert(entity)
                            importedCount++
                            prefetchThumbnailAsync(entity.clientFileId, remote.thumbnailFileId)
                        } else {
                            fileDao.upsert(
                                existing.copy(
                                    telegramFileId = remote.telegramFileId,
                                    fileSize = if (remote.fileSize > 0L) remote.fileSize else existing.fileSize,
                                    durationSec = remote.durationSec ?: existing.durationSec,
                                    width = remote.width ?: existing.width,
                                    height = remote.height ?: existing.height,
                                    linkStatus = LinkStatus.LINKED
                                )
                            )
                            val thumbMissing = existing.thumbnailCachePath.isNullOrBlank() ||
                                !java.io.File(existing.thumbnailCachePath).exists()
                            if (thumbMissing) {
                                prefetchThumbnailAsync(existing.clientFileId, remote.thumbnailFileId)
                            }
                        }
                    }

                    val oldestInBatch = batch.minOfOrNull { it.telegramMessageId } ?: 0L
                    if (oldestInBatch == 0L || oldestInBatch == fromMessageId) break
                    fromMessageId = oldestInBatch
                }

                // Reconcile recent entries to detect deleted Telegram messages
                val currentFiles = fileDao.getAllForPeerSnapshot(peerId).take(30)
                for (record in currentFiles) {
                    val exists = gateway.verifyMessageExists(record.telegramPeerId, record.telegramMessageId)
                    val targetStatus = if (exists) LinkStatus.LINKED else LinkStatus.MISSING_ON_CLOUD
                    if (record.linkStatus != targetStatus) {
                        fileDao.updateLinkStatus(record.clientFileId, targetStatus)
                    }
                }

                checkpointDao.upsert(
                    SyncCheckpointEntity(
                        telegramPeerId = peerId,
                        lastSyncedMessageId = highestMessageIdSeen,
                        lastSyncedAt = System.currentTimeMillis()
                    )
                )

                if (importedCount > 0) {
                    activityDao.insert(
                        ActivityEntity(
                            activityId = UUID.randomUUID().toString(),
                            telegramPeerId = peerId,
                            title = "Synced $importedCount item(s)",
                            type = "SYNC",
                            timestamp = System.currentTimeMillis()
                        )
                    )
                }
                Result.success(importedCount)
            } finally {
                _isSyncing.value = false
            }
        }
    }

    private fun prefetchThumbnailAsync(clientFileId: String, thumbnailFileId: Int?) {
        if (thumbnailFileId == null || thumbnailFileId == 0) return
        scope.launch {
            gateway.downloadTelegramFile(thumbnailFileId, priority = 8).onSuccess { path ->
                fileDao.updateThumbnailCache(clientFileId, path)
            }
        }
    }

    private fun isInternalBackupFile(remote: TelegramRemoteMedia): Boolean {
        return remote.fileName.startsWith("nexocloud_metadata_backup", ignoreCase = true) ||
            remote.caption?.contains("#NexoCloudBackup", ignoreCase = true) == true ||
            remote.fileName.startsWith("nexocloud_shared_meta", ignoreCase = true) ||
            remote.caption?.contains("#NexoCloudSharedMeta", ignoreCase = true) == true
    }
}
