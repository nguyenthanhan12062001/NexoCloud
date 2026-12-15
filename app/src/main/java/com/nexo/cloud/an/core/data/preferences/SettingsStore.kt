package com.nexo.cloud.an.core.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.nexo.cloud.an.BuildConfig
import com.nexo.cloud.an.core.model.GridSizeSetting
import com.nexo.cloud.an.core.model.MediaCategory
import com.nexo.cloud.an.core.model.PeerType
import com.nexo.cloud.an.core.model.SecureScreenMode
import com.nexo.cloud.an.core.model.StoragePeer
import com.nexo.cloud.an.core.model.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.nexoDataStore: DataStore<Preferences> by preferencesDataStore(name = "nexocloud_prefs")

data class AppPreferences(
    val activePeerId: Long = 0L,
    val activePeerTitle: String = "Saved Messages",
    val activePeerType: PeerType = PeerType.SAVED_MESSAGES,
    val languageCode: String = "system",
    val onboardingCompleted: Boolean = false,
    val featureDiscoveryCompleted: Boolean = false,
    val featureDiscoveryStep: Int = 0,
    val themeMode: ThemeMode = ThemeMode.LIGHT,
    val gridSizeSetting: GridSizeSetting = GridSizeSetting.AUTO,
    val backgroundTransferEnabled: Boolean = true,
    val notificationsEnabled: Boolean = true,
    val autoDownloadPreviews: Boolean = false,
    val confirmBeforeDelete: Boolean = true,
    val preserveOriginalPhotoQuality: Boolean = true,
    val maxUploadFileSizeBytes: Long = DEFAULT_MAX_UPLOAD_BYTES,
    val isTelegramPremium: Boolean = false,
    val tdlibCacheLimitMb: Int = 2048,
    val downloadDirectoryLabel: String = "Download/NexoCloud",
    val updateChannel: String = BuildConfig.RELEASE_CHANNEL,
    val autoUpdateEnabled: Boolean = true,
    val lastUpdateCheckAt: Long = 0L,
    val lastPromptedUpdateCode: Int = 0,
    val appLockEnabled: Boolean = false,
    val appLockPinHash: String? = null,
    val secureScreenMode: SecureScreenMode = SecureScreenMode.OFF,
    val lastUploadFolderId: String? = null,
    val recentFolderIds: List<String> = emptyList(),
    val autoMetadataBackupEnabled: Boolean = false,
    val lastAutoMetadataBackupAt: Long = 0L,
    val autoPhotoBackupEnabled: Boolean = false,
    val autoPhotoBackupFolderUri: String? = null,
    val autoPhotoBackupFolderLabel: String = "",
    val autoPhotoBackupTargetFolderId: String? = null,
    val autoPhotoBackupOrganizeByMonth: Boolean = false,
    val autoPhotoBackupRequireCharging: Boolean = false,
    val autoPhotoBackupWifiOnly: Boolean = true,
    val autoPhotoBackupDeleteOriginal: Boolean = false,
    val autoPhotoBackupAllTypes: Boolean = false,
    val autoPhotoBackupCategories: Set<MediaCategory> = setOf(MediaCategory.PHOTO, MediaCategory.VIDEO),
    val autoPhotoBackupLastRunAt: Long = 0L,
    val backgroundPermissionPrompted: Boolean = false,
    val pinnedSharedPeerIds: Set<Long> = emptySet()
) {
    val effectiveMaxUploadBytes: Long
        get() = if (isTelegramPremium) TELEGRAM_PREMIUM_MAX_UPLOAD_BYTES else TELEGRAM_MAX_UPLOAD_BYTES

    companion object {
        // Safe ceiling under Telegram's 2 GB per-file upload limit for standard accounts
        const val TELEGRAM_MAX_UPLOAD_BYTES = 2000L * 1024L * 1024L
        // Safe ceiling under Telegram Premium's 4 GB per-file upload limit
        const val TELEGRAM_PREMIUM_MAX_UPLOAD_BYTES = 4000L * 1024L * 1024L
        const val DEFAULT_MAX_UPLOAD_BYTES = TELEGRAM_MAX_UPLOAD_BYTES
    }
}

class SettingsStore(private val context: Context) {

