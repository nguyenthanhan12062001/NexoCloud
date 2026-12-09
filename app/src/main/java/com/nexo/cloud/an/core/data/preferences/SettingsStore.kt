package com.nexo.cloud.an.core.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.nexo.cloud.an.core.model.GridSizeSetting
import com.nexo.cloud.an.core.model.PeerType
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
    val quotaDisplayLimitBytes: Long = 50L * 1024L * 1024L * 1024L,
    val downloadDirectoryLabel: String = "Download/NexoCloud"
)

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
        val QUOTA_LIMIT_BYTES = longPreferencesKey("quota_limit_bytes")
        val DOWNLOAD_DIR_LABEL = stringPreferencesKey("download_dir_label")
    }

    val preferences: Flow<AppPreferences> = context.nexoDataStore.data.map { prefs ->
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
            quotaDisplayLimitBytes = prefs[Keys.QUOTA_LIMIT_BYTES] ?: (50L * 1024L * 1024L * 1024L),
            downloadDirectoryLabel = prefs[Keys.DOWNLOAD_DIR_LABEL] ?: "Download/NexoCloud"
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
}
