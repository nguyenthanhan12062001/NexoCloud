package com.nexo.cloud.an.core.sync

import com.nexo.cloud.an.core.data.local.ActivityDao
import com.nexo.cloud.an.core.data.local.ActivityEntity
import com.nexo.cloud.an.core.data.local.FileDao
import com.nexo.cloud.an.core.data.local.FileEntity
import com.nexo.cloud.an.core.data.local.SyncCheckpointDao
import com.nexo.cloud.an.core.data.local.SyncCheckpointEntity
import com.nexo.cloud.an.core.data.local.TransferDao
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
import java.io.File
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

class SyncEngine(
    private val gateway: TelegramGateway,
    private val fileDao: FileDao,
    private val activityDao: ActivityDao,
    private val checkpointDao: SyncCheckpointDao,
    private val transferDao: TransferDao? = null
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val syncMutex = Mutex()
    private val reconcileOffsets = ConcurrentHashMap<Long, Int>()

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

        // Real-time ingestion of new messages arriving in any synced peer
        scope.launch {
            gateway.newMessageEvents.collect { remote ->
                if (isInternalBackupFile(remote)) return@collect
                if (gateway.isRecentlyAppUploaded(remote.telegramPeerId, remote.telegramMessageId)) return@collect
                val checkpoint = checkpointDao.getForPeer(remote.telegramPeerId) ?: return@collect
                val existing = fileDao.getByTelegramRef(remote.telegramPeerId, remote.telegramMessageId)
                if (existing == null) {
                    val managedTask = transferDao?.findByTelegramRef(remote.telegramPeerId, remote.telegramMessageId)
                    if (managedTask != null) return@collect
                    val entity = remote.toNewEntity(folderId = null)
                    fileDao.upsert(entity)
                    prefetchThumbnailAsync(entity.clientFileId, remote.thumbnailFileId)
                }
                if (remote.telegramMessageId > checkpoint.lastSyncedMessageId) {
                    checkpointDao.upsert(
                        checkpoint.copy(
                            lastSyncedMessageId = remote.telegramMessageId,
                            lastSyncedAt = System.currentTimeMillis()
                        )
                    )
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
                var historyExhausted = false
                var pages = 0
                val maxPages = if (lastSyncedId == 0L) 200 else 30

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
                    if (batch.isEmpty()) {
                        historyExhausted = true
                        break
                    }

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
                            val managedTask = transferDao?.findByTelegramRef(remote.telegramPeerId, remote.telegramMessageId)
                            if (managedTask == null && gateway.isRecentlyAppUploaded(remote.telegramPeerId, remote.telegramMessageId)) {
                                continue
                            }
                            val entity = remote.toNewEntity(folderId = managedTask?.folderId)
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
                                !File(existing.thumbnailCachePath).exists()
                            if (thumbMissing) {
                                prefetchThumbnailAsync(existing.clientFileId, remote.thumbnailFileId)
                            }
                        }
                    }

                    val oldestInBatch = batch.minOfOrNull { it.telegramMessageId } ?: 0L
                    if (oldestInBatch == 0L || oldestInBatch == fromMessageId) {
                        historyExhausted = true
                        break
                    }
                    fromMessageId = oldestInBatch
                }

                // Rotating batch reconciliation across ALL peer records so older deletions are also caught
                val allPeerFiles = fileDao.getAllForPeerSnapshot(peerId).sortedByDescending { it.uploadedAt }
                if (allPeerFiles.isNotEmpty()) {
                    val windowSize = if (fullRescan) minOf(120, allPeerFiles.size) else minOf(60, allPeerFiles.size)
                    val startOffset = (reconcileOffsets[peerId] ?: 0).let {
                        if (it >= allPeerFiles.size) 0 else it
                    }
                    val toVerify = ArrayList<FileEntity>(windowSize)
                    for (i in 0 until windowSize) {
                        toVerify.add(allPeerFiles[(startOffset + i) % allPeerFiles.size])
                    }
                    reconcileOffsets[peerId] = (startOffset + windowSize) % allPeerFiles.size

                    for (record in toVerify) {
                        val exists = gateway.verifyMessageExists(record.telegramPeerId, record.telegramMessageId)
                        val targetStatus = if (exists) LinkStatus.LINKED else LinkStatus.MISSING_ON_CLOUD
                        if (record.linkStatus != targetStatus) {
                            fileDao.updateLinkStatus(record.clientFileId, targetStatus)
                        }
                    }
                }

                // Advance checkpoint only if incremental sync or initial scan completed cleanly without truncating older history
                val checkpointToSave = if (lastSyncedId == 0L && !historyExhausted && pages >= maxPages) {
                    0L
                } else {
                    highestMessageIdSeen
                }

                checkpointDao.upsert(
                    SyncCheckpointEntity(
                        telegramPeerId = peerId,
                        lastSyncedMessageId = checkpointToSave,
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

    private fun TelegramRemoteMedia.toNewEntity(folderId: String? = null): FileEntity {
        return FileEntity(
            clientFileId = UUID.randomUUID().toString(),
            telegramPeerId = telegramPeerId,
            telegramMessageId = telegramMessageId,
            telegramFileId = telegramFileId,
            fileName = fileName,
            originalFileName = fileName,
            mimeType = mimeType,
            fileSize = fileSize,
            category = category,
            folderId = folderId,
            isFavorite = false,
            tagsCsv = "",
            uploadedAt = uploadedAtMillis,
            durationSec = durationSec,
            width = width,
            height = height,
            thumbnailCachePath = null,
            localFilePath = localPathIfCached,
            isUserDownloaded = false,
            linkStatus = LinkStatus.LINKED
        )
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
