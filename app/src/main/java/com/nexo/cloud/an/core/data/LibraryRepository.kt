package com.nexo.cloud.an.core.data

import android.content.Context
import com.nexo.cloud.an.core.backup.MetadataBackupManager
import com.nexo.cloud.an.core.data.local.ActivityDao
import com.nexo.cloud.an.core.data.local.ActivityEntity
import com.nexo.cloud.an.core.data.local.AutoBackupRecordDao
import com.nexo.cloud.an.core.data.local.FileDao
import com.nexo.cloud.an.core.data.local.FileEntity
import com.nexo.cloud.an.core.data.local.FolderDao
import com.nexo.cloud.an.core.data.local.FolderEntity
import com.nexo.cloud.an.core.data.local.SyncCheckpointDao
import com.nexo.cloud.an.core.data.local.TransferDao
import com.nexo.cloud.an.core.data.local.TransferTaskEntity
import com.nexo.cloud.an.core.data.preferences.AppPreferences
import com.nexo.cloud.an.core.data.preferences.SettingsStore
import com.nexo.cloud.an.core.model.DeleteChoice
import com.nexo.cloud.an.core.model.StoragePeer
import com.nexo.cloud.an.core.sync.SyncEngine
import com.nexo.cloud.an.core.telegram.TelegramGateway
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

