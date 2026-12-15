package com.nexo.cloud.an.core.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.nexo.cloud.an.core.model.LinkStatus
import com.nexo.cloud.an.core.model.TransferStatus
import kotlinx.coroutines.flow.Flow

@Dao
interface FileDao {
    @Query("SELECT * FROM files WHERE telegramPeerId = :peerId AND isTrashed = 0 ORDER BY uploadedAt DESC")
    fun observeFilesForPeer(peerId: Long): Flow<List<FileEntity>>

    @Query("SELECT * FROM files WHERE telegramPeerId = :peerId AND isTrashed = 1 ORDER BY trashedAt DESC")
    fun observeTrashedForPeer(peerId: Long): Flow<List<FileEntity>>

    @Query("SELECT * FROM files WHERE telegramPeerId = :peerId AND isTrashed = 0 ORDER BY uploadedAt DESC LIMIT :limit")
    fun observeRecentFilesForPeer(peerId: Long, limit: Int = 9): Flow<List<FileEntity>>

    @Query("SELECT COALESCE(SUM(fileSize), 0) FROM files WHERE telegramPeerId = :peerId AND isTrashed = 0")
    fun observeTotalBytesForPeer(peerId: Long): Flow<Long>

    @Query("SELECT COUNT(*) FROM files WHERE telegramPeerId = :peerId AND isTrashed = 0")
    fun observeTotalCountForPeer(peerId: Long): Flow<Int>

    @Query("SELECT * FROM files WHERE clientFileId = :clientFileId LIMIT 1")
    fun observeById(clientFileId: String): Flow<FileEntity?>

    @Query("SELECT * FROM files WHERE clientFileId = :clientFileId LIMIT 1")
    suspend fun getById(clientFileId: String): FileEntity?

    @Query("SELECT * FROM files WHERE telegramPeerId = :peerId AND telegramMessageId = :messageId LIMIT 1")
    suspend fun getByTelegramRef(peerId: Long, messageId: Long): FileEntity?

    @Query("SELECT * FROM files WHERE telegramPeerId = :peerId AND sha256 = :sha256 AND isTrashed = 0")
    suspend fun findBySha256(peerId: Long, sha256: String): List<FileEntity>

    @Query("SELECT * FROM files WHERE telegramPeerId = :peerId AND isTrashed = 0")
    suspend fun getAllForPeerSnapshot(peerId: Long): List<FileEntity>

    @Query("SELECT * FROM files WHERE isTrashed = 1 AND trashedAt IS NOT NULL AND trashedAt < :cutoffMs")
    suspend fun getExpiredTrashed(cutoffMs: Long): List<FileEntity>

    @Query("SELECT * FROM files")
    suspend fun getAllSnapshot(): List<FileEntity>

    @Query("SELECT * FROM files WHERE telegramPeerId = :peerId AND folderId = :folderId AND isTrashed = 0 ORDER BY uploadedAt DESC")
    suspend fun getFilesInFolder(peerId: Long, folderId: String): List<FileEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(file: FileEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(files: List<FileEntity>)

    @Update
    suspend fun update(file: FileEntity)

    @Query("UPDATE files SET fileName = :newName WHERE clientFileId = :clientFileId")
    suspend fun rename(clientFileId: String, newName: String)

    @Query("UPDATE files SET folderId = :folderId WHERE clientFileId = :clientFileId")
    suspend fun moveToFolder(clientFileId: String, folderId: String?)

    @Query("UPDATE files SET isFavorite = :favorite WHERE clientFileId = :clientFileId")
    suspend fun setFavorite(clientFileId: String, favorite: Boolean)

    @Query("UPDATE files SET tagsCsv = :tagsCsv WHERE clientFileId = :clientFileId")
    suspend fun setTags(clientFileId: String, tagsCsv: String)

    @Query("UPDATE files SET sha256 = :sha256 WHERE clientFileId = :clientFileId")
    suspend fun updateSha256(clientFileId: String, sha256: String)

    @Query("UPDATE files SET isTrashed = 1, trashedAt = :trashedAt WHERE clientFileId = :clientFileId")
    suspend fun moveToTrash(clientFileId: String, trashedAt: Long)

    @Query("UPDATE files SET isTrashed = 0, trashedAt = NULL WHERE clientFileId = :clientFileId")
    suspend fun restoreFromTrash(clientFileId: String)

    @Query("UPDATE files SET localFilePath = :localPath, isUserDownloaded = :isUserDownloaded WHERE clientFileId = :clientFileId")
    suspend fun updateLocalFile(clientFileId: String, localPath: String?, isUserDownloaded: Boolean)

    @Query("UPDATE files SET thumbnailCachePath = :thumbPath WHERE clientFileId = :clientFileId")
    suspend fun updateThumbnailCache(clientFileId: String, thumbPath: String?)

    @Query("UPDATE files SET linkStatus = :status WHERE clientFileId = :clientFileId")
    suspend fun updateLinkStatus(clientFileId: String, status: LinkStatus)

    @Query("UPDATE files SET thumbnailCachePath = NULL")
    suspend fun clearAllThumbnailPaths()

    @Query("UPDATE files SET localFilePath = NULL WHERE isUserDownloaded = 0")
    suspend fun clearDisposableCacheFilePaths()

    @Query("DELETE FROM files WHERE clientFileId = :clientFileId")
    suspend fun deleteById(clientFileId: String)

    @Query("DELETE FROM files WHERE telegramPeerId = :peerId")
    suspend fun deleteAllForPeer(peerId: Long)

    @Query("DELETE FROM files")
    suspend fun clearAll()
}

@Dao
interface FolderDao {
    @Query("SELECT * FROM folders WHERE telegramPeerId = :peerId ORDER BY folderName ASC")
    fun observeFoldersForPeer(peerId: Long): Flow<List<FolderEntity>>

