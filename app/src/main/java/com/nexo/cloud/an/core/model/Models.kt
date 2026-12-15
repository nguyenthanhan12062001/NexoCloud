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
    PRIVATE_CHANNEL,
    SHARED_GROUP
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
        val username: String?,
        val isPremium: Boolean = false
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

enum class SmartFilter {
    ALL,
    FAVORITES,
    LARGE_FILES,
    UNFILED,
    OFFLINE_READY,
    DUPLICATES,
    TRASH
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
    MOVE_TO_TRASH,
    CLOUD_AND_DEVICE,
    CANCEL
}

enum class SecureScreenMode {
    OFF,
    VAULT_AND_PREVIEW,
    WHOLE_APP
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
data class BackupEnvelopeV2(
    val schemaVersion: Int = 2,
    val encrypted: Boolean = true,
    val saltBase64: String,
    val ivBase64: String,
    val ciphertextBase64: String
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
    val createdAt: Long,
    val isVault: Boolean = false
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

@Serializable
data class RemoteChannelVersion(
    val versionName: String,
    val versionCode: Int,
    val releaseDate: String = "",
    val tag: String = "",
    val releaseNotes: String = ""
)

@Serializable
data class RemoteVersionManifest(
    val activeChannel: String = "stable",
    val minimumSupportedVersionCode: Int = 1,
    val stable: RemoteChannelVersion? = null,
    val beta: RemoteChannelVersion? = null
)

@Serializable
data class GitHubReleaseAsset(
    val name: String = "",
    val browser_download_url: String = ""
)

@Serializable
data class GitHubReleaseSummary(
    val tag_name: String = "",
    val html_url: String = "",
    val prerelease: Boolean = false,
    val body: String? = null,
    val assets: List<GitHubReleaseAsset> = emptyList()
)

data class AppUpdateInfo(
    val channel: String,
    val currentVersionName: String,
    val currentVersionCode: Int,
    val latestVersionName: String,
    val latestVersionCode: Int,
    val minimumSupportedVersionCode: Int,
    val releaseNotes: String,
    val releaseUrl: String,
    val apkDownloadUrl: String? = null,
    val isUpdateAvailable: Boolean,
    val isBelowMinimumSupported: Boolean
)
