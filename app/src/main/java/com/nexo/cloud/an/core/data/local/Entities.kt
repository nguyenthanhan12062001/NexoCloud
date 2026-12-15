package com.nexo.cloud.an.core.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.nexo.cloud.an.core.model.LinkStatus
import com.nexo.cloud.an.core.model.MediaCategory
import com.nexo.cloud.an.core.model.TransferStatus
import com.nexo.cloud.an.core.model.TransferType

@Entity(
    tableName = "files",
    indices = [
        Index(value = ["telegramPeerId", "telegramMessageId"], unique = true),
        Index(value = ["telegramPeerId", "folderId"]),
        Index(value = ["telegramPeerId", "category"]),
        Index(value = ["telegramPeerId", "sha256"]),
        Index(value = ["telegramPeerId", "isTrashed"])
    ]
)
data class FileEntity(
    @PrimaryKey val clientFileId: String,
    val telegramPeerId: Long,
    val telegramMessageId: Long,
    val telegramFileId: Int,
    val fileName: String,
    val originalFileName: String,
    val mimeType: String?,
    val fileSize: Long,
    val category: MediaCategory,
    val folderId: String?,
    val isFavorite: Boolean = false,
    val tagsCsv: String = "",
    val uploadedAt: Long,
    val durationSec: Int? = null,
    val width: Int? = null,
    val height: Int? = null,
    val thumbnailCachePath: String? = null,
    val localFilePath: String? = null,
    val isUserDownloaded: Boolean = false,
    val linkStatus: LinkStatus = LinkStatus.LINKED,
    val sha256: String? = null,
    val isTrashed: Boolean = false,
    val trashedAt: Long? = null
)

@Entity(
    tableName = "folders",
    indices = [
        Index(value = ["telegramPeerId", "parentFolderId"])
    ]
)
data class FolderEntity(
    @PrimaryKey val folderId: String,
    val telegramPeerId: Long,
    val folderName: String,
    val parentFolderId: String? = null,
    val colorKey: String = "blue",
    val createdAt: Long,
    val isVault: Boolean = false
)

@Entity(
    tableName = "transfer_tasks",
    indices = [Index(value = ["status"]), Index(value = ["telegramPeerId"])]
)
data class TransferTaskEntity(
    @PrimaryKey val taskId: String,
    val type: TransferType,
    val clientFileId: String?,
    val telegramPeerId: Long,
    val telegramMessageId: Long = 0L,
    val telegramFileId: Int = 0,
    val fileName: String,
    val mimeType: String?,
    val folderId: String? = null,
    val sourceUriString: String? = null,
    val stagingFilePath: String? = null,
    val deleteOriginalAfterUpload: Boolean = false,
    val status: TransferStatus,
    val bytesTransferred: Long = 0L,
    val totalBytes: Long = 0L,
    val speedBytesPerSec: Long = 0L,
    val errorMessage: String? = null,
    val createdAt: Long,
    val updatedAt: Long,
    val sha256: String? = null,
    val isAutoBackup: Boolean = false,
    val floodWaitUntilMs: Long = 0L,
    val retryCount: Int = 0,
    val skipDuplicates: Boolean = false
)

@Entity(
    tableName = "activities",
    indices = [Index(value = ["telegramPeerId", "timestamp"])]
)
data class ActivityEntity(
    @PrimaryKey val activityId: String,
    val telegramPeerId: Long,
    val title: String,
    val type: String,
    val timestamp: Long
)

@Entity(tableName = "sync_checkpoints")
data class SyncCheckpointEntity(
    @PrimaryKey val telegramPeerId: Long,
    val lastSyncedMessageId: Long,
    val lastSyncedAt: Long
)

@Entity(
    tableName = "auto_backup_records",
    indices = [Index(value = ["telegramPeerId", "sha256"])]
)
data class AutoBackupRecordEntity(
    @PrimaryKey val docUri: String,
    val sha256: String,
    val telegramPeerId: Long,
    val backedUpAt: Long,
    val fileSize: Long = 0L,
    val lastModified: Long = 0L
)