@OptIn(ExperimentalCoroutinesApi::class)
class LibraryRepository(
    private val context: Context,
    private val fileDao: FileDao,
    private val folderDao: FolderDao,
    private val transferDao: TransferDao,
    private val activityDao: ActivityDao,
    private val checkpointDao: SyncCheckpointDao,
    private val autoBackupRecordDao: AutoBackupRecordDao,
    private val settingsStore: SettingsStore,
    private val gateway: TelegramGateway,
    private val syncEngine: SyncEngine,
    private val backupManager: MetadataBackupManager
) {
    val preferences: Flow<AppPreferences> = settingsStore.preferences

    val activePeerFiles: Flow<List<FileEntity>> = settingsStore.preferences.flatMapLatest { prefs ->
        if (prefs.activePeerId == 0L) flowOf(emptyList()) else fileDao.observeFilesForPeer(prefs.activePeerId)
    }

    val activePeerTrashedFiles: Flow<List<FileEntity>> = settingsStore.preferences.flatMapLatest { prefs ->
        if (prefs.activePeerId == 0L) flowOf(emptyList()) else fileDao.observeTrashedForPeer(prefs.activePeerId)
    }

    val activePeerRecentFiles: Flow<List<FileEntity>> = settingsStore.preferences.flatMapLatest { prefs ->
        if (prefs.activePeerId == 0L) flowOf(emptyList()) else fileDao.observeRecentFilesForPeer(prefs.activePeerId, 9)
    }

    val activePeerFolders: Flow<List<FolderEntity>> = settingsStore.preferences.flatMapLatest { prefs ->
        if (prefs.activePeerId == 0L) flowOf(emptyList()) else folderDao.observeFoldersForPeer(prefs.activePeerId)
    }

    val activePeerTotalBytes: Flow<Long> = settingsStore.preferences.flatMapLatest { prefs ->
        if (prefs.activePeerId == 0L) flowOf(0L) else fileDao.observeTotalBytesForPeer(prefs.activePeerId)
    }

    val activePeerTotalCount: Flow<Int> = settingsStore.preferences.flatMapLatest { prefs ->
        if (prefs.activePeerId == 0L) flowOf(0) else fileDao.observeTotalCountForPeer(prefs.activePeerId)
    }

    val activePeerActivities: Flow<List<ActivityEntity>> = settingsStore.preferences.flatMapLatest { prefs ->
        if (prefs.activePeerId == 0L) flowOf(emptyList()) else activityDao.observeRecentForPeer(prefs.activePeerId, 10)
    }

    val allTransfers: Flow<List<TransferTaskEntity>> = transferDao.observeAll()

    fun observeFile(clientFileId: String): Flow<FileEntity?> = fileDao.observeById(clientFileId)

    suspend fun getFile(clientFileId: String): FileEntity? = fileDao.getById(clientFileId)

    suspend fun findDuplicateBySha256(peerId: Long, sha256: String): List<FileEntity> =
        fileDao.findBySha256(peerId, sha256)

    suspend fun switchActivePeer(peer: StoragePeer) {
        settingsStore.setActivePeer(peer)
        syncPeerAndSharedMetadata(peer.peerId, fullRescan = false)
    }

    suspend fun syncPeerAndSharedMetadata(peerId: Long, fullRescan: Boolean = false): Result<Int> {
        val syncRes = syncEngine.syncPeer(peerId, fullRescan)
        if (syncRes.isSuccess && backupManager.isSharedGroupPeer(peerId)) {
            backupManager.pullSharedMetadataFromPeer(peerId)
        }
        return syncRes
    }

    suspend fun publishSharedMetadataNow(peerId: Long): Result<Unit> {
        return backupManager.publishSharedMetadataToPeer(peerId)
    }

    suspend fun createFolder(
        peerId: Long,
        name: String,
        parentFolderId: String?,
        colorKey: String = "blue",
        isVault: Boolean = false
    ) {
        createFolderAndReturnId(peerId, name, parentFolderId, colorKey, isVault)
    }

    suspend fun createFolderAndReturnId(
        peerId: Long,
        name: String,
        parentFolderId: String?,
        colorKey: String = "blue",
        isVault: Boolean = false
    ): String? {
        val trimmed = name.trim()
        if (trimmed.isEmpty() || peerId == 0L) return null
        val folderId = UUID.randomUUID().toString()
        folderDao.upsert(
            FolderEntity(
                folderId = folderId,
                telegramPeerId = peerId,
                folderName = trimmed,
                parentFolderId = parentFolderId,
                colorKey = colorKey,
                createdAt = System.currentTimeMillis(),
                isVault = isVault
            )
        )
        backupManager.scheduleAutoBackupIfEnabled()
        backupManager.scheduleSharedMetadataPublishIfSharedPeer(peerId)
        return folderId
    }

    suspend fun renameFolder(folderId: String, newName: String) {
        val trimmed = newName.trim()
        if (trimmed.isNotEmpty()) {
            val folder = folderDao.getById(folderId)
            folderDao.rename(folderId, trimmed)
            backupManager.scheduleAutoBackupIfEnabled()
            folder?.let { backupManager.scheduleSharedMetadataPublishIfSharedPeer(it.telegramPeerId) }
        }
    }

    suspend fun setFolderVault(folderId: String, isVault: Boolean) {
        folderDao.setVault(folderId, isVault)
        backupManager.scheduleAutoBackupIfEnabled()
    }

    suspend fun deleteFolderOnly(folderId: String, peerId: Long) {
        val children = fileDao.getFilesInFolder(peerId, folderId)
        for (file in children) {
            fileDao.moveToFolder(file.clientFileId, null)
        }
        folderDao.deleteById(folderId)
        backupManager.scheduleAutoBackupIfEnabled()
        backupManager.scheduleSharedMetadataPublishIfSharedPeer(peerId)
    }

    // Client-side metadata operations — never alter clientFileId or Telegram message link
    suspend fun renameFileClientOnly(clientFileId: String, newName: String) {
        val trimmed = newName.trim()
        if (trimmed.isNotEmpty()) {
            val existing = fileDao.getById(clientFileId)
            fileDao.rename(clientFileId, trimmed)
            backupManager.scheduleAutoBackupIfEnabled()
            existing?.let { backupManager.scheduleSharedMetadataPublishIfSharedPeer(it.telegramPeerId) }
        }
    }

    suspend fun moveFileClientOnly(clientFileId: String, targetFolderId: String?) {
        val existing = fileDao.getById(clientFileId)
        fileDao.moveToFolder(clientFileId, targetFolderId)
        backupManager.scheduleAutoBackupIfEnabled()
        existing?.let { backupManager.scheduleSharedMetadataPublishIfSharedPeer(it.telegramPeerId) }
    }

    suspend fun moveFilesClientOnly(clientFileIds: List<String>, targetFolderId: String?): Map<String, String?> {
        val previousFolders = HashMap<String, String?>(clientFileIds.size)
        var peerId = 0L
        for (id in clientFileIds) {
            val existing = fileDao.getById(id)
            if (existing != null) {
                previousFolders[id] = existing.folderId
                peerId = existing.telegramPeerId
                fileDao.moveToFolder(id, targetFolderId)
            }
        }
        if (previousFolders.isNotEmpty()) {
            backupManager.scheduleAutoBackupIfEnabled()
            if (peerId != 0L) backupManager.scheduleSharedMetadataPublishIfSharedPeer(peerId)
        }
        return previousFolders
    }

    suspend fun toggleFavorite(clientFileId: String, current: Boolean) {
        fileDao.setFavorite(clientFileId, !current)
        backupManager.scheduleAutoBackupIfEnabled()
    }

    suspend fun updateTags(clientFileId: String, tagsCsv: String) {
        val cleaned = tagsCsv.split(",")
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinctBy { it.lowercase() }
            .joinToString(", ")
        val existing = fileDao.getById(clientFileId)
        fileDao.setTags(clientFileId, cleaned)
        backupManager.scheduleAutoBackupIfEnabled()
        existing?.let { backupManager.scheduleSharedMetadataPublishIfSharedPeer(it.telegramPeerId) }
    }

    suspend fun restoreFromTrash(clientFileId: String) {
        fileDao.restoreFromTrash(clientFileId)
    }

    suspend fun restoreFilesFromTrash(clientFileIds: List<String>) {
        clientFileIds.forEach { fileDao.restoreFromTrash(it) }
    }

    suspend fun trashFiles(clientFileIds: List<String>): Int {
        var count = 0
        val now = System.currentTimeMillis()
        for (id in clientFileIds) {
            val file = fileDao.getById(id) ?: continue
            fileDao.moveToTrash(id, now)
            activityDao.insert(
                ActivityEntity(
                    activityId = UUID.randomUUID().toString(),
                    telegramPeerId = file.telegramPeerId,
                    title = "Moved to Trash: ${file.fileName}",
                    type = "TRASH",
                    timestamp = now
                )
            )
            count++
        }
        return count
    }

    suspend fun purgeExpiredTrash(retentionDays: Int = 30) {
        val cutoff = System.currentTimeMillis() - retentionDays * 24L * 60L * 60L * 1000L
        val expired = fileDao.getExpiredTrashed(cutoff)
        for (file in expired) {
            deleteFile(file.clientFileId, DeleteChoice.CLOUD_AND_DEVICE)
        }
    }

    suspend fun emptyTrashForPeer(peerId: Long): Int {
        val trashed = withContext(Dispatchers.IO) {
            fileDao.getAllSnapshot().filter { it.telegramPeerId == peerId && it.isTrashed }
        }
        var deleted = 0
        for (file in trashed) {
            if (deleteFile(file.clientFileId, DeleteChoice.CLOUD_AND_DEVICE).isSuccess) {
                deleted++
            }
        }
        return deleted
    }

    suspend fun deleteFile(clientFileId: String, choice: DeleteChoice): Result<Unit> {
        if (choice == DeleteChoice.CANCEL) return Result.success(Unit)
        val file = fileDao.getById(clientFileId)
            ?: return Result.failure(IllegalStateException("File not found"))

        return when (choice) {
            DeleteChoice.DEVICE_ONLY -> {
                file.localFilePath?.let { runCatching { File(it).delete() } }
                file.thumbnailCachePath?.let { runCatching { File(it).delete() } }
                fileDao.updateLocalFile(clientFileId, localPath = null, isUserDownloaded = false)
                fileDao.updateThumbnailCache(clientFileId, null)
                activityDao.insert(
                    ActivityEntity(
                        activityId = UUID.randomUUID().toString(),
                        telegramPeerId = file.telegramPeerId,
                        title = "Removed from device: ${file.fileName}",
                        type = "DELETE_LOCAL",
                        timestamp = System.currentTimeMillis()
                    )
                )
                Result.success(Unit)
            }
            DeleteChoice.MOVE_TO_TRASH -> {
                fileDao.moveToTrash(clientFileId, System.currentTimeMillis())
                activityDao.insert(
                    ActivityEntity(
                        activityId = UUID.randomUUID().toString(),
                        telegramPeerId = file.telegramPeerId,
                        title = "Moved to Trash: ${file.fileName}",
                        type = "TRASH",
                        timestamp = System.currentTimeMillis()
                    )
                )
                Result.success(Unit)
            }
            DeleteChoice.CLOUD_AND_DEVICE -> {
                val cloudRes = gateway.deleteMessageFromCloud(file.telegramPeerId, file.telegramMessageId)
                if (cloudRes.isFailure) return cloudRes
                file.localFilePath?.let { runCatching { File(it).delete() } }
                file.thumbnailCachePath?.let { runCatching { File(it).delete() } }
                fileDao.deleteById(clientFileId)
                activityDao.insert(
                    ActivityEntity(
                        activityId = UUID.randomUUID().toString(),
                        telegramPeerId = file.telegramPeerId,
                        title = "Deleted from Cloud: ${file.fileName}",
                        type = "DELETE_CLOUD",
                        timestamp = System.currentTimeMillis()
                    )
                )
                Result.success(Unit)
            }
            DeleteChoice.CANCEL -> Result.success(Unit)
        }
    }

    suspend fun calculateCacheSizeBytes(): Long = withContext(Dispatchers.IO) {
        var total = folderBytes(context.cacheDir)
        val tdFilesDir = File(context.filesDir, "tdlib_files")
        if (tdFilesDir.exists()) {
            total += folderBytes(tdFilesDir)
        }
        total
    }

    suspend fun clearAppCacheOnly() = withContext(Dispatchers.IO) {
        context.cacheDir.listFiles()?.forEach { child ->
            if (child.name != "upload_staging") {
                child.deleteRecursively()
            }
        }
        val tdThumbs = File(context.filesDir, "tdlib_files/thumbnails")
        if (tdThumbs.exists()) tdThumbs.deleteRecursively()
        fileDao.clearAllThumbnailPaths()
        fileDao.clearDisposableCacheFilePaths()
        gateway.optimizeStorage(128L * 1024L * 1024L)
    }

    suspend fun logoutAndClearClientSession(): Result<Unit> {
        val res = gateway.logout()
        settingsStore.resetActivePeer()
        fileDao.clearAll()
        folderDao.clearAll()
        activityDao.clearAll()
        checkpointDao.clearAll()
        autoBackupRecordDao.clearAll()
        return res
    }

    private fun folderBytes(dir: File?): Long {
        if (dir == null || !dir.exists()) return 0L
        if (dir.isFile) return dir.length()
        return dir.listFiles()?.sumOf { folderBytes(it) } ?: 0L
    }
}