    @Query("SELECT * FROM folders WHERE telegramPeerId = :peerId")
    suspend fun getFoldersForPeerSnapshot(peerId: Long): List<FolderEntity>

    @Query("SELECT * FROM folders")
    suspend fun getAllFoldersSnapshot(): List<FolderEntity>

    @Query("SELECT * FROM folders WHERE folderId = :folderId LIMIT 1")
    suspend fun getById(folderId: String): FolderEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(folder: FolderEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(folders: List<FolderEntity>)

    @Query("UPDATE folders SET folderName = :newName WHERE folderId = :folderId")
    suspend fun rename(folderId: String, newName: String)

    @Query("UPDATE folders SET isVault = :isVault WHERE folderId = :folderId")
    suspend fun setVault(folderId: String, isVault: Boolean)

    @Query("DELETE FROM folders WHERE folderId = :folderId")
    suspend fun deleteById(folderId: String)

    @Query("DELETE FROM folders")
    suspend fun clearAll()
}

@Dao
interface TransferDao {
    @Query("SELECT * FROM transfer_tasks ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<TransferTaskEntity>>

    @Query("SELECT * FROM transfer_tasks WHERE status IN (:statuses) ORDER BY createdAt ASC")
    suspend fun getByStatuses(statuses: List<TransferStatus>): List<TransferTaskEntity>

    @Query("SELECT * FROM transfer_tasks WHERE taskId = :taskId LIMIT 1")
    suspend fun getById(taskId: String): TransferTaskEntity?

    @Query("SELECT * FROM transfer_tasks WHERE telegramPeerId = :peerId AND telegramMessageId = :messageId LIMIT 1")
    suspend fun findByTelegramRef(peerId: Long, messageId: Long): TransferTaskEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(task: TransferTaskEntity)

    @Query(
        "UPDATE transfer_tasks SET status = :status, bytesTransferred = :bytes, totalBytes = :total, " +
            "speedBytesPerSec = :speed, errorMessage = :error, updatedAt = :updatedAt WHERE taskId = :taskId"
    )
    suspend fun updateProgress(
        taskId: String,
        status: TransferStatus,
        bytes: Long,
        total: Long,
        speed: Long,
        error: String?,
        updatedAt: Long
    )

    @Query("UPDATE transfer_tasks SET floodWaitUntilMs = :untilMs, retryCount = :retryCount, updatedAt = :updatedAt WHERE taskId = :taskId")
    suspend fun updateRetryMetadata(taskId: String, untilMs: Long, retryCount: Int, updatedAt: Long)

    @Query("UPDATE transfer_tasks SET telegramFileId = :tdFileId, updatedAt = :updatedAt WHERE taskId = :taskId")
    suspend fun updateTelegramFileId(taskId: String, tdFileId: Int, updatedAt: Long)

    @Query("DELETE FROM transfer_tasks WHERE taskId = :taskId")
    suspend fun deleteById(taskId: String)

    @Query("DELETE FROM transfer_tasks WHERE status IN ('QUEUED', 'PAUSED')")
    suspend fun clearActive()

    @Query("DELETE FROM transfer_tasks WHERE status = 'COMPLETED'")
    suspend fun clearCompleted()

    @Query("DELETE FROM transfer_tasks WHERE status IN ('FAILED', 'CANCELLED')")
    suspend fun clearFailed()

    @Query("DELETE FROM transfer_tasks WHERE status IN ('COMPLETED', 'CANCELLED')")
    suspend fun clearFinished()
}

@Dao
interface ActivityDao {
    @Query("SELECT * FROM activities WHERE telegramPeerId = :peerId ORDER BY timestamp DESC LIMIT :limit")
    fun observeRecentForPeer(peerId: Long, limit: Int = 12): Flow<List<ActivityEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(activity: ActivityEntity)

    @Query("DELETE FROM activities")
    suspend fun clearAll()
}

@Dao
interface SyncCheckpointDao {
    @Query("SELECT * FROM sync_checkpoints WHERE telegramPeerId = :peerId LIMIT 1")
    suspend fun getForPeer(peerId: Long): SyncCheckpointEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(checkpoint: SyncCheckpointEntity)

    @Query("DELETE FROM sync_checkpoints")
    suspend fun clearAll()
}

@Dao
interface AutoBackupRecordDao {
    @Query("SELECT COUNT(*) FROM auto_backup_records WHERE telegramPeerId = :peerId AND (docUri = :docUri OR sha256 = :sha256)")
    suspend fun countExisting(peerId: Long, docUri: String, sha256: String): Int

    @Query("SELECT * FROM auto_backup_records WHERE docUri = :docUri LIMIT 1")
    suspend fun getByDocUri(docUri: String): AutoBackupRecordEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(record: AutoBackupRecordEntity)

    @Query("DELETE FROM auto_backup_records")
    suspend fun clearAll()
}
