package com.nexo.cloud.an.core.model

import kotlinx.serialization.Serializable

enum class MediaCategory {
    PHOTO,
    VIDEO,
    DOCUMENT,
    AUDIO,
    ARCHIVE,
    OTHER
}

enum class LinkStatus {
    LINKED,
    MISSING_ON_CLOUD
}

enum class TransferType {
    UPLOAD,
    DOWNLOAD
}

enum class TransferStatus {
    QUEUED,
    RUNNING,
    PAUSED,
    COMPLETED,
    FAILED,
    CANCELLED
}

enum class PeerType {
    SAVED_MESSAGES,
    PRIVATE_CHANNEL
}

data class StoragePeer(
    val peerId: Long,
    val title: String,
    val type: PeerType,
    val username: String? = null
)

sealed interface TelegramAuthState {
    data object Uninitialized : TelegramAuthState
    data object MissingCredentials : TelegramAuthState
    data object WaitPhoneNumber : TelegramAuthState
    data class WaitCode(val codeHint: String? = null) : TelegramAuthState
    data object WaitPassword : TelegramAuthState
    data class Connected(
        val userId: Long,
        val displayName: String,
        val username: String?
    ) : TelegramAuthState
    data object LoggingOut : TelegramAuthState
    data class Error(val message: String) : TelegramAuthState
}

enum class SortOption {
    NEWEST,
    OLDEST,
    NAME_ASC,
    SIZE_DESC
}

enum class GridMode {
    GRID,
    LIST
}

enum class GridSizeSetting {
    AUTO,
    COMPACT,
    LARGE
}

enum class ThemeMode {
    LIGHT,
    DARK,
    SYSTEM
}

enum class DeleteChoice {
    DEVICE_ONLY,
    CLOUD_AND_DEVICE,
    CANCEL
}

@Serializable
data class BackupPayloadV1(
    val schemaVersion: Int = 1,
    val exportedAt: Long,
    val peers: List<BackupPeerRef> = emptyList(),
    val folders: List<BackupFolderRecord> = emptyList(),
    val fileOverrides: List<BackupFileOverride> = emptyList()
)

@Serializable
data class BackupPeerRef(
    val peerId: Long,
    val title: String,
    val type: String
)

@Serializable
data class BackupFolderRecord(
    val folderId: String,
    val telegramPeerId: Long,
    val folderName: String,
    val parentFolderId: String? = null,
    val colorKey: String = "blue",
    val createdAt: Long
)

@Serializable
data class BackupFileOverride(
    val clientFileId: String,
    val telegramPeerId: Long,
    val telegramMessageId: Long,
    val displayFileName: String,
    val folderId: String? = null,
    val isFavorite: Boolean = false,
    val tagsCsv: String = ""
)