    private object Keys {
        val ACTIVE_PEER_ID = longPreferencesKey("active_peer_id")
        val ACTIVE_PEER_TITLE = stringPreferencesKey("active_peer_title")
        val ACTIVE_PEER_TYPE = stringPreferencesKey("active_peer_type")
        val LANGUAGE_CODE = stringPreferencesKey("language_code")
        val ONBOARDING_COMPLETED = booleanPreferencesKey("onboarding_completed")
        val FEATURE_DISCOVERY_COMPLETED = booleanPreferencesKey("feature_discovery_completed")
        val FEATURE_DISCOVERY_STEP = intPreferencesKey("feature_discovery_step")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val GRID_SIZE = stringPreferencesKey("grid_size")
        val BACKGROUND_TRANSFER = booleanPreferencesKey("background_transfer")
        val NOTIFICATIONS = booleanPreferencesKey("notifications")
        val AUTO_DOWNLOAD_PREVIEWS = booleanPreferencesKey("auto_download_previews")
        val CONFIRM_BEFORE_DELETE = booleanPreferencesKey("confirm_before_delete")
        val PRESERVE_ORIGINAL_PHOTO_QUALITY = booleanPreferencesKey("preserve_original_photo_quality")
        val MAX_UPLOAD_FILE_BYTES = longPreferencesKey("max_upload_file_bytes")
        val IS_TELEGRAM_PREMIUM = booleanPreferencesKey("is_telegram_premium")
        val TDLIB_CACHE_LIMIT_MB = intPreferencesKey("tdlib_cache_limit_mb")
        val DOWNLOAD_DIR_LABEL = stringPreferencesKey("download_dir_label")
        val UPDATE_CHANNEL = stringPreferencesKey("update_channel")
        val AUTO_UPDATE_ENABLED = booleanPreferencesKey("auto_update_enabled")
        val LAST_UPDATE_CHECK_AT = longPreferencesKey("last_update_check_at")
        val LAST_PROMPTED_UPDATE_CODE = intPreferencesKey("last_prompted_update_code")
        val APP_LOCK_ENABLED = booleanPreferencesKey("app_lock_enabled")
        val APP_LOCK_PIN_HASH = stringPreferencesKey("app_lock_pin_hash")
        val SECURE_SCREEN_MODE = stringPreferencesKey("secure_screen_mode")
        val LAST_UPLOAD_FOLDER_ID = stringPreferencesKey("last_upload_folder_id")
        val RECENT_FOLDER_IDS = stringPreferencesKey("recent_folder_ids")
        val AUTO_METADATA_BACKUP = booleanPreferencesKey("auto_metadata_backup")
        val LAST_AUTO_METADATA_BACKUP_AT = longPreferencesKey("last_auto_metadata_backup_at")
        val AUTO_PHOTO_BACKUP_ENABLED = booleanPreferencesKey("auto_photo_backup_enabled")
        val AUTO_PHOTO_BACKUP_FOLDER_URI = stringPreferencesKey("auto_photo_backup_folder_uri")
        val AUTO_PHOTO_BACKUP_FOLDER_LABEL = stringPreferencesKey("auto_photo_backup_folder_label")
        val AUTO_PHOTO_BACKUP_TARGET_FOLDER_ID = stringPreferencesKey("auto_photo_backup_target_folder_id")
        val AUTO_PHOTO_BACKUP_ORGANIZE_MONTH = booleanPreferencesKey("auto_photo_backup_organize_month")
        val AUTO_PHOTO_BACKUP_REQUIRE_CHARGING = booleanPreferencesKey("auto_photo_backup_require_charging")
        val AUTO_PHOTO_BACKUP_WIFI_ONLY = booleanPreferencesKey("auto_photo_backup_wifi_only")
        val AUTO_PHOTO_BACKUP_DELETE_ORIG = booleanPreferencesKey("auto_photo_backup_delete_orig")
        val AUTO_PHOTO_BACKUP_ALL_TYPES = booleanPreferencesKey("auto_photo_backup_all_types")
        val AUTO_PHOTO_BACKUP_CATEGORIES = stringSetPreferencesKey("auto_photo_backup_categories")
        val AUTO_PHOTO_BACKUP_LAST_RUN = longPreferencesKey("auto_photo_backup_last_run")
        val BACKGROUND_PERMISSION_PROMPTED = booleanPreferencesKey("background_permission_prompted")
        val PINNED_SHARED_PEER_IDS = stringSetPreferencesKey("pinned_shared_peer_ids")
    }

