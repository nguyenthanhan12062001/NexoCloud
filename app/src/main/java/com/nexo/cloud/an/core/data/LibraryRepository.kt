package com.nexo.cloud.an.core.data

import android.content.Context
import com.nexo.cloud.an.core.data.local.ActivityDao
import com.nexo.cloud.an.core.data.local.ActivityEntity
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
    private val settingsStore: SettingsStore,
    private val gateway: TelegramGateway,
    private val syncEngine: SyncEngine
) {
    val preferences: Flow<AppPreferences> = settingsStore.preferences

    val activePeerFiles: Flow<List<FileEntity>> = settingsStore.preferences.flatMapLatest { prefs ->
        if (prefs.activePeerId == 0L) flowOf(emptyList()) else fileDao.observeFilesForPeer(prefs.activePeerId)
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

    suspend fun switchActivePeer(peer: StoragePeer) {
        settingsStore.setActivePeer(peer)
        syncEngine.syncPeer(peer.peerId, fullRescan = false)
    }

    suspend fun createFolder(peerId: Long, name: String, parentFolderId: String?, colorKey: String = "blue") {
        val trimmed = name.trim()
        if (trimmed.isEmpty() || peerId == 0L) return
        folderDao.upsert(
            FolderEntity(
                folderId = UUID.randomUUID().toString(),
                telegramPeerId = peerId,
                folderName = trimmed,
                parentFolderId = parentFolderId,
                colorKey = colorKey,
                createdAt = System.currentTimeMillis()
            )
        )
    }

    suspend fun renameFolder(folderId: String, newName: String) {
        val trimmed = newName.trim()
        if (trimmed.isNotEmpty()) folderDao.rename(folderId, trimmed)
    }

    suspend fun deleteFolderOnly(folderId: String, peerId: Long) {
        val children = fileDao.getFilesInFolder(peerId, folderId)
        for (file in children) {
            fileDao.moveToFolder(file.clientFileId, null)
        }
        folderDao.deleteById(folderId)
    }

    // Client-side metadata operations — never alter clientFileId or Telegram message link
    suspend fun renameFileClientOnly(clientFileId: String, newName: String) {
        val trimmed = newName.trim()
        if (trimmed.isNotEmpty()) {
            fileDao.rename(clientFileId, trimmed)
        }
    }

    suspend fun moveFileClientOnly(clientFileId: String, targetFolderId: String?) {
        fileDao.moveToFolder(clientFileId, targetFolderId)
    }

    suspend fun toggleFavorite(clientFileId: String, current: Boolean) {
        fileDao.setFavorite(clientFileId, !current)
    }

    suspend fun updateTags(clientFileId: String, tagsCsv: String) {
        fileDao.setTags(clientFileId, tagsCsv)
    }

    suspend fun deleteFile(clientFileId: String, choice: DeleteChoice): Result<Unit> {
        if (choice == DeleteChoice.CANCEL) return Result.success(Unit)
        val file = fileDao.getById(clientFileId)
            ?: return Result.failure(IllegalStateException("File not found"))

        return when (choice) {
            DeleteChoice.DEVICE_ONLY -> {
                // Remove local downloaded/cached file from device storage while preserving cloud record & Telegram message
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
        // Only delete disposable cache & thumbnail cache — NEVER delete user downloaded files
        context.cacheDir.listFiles()?.forEach { child ->
            if (child.name != "upload_staging") {
                child.deleteRecursively()
            }
        }
        val tdThumbs = File(context.filesDir, "tdlib_files/thumbnails")
        if (tdThumbs.exists()) tdThumbs.deleteRecursively()
        fileDao.clearAllThumbnailPaths()
        fileDao.clearDisposableCacheFilePaths()
    }

    suspend fun logoutAndClearClientSession(): Result<Unit> {
        val res = gateway.logout()
        settingsStore.resetActivePeer()
        fileDao.clearAll()
        folderDao.clearAll()
        activityDao.clearAll()
        checkpointDao.clearAll()
        return res
    }

    private fun folderBytes(dir: File?): Long {
        if (dir == null || !dir.exists()) return 0L
        if (dir.isFile) return dir.length()
        return dir.listFiles()?.sumOf { folderBytes(it) } ?: 0L
    }
}