    val preferences: Flow<AppPreferences> = context.nexoDataStore.data.map { prefs ->
        val isPremium = prefs[Keys.IS_TELEGRAM_PREMIUM] ?: false
        val maxCeiling = if (isPremium) {
            AppPreferences.TELEGRAM_PREMIUM_MAX_UPLOAD_BYTES
        } else {
            AppPreferences.TELEGRAM_MAX_UPLOAD_BYTES
        }
        AppPreferences(
            activePeerId = prefs[Keys.ACTIVE_PEER_ID] ?: 0L,
            activePeerTitle = prefs[Keys.ACTIVE_PEER_TITLE] ?: "Saved Messages",
            activePeerType = runCatching {
                PeerType.valueOf(prefs[Keys.ACTIVE_PEER_TYPE] ?: PeerType.SAVED_MESSAGES.name)
            }.getOrDefault(PeerType.SAVED_MESSAGES),
            languageCode = prefs[Keys.LANGUAGE_CODE] ?: "system",
            onboardingCompleted = prefs[Keys.ONBOARDING_COMPLETED] ?: false,
            featureDiscoveryCompleted = prefs[Keys.FEATURE_DISCOVERY_COMPLETED] ?: false,
            featureDiscoveryStep = prefs[Keys.FEATURE_DISCOVERY_STEP] ?: 0,
            themeMode = runCatching {
                ThemeMode.valueOf(prefs[Keys.THEME_MODE] ?: ThemeMode.LIGHT.name)
            }.getOrDefault(ThemeMode.LIGHT),
            gridSizeSetting = runCatching {
                GridSizeSetting.valueOf(prefs[Keys.GRID_SIZE] ?: GridSizeSetting.AUTO.name)
            }.getOrDefault(GridSizeSetting.AUTO),
            backgroundTransferEnabled = prefs[Keys.BACKGROUND_TRANSFER] ?: true,
            notificationsEnabled = prefs[Keys.NOTIFICATIONS] ?: true,
            autoDownloadPreviews = prefs[Keys.AUTO_DOWNLOAD_PREVIEWS] ?: false,
            confirmBeforeDelete = prefs[Keys.CONFIRM_BEFORE_DELETE] ?: true,
            preserveOriginalPhotoQuality = prefs[Keys.PRESERVE_ORIGINAL_PHOTO_QUALITY] ?: true,
            maxUploadFileSizeBytes = (prefs[Keys.MAX_UPLOAD_FILE_BYTES] ?: AppPreferences.DEFAULT_MAX_UPLOAD_BYTES)
                .coerceIn(10L * 1024L * 1024L, maxCeiling),
            isTelegramPremium = isPremium,
            tdlibCacheLimitMb = (prefs[Keys.TDLIB_CACHE_LIMIT_MB] ?: 2048).coerceIn(256, 16384),
            downloadDirectoryLabel = prefs[Keys.DOWNLOAD_DIR_LABEL] ?: "Download/NexoCloud",
            updateChannel = prefs[Keys.UPDATE_CHANNEL] ?: BuildConfig.RELEASE_CHANNEL,
            autoUpdateEnabled = prefs[Keys.AUTO_UPDATE_ENABLED] ?: true,
            lastUpdateCheckAt = prefs[Keys.LAST_UPDATE_CHECK_AT] ?: 0L,
            lastPromptedUpdateCode = prefs[Keys.LAST_PROMPTED_UPDATE_CODE] ?: 0,
            appLockEnabled = prefs[Keys.APP_LOCK_ENABLED] ?: false,
            appLockPinHash = prefs[Keys.APP_LOCK_PIN_HASH],
            secureScreenMode = runCatching {
                SecureScreenMode.valueOf(prefs[Keys.SECURE_SCREEN_MODE] ?: SecureScreenMode.OFF.name)
            }.getOrDefault(SecureScreenMode.OFF),
            lastUploadFolderId = prefs[Keys.LAST_UPLOAD_FOLDER_ID]?.takeIf { it.isNotBlank() },
            recentFolderIds = prefs[Keys.RECENT_FOLDER_IDS]
                ?.split(",")
                ?.map { it.trim() }
                ?.filter { it.isNotEmpty() }
                ?: emptyList(),
            autoMetadataBackupEnabled = prefs[Keys.AUTO_METADATA_BACKUP] ?: false,
            lastAutoMetadataBackupAt = prefs[Keys.LAST_AUTO_METADATA_BACKUP_AT] ?: 0L,
            autoPhotoBackupEnabled = prefs[Keys.AUTO_PHOTO_BACKUP_ENABLED] ?: false,
            autoPhotoBackupFolderUri = prefs[Keys.AUTO_PHOTO_BACKUP_FOLDER_URI],
            autoPhotoBackupFolderLabel = prefs[Keys.AUTO_PHOTO_BACKUP_FOLDER_LABEL] ?: "",
            autoPhotoBackupTargetFolderId = prefs[Keys.AUTO_PHOTO_BACKUP_TARGET_FOLDER_ID]?.takeIf { it.isNotBlank() },
            autoPhotoBackupOrganizeByMonth = prefs[Keys.AUTO_PHOTO_BACKUP_ORGANIZE_MONTH] ?: false,
            autoPhotoBackupRequireCharging = prefs[Keys.AUTO_PHOTO_BACKUP_REQUIRE_CHARGING] ?: false,
            autoPhotoBackupWifiOnly = prefs[Keys.AUTO_PHOTO_BACKUP_WIFI_ONLY] ?: true,
            autoPhotoBackupDeleteOriginal = prefs[Keys.AUTO_PHOTO_BACKUP_DELETE_ORIG] ?: false,
            autoPhotoBackupAllTypes = prefs[Keys.AUTO_PHOTO_BACKUP_ALL_TYPES] ?: false,
            autoPhotoBackupCategories = prefs[Keys.AUTO_PHOTO_BACKUP_CATEGORIES]
                ?.mapNotNull { raw -> runCatching { MediaCategory.valueOf(raw) }.getOrNull() }
                ?.toSet()
                ?.takeIf { it.isNotEmpty() }
                ?: setOf(MediaCategory.PHOTO, MediaCategory.VIDEO),
            autoPhotoBackupLastRunAt = prefs[Keys.AUTO_PHOTO_BACKUP_LAST_RUN] ?: 0L,
            backgroundPermissionPrompted = prefs[Keys.BACKGROUND_PERMISSION_PROMPTED] ?: false,
            pinnedSharedPeerIds = prefs[Keys.PINNED_SHARED_PEER_IDS]
                ?.mapNotNull { it.toLongOrNull() }
                ?.toSet()
                ?: emptySet()
        )
    }

    suspend fun setActivePeer(peer: StoragePeer) {
        context.nexoDataStore.edit { prefs ->
            prefs[Keys.ACTIVE_PEER_ID] = peer.peerId
            prefs[Keys.ACTIVE_PEER_TITLE] = peer.title
            prefs[Keys.ACTIVE_PEER_TYPE] = peer.type.name
        }
    }

    suspend fun resetActivePeer() {
        context.nexoDataStore.edit { prefs ->
            prefs[Keys.ACTIVE_PEER_ID] = 0L
            prefs[Keys.ACTIVE_PEER_TITLE] = "Saved Messages"
            prefs[Keys.ACTIVE_PEER_TYPE] = PeerType.SAVED_MESSAGES.name
            prefs[Keys.IS_TELEGRAM_PREMIUM] = false
            prefs.remove(Keys.PINNED_SHARED_PEER_IDS)
        }
    }

    suspend fun addPinnedSharedPeer(peerId: Long) {
        if (peerId == 0L) return
        context.nexoDataStore.edit { prefs ->
            val current = prefs[Keys.PINNED_SHARED_PEER_IDS]?.toMutableSet() ?: mutableSetOf()
            current.add(peerId.toString())
            prefs[Keys.PINNED_SHARED_PEER_IDS] = current
        }
    }

    suspend fun removePinnedSharedPeer(peerId: Long) {
        context.nexoDataStore.edit { prefs ->
            val current = prefs[Keys.PINNED_SHARED_PEER_IDS]?.toMutableSet() ?: return@edit
            if (current.remove(peerId.toString())) {
                prefs[Keys.PINNED_SHARED_PEER_IDS] = current
            }
        }
    }

    suspend fun setLanguageCode(code: String) {
        context.nexoDataStore.edit { it[Keys.LANGUAGE_CODE] = code }
    }

    suspend fun setOnboardingCompleted(completed: Boolean) {
        context.nexoDataStore.edit { it[Keys.ONBOARDING_COMPLETED] = completed }
    }

    suspend fun setFeatureDiscoveryStep(step: Int, completed: Boolean) {
        context.nexoDataStore.edit {
            it[Keys.FEATURE_DISCOVERY_STEP] = step
            it[Keys.FEATURE_DISCOVERY_COMPLETED] = completed
        }
    }

    suspend fun replayTutorial() {
        context.nexoDataStore.edit {
            it[Keys.ONBOARDING_COMPLETED] = false
            it[Keys.FEATURE_DISCOVERY_COMPLETED] = false
            it[Keys.FEATURE_DISCOVERY_STEP] = 0
        }
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.nexoDataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setGridSizeSetting(setting: GridSizeSetting) {
        context.nexoDataStore.edit { it[Keys.GRID_SIZE] = setting.name }
    }

    suspend fun setBackgroundTransfer(enabled: Boolean) {
        context.nexoDataStore.edit { it[Keys.BACKGROUND_TRANSFER] = enabled }
    }

    suspend fun setNotificationsEnabled(enabled: Boolean) {
        context.nexoDataStore.edit { it[Keys.NOTIFICATIONS] = enabled }
    }

    suspend fun setAutoDownloadPreviews(enabled: Boolean) {
        context.nexoDataStore.edit { it[Keys.AUTO_DOWNLOAD_PREVIEWS] = enabled }
    }

    suspend fun setConfirmBeforeDelete(enabled: Boolean) {
        context.nexoDataStore.edit { it[Keys.CONFIRM_BEFORE_DELETE] = enabled }
    }

    suspend fun setPreserveOriginalPhotoQuality(enabled: Boolean) {
        context.nexoDataStore.edit { it[Keys.PRESERVE_ORIGINAL_PHOTO_QUALITY] = enabled }
    }

    suspend fun setTelegramPremium(isPremium: Boolean) {
        context.nexoDataStore.edit { prefs ->
            prefs[Keys.IS_TELEGRAM_PREMIUM] = isPremium
            val currentMax = prefs[Keys.MAX_UPLOAD_FILE_BYTES] ?: AppPreferences.DEFAULT_MAX_UPLOAD_BYTES
            if (!isPremium && currentMax > AppPreferences.TELEGRAM_MAX_UPLOAD_BYTES) {
                prefs[Keys.MAX_UPLOAD_FILE_BYTES] = AppPreferences.TELEGRAM_MAX_UPLOAD_BYTES
            }
        }
    }

    suspend fun setMaxUploadFileSizeBytes(bytes: Long, isPremium: Boolean = false) {
        val ceiling = if (isPremium) {
            AppPreferences.TELEGRAM_PREMIUM_MAX_UPLOAD_BYTES
        } else {
            AppPreferences.TELEGRAM_MAX_UPLOAD_BYTES
        }
        val clamped = bytes.coerceIn(10L * 1024L * 1024L, ceiling)
        context.nexoDataStore.edit { it[Keys.MAX_UPLOAD_FILE_BYTES] = clamped }
    }

    suspend fun setTdlibCacheLimitMb(limitMb: Int) {
        context.nexoDataStore.edit { it[Keys.TDLIB_CACHE_LIMIT_MB] = limitMb.coerceIn(256, 16384) }
    }

    suspend fun setUpdateChannel(channel: String) {
        context.nexoDataStore.edit {
            it[Keys.UPDATE_CHANNEL] = channel.lowercase()
            it[Keys.LAST_UPDATE_CHECK_AT] = 0L
            it[Keys.LAST_PROMPTED_UPDATE_CODE] = 0
        }
    }

    suspend fun setAutoUpdateEnabled(enabled: Boolean) {
        context.nexoDataStore.edit { it[Keys.AUTO_UPDATE_ENABLED] = enabled }
    }

    suspend fun setLastUpdateCheckAt(timestamp: Long) {
        context.nexoDataStore.edit { it[Keys.LAST_UPDATE_CHECK_AT] = timestamp }
    }

    suspend fun setLastPromptedUpdateCode(code: Int) {
        context.nexoDataStore.edit { it[Keys.LAST_PROMPTED_UPDATE_CODE] = code }
    }

    suspend fun setAppLock(enabled: Boolean, pinHash: String? = null) {
        context.nexoDataStore.edit {
            it[Keys.APP_LOCK_ENABLED] = enabled
            if (pinHash != null) {
                it[Keys.APP_LOCK_PIN_HASH] = pinHash
            } else if (!enabled) {
                it.remove(Keys.APP_LOCK_PIN_HASH)
            }
        }
    }

    suspend fun setSecureScreenMode(mode: SecureScreenMode) {
        context.nexoDataStore.edit { it[Keys.SECURE_SCREEN_MODE] = mode.name }
    }

    suspend fun setLastUploadFolderId(folderId: String?) {
        context.nexoDataStore.edit { prefs ->
            if (folderId.isNullOrBlank()) {
                prefs.remove(Keys.LAST_UPLOAD_FOLDER_ID)
            } else {
                prefs[Keys.LAST_UPLOAD_FOLDER_ID] = folderId
            }
        }
    }

    suspend fun recordRecentFolder(folderId: String) {
        if (folderId.isBlank()) return
        context.nexoDataStore.edit { prefs ->
            val current = prefs[Keys.RECENT_FOLDER_IDS]
                ?.split(",")
                ?.map { it.trim() }
                ?.filter { it.isNotEmpty() && it != folderId }
                ?: emptyList()
            val updated = (listOf(folderId) + current).take(5)
            prefs[Keys.RECENT_FOLDER_IDS] = updated.joinToString(",")
        }
    }

    suspend fun setAutoMetadataBackup(enabled: Boolean) {
        context.nexoDataStore.edit { it[Keys.AUTO_METADATA_BACKUP] = enabled }
    }

    suspend fun setLastAutoMetadataBackupAt(timestamp: Long) {
        context.nexoDataStore.edit { it[Keys.LAST_AUTO_METADATA_BACKUP_AT] = timestamp }
    }

    suspend fun setAutoPhotoBackupConfig(
        enabled: Boolean? = null,
        folderUri: String? = null,
        folderLabel: String? = null,
        targetFolderId: String? = null,
        clearTargetFolderId: Boolean = false,
        organizeByMonth: Boolean? = null,
        requireCharging: Boolean? = null,
        wifiOnly: Boolean? = null,
        deleteOriginal: Boolean? = null
    ) {
        context.nexoDataStore.edit { prefs ->
            if (enabled != null) prefs[Keys.AUTO_PHOTO_BACKUP_ENABLED] = enabled
            if (folderUri != null) prefs[Keys.AUTO_PHOTO_BACKUP_FOLDER_URI] = folderUri
            if (folderLabel != null) prefs[Keys.AUTO_PHOTO_BACKUP_FOLDER_LABEL] = folderLabel
            if (clearTargetFolderId) {
                prefs.remove(Keys.AUTO_PHOTO_BACKUP_TARGET_FOLDER_ID)
            } else if (targetFolderId != null) {
                prefs[Keys.AUTO_PHOTO_BACKUP_TARGET_FOLDER_ID] = targetFolderId
            }
            if (organizeByMonth != null) prefs[Keys.AUTO_PHOTO_BACKUP_ORGANIZE_MONTH] = organizeByMonth
            if (requireCharging != null) prefs[Keys.AUTO_PHOTO_BACKUP_REQUIRE_CHARGING] = requireCharging
            if (wifiOnly != null) prefs[Keys.AUTO_PHOTO_BACKUP_WIFI_ONLY] = wifiOnly
            if (deleteOriginal != null) prefs[Keys.AUTO_PHOTO_BACKUP_DELETE_ORIG] = deleteOriginal
        }
    }

    suspend fun setAutoPhotoBackupFileTypes(allTypes: Boolean, categories: Set<MediaCategory>) {
        val sanitized = if (categories.isEmpty()) {
            setOf(MediaCategory.PHOTO, MediaCategory.VIDEO)
        } else {
            categories
        }
        context.nexoDataStore.edit { prefs ->
            prefs[Keys.AUTO_PHOTO_BACKUP_ALL_TYPES] = allTypes
            prefs[Keys.AUTO_PHOTO_BACKUP_CATEGORIES] = sanitized.map { it.name }.toSet()
        }
    }

    suspend fun setAutoPhotoBackupLastRunAt(timestamp: Long) {
        context.nexoDataStore.edit { it[Keys.AUTO_PHOTO_BACKUP_LAST_RUN] = timestamp }
    }

    suspend fun setBackgroundPermissionPrompted(prompted: Boolean) {
        context.nexoDataStore.edit { it[Keys.BACKGROUND_PERMISSION_PROMPTED] = prompted }
    }
}
