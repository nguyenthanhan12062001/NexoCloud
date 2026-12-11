package com.nexo.cloud.an.ui.screens

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.HelpOutline
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.documentfile.provider.DocumentFile
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.nexo.cloud.an.BuildConfig
import com.nexo.cloud.an.R
import com.nexo.cloud.an.core.data.preferences.AppPreferences
import com.nexo.cloud.an.core.model.AppUpdateInfo
import com.nexo.cloud.an.core.model.GridSizeSetting
import com.nexo.cloud.an.core.model.PeerType
import com.nexo.cloud.an.core.model.StoragePeer
import com.nexo.cloud.an.core.model.TelegramAuthState
import com.nexo.cloud.an.core.model.ThemeMode
import com.nexo.cloud.an.core.update.AppUpdateChecker
import com.nexo.cloud.an.core.util.BackgroundPermissionHelper
import com.nexo.cloud.an.ui.components.AboutAppDialog
import com.nexo.cloud.an.ui.components.FeatureDiscoveryBanner
import com.nexo.cloud.an.ui.components.NexoBentoCard
import com.nexo.cloud.an.ui.components.PeerPickerBottomSheet
import com.nexo.cloud.an.ui.components.SetAppPinDialog
import com.nexo.cloud.an.ui.components.TelegramAuthSheet
import com.nexo.cloud.an.ui.components.isNexoDarkSurface
import com.nexo.cloud.an.ui.theme.NexoColors
import com.nexo.cloud.an.ui.util.Formatters

@Composable
fun SettingsScreen(
    preferences: AppPreferences,
    authState: TelegramAuthState,
    authError: String?,
    isAuthLoading: Boolean,
    availablePeers: List<StoragePeer>,
    cacheSizeBytes: Long,
    isCheckingUpdates: Boolean,
    availableUpdate: AppUpdateInfo?,
    showDiscoveryBanner: Boolean,
    onDismissDiscovery: () -> Unit,
    onSkipDiscovery: () -> Unit,
    onSubmitPhone: (String) -> Unit,
    onSubmitCode: (String) -> Unit,
    onSubmitPassword: (String) -> Unit,
    onLogout: () -> Unit,
    onSwitchPeer: (StoragePeer) -> Unit,
    onSyncNow: () -> Unit,
    onBackupToSaved: () -> Unit,
    onRestoreFromSaved: () -> Unit,
    onAutoMetadataBackupChange: (Boolean) -> Unit,
    onExportJson: (Uri) -> Unit,
    onImportJson: (Uri) -> Unit,
    onSelectAutoBackupFolder: (Uri, String) -> Unit,
    onAutoPhotoBackupChange: (Boolean) -> Unit,
    onAutoPhotoBackupWifiOnlyChange: (Boolean) -> Unit,
    onAutoPhotoBackupDeleteOrigChange: (Boolean) -> Unit,
    onTriggerAutoPhotoBackupNow: () -> Unit,
    onAppLockToggle: (Boolean, String?) -> Unit,
    onClearCache: () -> Unit,
    onMaxUploadLimitChange: (Long) -> Unit,
    onThemeChange: (ThemeMode) -> Unit,
    onGridSizeChange: (GridSizeSetting) -> Unit,
    onLanguageChange: (String) -> Unit,
    onAutoUpdateChange: (Boolean) -> Unit,
    onUpdateChannelChange: (String) -> Unit,
    onCheckForUpdates: () -> Unit,
    onBackgroundTransferChange: (Boolean) -> Unit,
    onNotificationsChange: (Boolean) -> Unit,
    onAutoDownloadChange: (Boolean) -> Unit,
    onConfirmDeleteChange: (Boolean) -> Unit,
    onReplayTutorial: () -> Unit,
    isRefreshingPeers: Boolean = false,
    isCreatingChannel: Boolean = false,
    onRefreshPeers: () -> Unit = {},
    onCreatePrivateChannel: (String) -> Unit = {},
    onCreateSharedCloud: (String) -> Unit = {},
    onJoinSharedCloud: (String) -> Unit = {},
    onRequestInviteLink: (StoragePeer) -> Unit = {},
    onInviteActiveSharedPeer: () -> Unit = {},
    onPublishSharedFolders: () -> Unit = {}
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var hasNotifPerm by remember {
        mutableStateOf(BackgroundPermissionHelper.hasNotificationPermission(context))
    }
    var hasUnrestrictedBattery by remember {
        mutableStateOf(BackgroundPermissionHelper.isIgnoringBatteryOptimizations(context))
    }

    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                hasNotifPerm = BackgroundPermissionHelper.hasNotificationPermission(context)
                hasUnrestrictedBattery = BackgroundPermissionHelper.isIgnoringBatteryOptimizations(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val notifPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasNotifPerm = granted || BackgroundPermissionHelper.hasNotificationPermission(context)
    }

    var showAuthSheet by remember { mutableStateOf(false) }
    var showPeerSheet by remember { mutableStateOf(false) }
    var showThemeMenu by remember { mutableStateOf(false) }
    var showGridMenu by remember { mutableStateOf(false) }
    var showLanguageMenu by remember { mutableStateOf(false) }
    var showUpdateChannelMenu by remember { mutableStateOf(false) }
    var showUploadLimitMenu by remember { mutableStateOf(false) }
    var showSetPinDialog by remember { mutableStateOf(false) }
    var showAboutDialog by remember { mutableStateOf(false) }

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri -> uri?.let(onExportJson) }

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri -> uri?.let(onImportJson) }

    val backupTreeLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri != null) {
            val rwFlags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            runCatching {
                context.contentResolver.takePersistableUriPermission(uri, rwFlags)
            }.onFailure {
                runCatching {
                    context.contentResolver.takePersistableUriPermission(
                        uri,
                        Intent.FLAG_GRANT_READ_URI_PERMISSION
                    )
                }
            }
            val label = DocumentFile.fromTreeUri(context, uri)?.name ?: uri.lastPathSegment ?: "Selected Folder"
            onSelectAutoBackupFolder(uri, label)
        }
    }

    val languageNames = remember {
        listOf(
            "system" to null,
            "en" to "English",
            "vi" to "Tiếng Việt",
            "zh" to "中文",
            "in" to "Bahasa Indonesia",
            "ja" to "日本語",
            "ko" to "한국어",
            "th" to "ไทย",
            "es" to "Español",
            "fr" to "Français"
        )
    }

    val isConnected = authState is TelegramAuthState.Connected
    val bgHealthy = hasNotifPerm && hasUnrestrictedBattery

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(
            start = 20.dp,
            end = 20.dp,
            top = 12.dp + WindowInsets.statusBars.asPaddingValues().calculateTopPadding(),
            bottom = 28.dp
        ),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Text(
                text = stringResource(R.string.settings_title),
                style = MaterialTheme.typography.headlineLarge
            )
        }

        if (showDiscoveryBanner) {
            item {
                FeatureDiscoveryBanner(
                    message = stringResource(R.string.discovery_step_settings),
                    onGotIt = onDismissDiscovery,
                    onDismissAll = onSkipDiscovery
                )
            }
        }

        // 1. Hero Telegram Account Card
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(22.dp))
                    .background(
                        if (isConnected) {
                            Brush.linearGradient(
                                listOf(Color(0xFF1A6DFF), Color(0xFF1348B5))
                            )
                        } else {
                            Brush.linearGradient(
                                listOf(
                                    MaterialTheme.colorScheme.surface,
                                    MaterialTheme.colorScheme.surface
                                )
                            )
                        }
                    )
                    .clickable { showAuthSheet = true }
                    .testTag("settings_telegram_account_card")
            ) {
                Surface(
                    color = Color.Transparent,
                    border = if (!isConnected) {
                        BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    } else null,
                    shape = RoundedCornerShape(22.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (isConnected) Color.White.copy(alpha = 0.2f)
                                        else MaterialTheme.colorScheme.primaryContainer
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Outlined.Send,
                                    contentDescription = null,
                                    tint = if (isConnected) Color.White else MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(14.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.telegram_account_title),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = if (isConnected) Color.White else MaterialTheme.colorScheme.onSurface
                                )
                                val statusText = when (authState) {
                                    is TelegramAuthState.Connected -> stringResource(
                                        R.string.telegram_connected_status,
                                        authState.username?.let { "@$it" } ?: authState.displayName
                                    )
                                    is TelegramAuthState.MissingCredentials -> stringResource(R.string.telegram_missing_keys)
                                    else -> stringResource(R.string.telegram_disconnected_status)
                                }
                                Text(
                                    text = statusText,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (isConnected) {
                                        Color.White.copy(alpha = 0.85f)
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    }
                                )
                            }
                            Icon(
                                imageVector = Icons.Outlined.ChevronRight,
                                contentDescription = null,
                                tint = if (isConnected) Color.White.copy(alpha = 0.9f) else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }

        // 2. Background Readiness Status Hub Card
        item {
            NexoBentoCard(
                onClick = {
                    if (!hasNotifPerm && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    } else if (!hasUnrestrictedBattery) {
                        BackgroundPermissionHelper.openBatteryOptimizationSettings(context)
                    } else {
                        BackgroundPermissionHelper.openAppNotificationSettings(context)
                    }
                },
                borderColor = if (bgHealthy) {
                    NexoColors.SuccessGreen.copy(alpha = 0.35f)
                } else {
                    NexoColors.WarningAmber.copy(alpha = 0.45f)
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(14.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(
                                (if (bgHealthy) NexoColors.SuccessGreen else NexoColors.WarningAmber)
                                    .copy(alpha = 0.14f)
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (bgHealthy) Icons.Outlined.VerifiedUser else Icons.Outlined.BatteryAlert,
                            contentDescription = null,
                            tint = if (bgHealthy) NexoColors.SuccessGreen else NexoColors.WarningAmber,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.settings_bg_health_title),
                            style = MaterialTheme.typography.titleSmall
                        )
                        Text(
                            text = stringResource(
                                if (bgHealthy) R.string.settings_bg_health_ok else R.string.settings_bg_health_needs_fix
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Icon(
                        imageVector = Icons.Outlined.ChevronRight,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }

        // Storage Peer & Cloud Sync
        item {
            SettingsGroup(title = stringResource(R.string.storage_peer_label)) {
                SettingsRow(
                    icon = Icons.Outlined.BookmarkBorder,
                    iconTint = NexoColors.TintPhoto,
                    title = stringResource(R.string.storage_peer_label),
                    trailingText = preferences.activePeerTitle,
                    onClick = { showPeerSheet = true }
                )
                SettingsDivider()
                SettingsRow(
                    icon = Icons.Outlined.Sync,
                    iconTint = NexoColors.SuccessGreen,
                    title = stringResource(R.string.sync_now),
                    trailingText = null,
                    onClick = onSyncNow
                )
                if (preferences.activePeerType == PeerType.SHARED_GROUP && isConnected) {
                    SettingsDivider()
                    SettingsRow(
                        icon = Icons.Outlined.PersonAdd,
                        iconTint = NexoColors.TintPhoto,
                        title = stringResource(R.string.shared_invite_action),
                        trailingText = preferences.activePeerTitle,
                        onClick = onInviteActiveSharedPeer
                    )
                    SettingsDivider()
                    SettingsRow(
                        icon = Icons.Outlined.CloudSync,
                        iconTint = NexoColors.TintVideo,
                        title = stringResource(R.string.shared_cloud_sync_meta),
                        trailingText = null,
                        onClick = onPublishSharedFolders
                    )
                }
            }
        }

        // Security & Private Vault
        item {
            SettingsGroup(title = stringResource(R.string.section_security)) {
                SettingsSwitchRow(
                    title = stringResource(R.string.app_lock_toggle),
                    checked = preferences.appLockEnabled,
                    onCheckedChange = { enabled ->
                        if (enabled) {
                            showSetPinDialog = true
                        } else {
                            onAppLockToggle(false, null)
                        }
                    }
                )
            }
        }

        // Auto Photo Backup (WorkManager + SAF)
        item {
            SettingsGroup(title = stringResource(R.string.auto_backup_section)) {
                SettingsSwitchRow(
                    title = stringResource(R.string.auto_backup_enable),
                    checked = preferences.autoPhotoBackupEnabled,
                    onCheckedChange = { enabled ->
                        if (enabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !hasNotifPerm) {
                            notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        }
                        onAutoPhotoBackupChange(enabled)
                    }
                )
                SettingsDivider()
                SettingsRow(
                    icon = Icons.Outlined.PhotoAlbum,
                    iconTint = NexoColors.TintPhoto,
                    title = stringResource(R.string.auto_backup_pick_folder),
                    trailingText = preferences.autoPhotoBackupFolderLabel.ifBlank {
                        stringResource(R.string.auto_backup_no_folder)
                    },
                    onClick = { backupTreeLauncher.launch(null) }
                )
                SettingsDivider()
                SettingsSwitchRow(
                    title = stringResource(R.string.auto_backup_wifi_only),
                    checked = preferences.autoPhotoBackupWifiOnly,
                    onCheckedChange = onAutoPhotoBackupWifiOnlyChange
                )
                SettingsDivider()
                SettingsSwitchRow(
                    title = stringResource(R.string.auto_backup_delete_orig),
                    checked = preferences.autoPhotoBackupDeleteOriginal,
                    onCheckedChange = onAutoPhotoBackupDeleteOrigChange
                )
                SettingsDivider()
                SettingsRow(
                    icon = Icons.Outlined.Backup,
                    iconTint = NexoColors.SuccessGreen,
                    title = stringResource(R.string.auto_backup_run_now),
                    trailingText = if (preferences.autoPhotoBackupLastRunAt > 0L) {
                        Formatters.formatRelativeTime(preferences.autoPhotoBackupLastRunAt)
                    } else null,
                    onClick = onTriggerAutoPhotoBackupNow
                )
            }
        }

        // Metadata Backup & Restore
        item {
            SettingsGroup(title = stringResource(R.string.backup_restore_section)) {
                SettingsSwitchRow(
                    title = stringResource(R.string.auto_metadata_backup_toggle),
                    checked = preferences.autoMetadataBackupEnabled,
                    onCheckedChange = onAutoMetadataBackupChange
                )
                SettingsDivider()
                SettingsRow(
                    icon = Icons.Outlined.CloudUpload,
                    iconTint = NexoColors.TintPhoto,
                    title = stringResource(R.string.backup_to_saved),
                    trailingText = if (preferences.lastAutoMetadataBackupAt > 0L) {
                        Formatters.formatRelativeTime(preferences.lastAutoMetadataBackupAt)
                    } else null,
                    onClick = onBackupToSaved
                )
                SettingsDivider()
                SettingsRow(
                    icon = Icons.Outlined.Restore,
                    iconTint = NexoColors.TintVideo,
                    title = stringResource(R.string.restore_from_saved),
                    trailingText = null,
                    onClick = onRestoreFromSaved
                )
                SettingsDivider()
                SettingsRow(
                    icon = Icons.Outlined.FileDownload,
                    iconTint = NexoColors.WarningAmber,
                    title = stringResource(R.string.export_json),
                    trailingText = null,
                    onClick = { exportLauncher.launch("nexocloud_metadata_backup_v1.json") }
                )
                SettingsDivider()
                SettingsRow(
                    icon = Icons.Outlined.FileUpload,
                    iconTint = NexoColors.TintArchive,
                    title = stringResource(R.string.import_json),
                    trailingText = null,
                    onClick = { importLauncher.launch(arrayOf("application/json", "*/*")) }
                )
            }
        }

        // Storage & Cache
        item {
            SettingsGroup(title = stringResource(R.string.section_storage)) {
                Box {
                    val uploadPresets = remember {
                        listOf(
                            50L * 1024L * 1024L,
                            100L * 1024L * 1024L,
                            250L * 1024L * 1024L,
                            500L * 1024L * 1024L,
                            1024L * 1024L * 1024L,
                            AppPreferences.TELEGRAM_MAX_UPLOAD_BYTES
                        )
                    }
                    SettingsRow(
                        icon = Icons.Outlined.CloudUpload,
                        iconTint = NexoColors.TintArchive,
                        title = stringResource(R.string.max_upload_limit_label),
                        trailingText = Formatters.formatBytes(preferences.maxUploadFileSizeBytes),
                        onClick = { showUploadLimitMenu = true }
                    )
                    DropdownMenu(
                        expanded = showUploadLimitMenu,
                        onDismissRequest = { showUploadLimitMenu = false }
                    ) {
                        uploadPresets.forEach { limitBytes ->
                            val isTelegramMax = limitBytes >= AppPreferences.TELEGRAM_MAX_UPLOAD_BYTES
                            val label = if (isTelegramMax) {
                                "${Formatters.formatBytes(limitBytes)} (Telegram Max)"
                            } else {
                                Formatters.formatBytes(limitBytes)
                            }
                            DropdownMenuItem(
                                text = { Text(label) },
                                onClick = {
                                    onMaxUploadLimitChange(limitBytes)
                                    showUploadLimitMenu = false
                                }
                            )
                        }
                    }
                }
                SettingsDivider()
                SettingsRow(
                    icon = Icons.Outlined.CleaningServices,
                    iconTint = NexoColors.WarningAmber,
                    title = stringResource(R.string.clear_cache),
                    trailingText = Formatters.formatBytes(cacheSizeBytes),
                    onClick = onClearCache
                )
                SettingsDivider()
                SettingsRow(
                    icon = Icons.Outlined.FolderOpen,
                    iconTint = NexoColors.TintPhoto,
                    title = stringResource(R.string.download_folder),
                    trailingText = preferences.downloadDirectoryLabel,
                    onClick = {}
                )
            }
        }

        // Appearance & Language
        item {
            SettingsGroup(title = stringResource(R.string.section_appearance)) {
                Box {
                    SettingsRow(
                        icon = Icons.Outlined.LightMode,
                        iconTint = NexoColors.WarningAmber,
                        title = stringResource(R.string.theme_label),
                        trailingText = when (preferences.themeMode) {
                            ThemeMode.LIGHT -> stringResource(R.string.theme_light)
                            ThemeMode.DARK -> stringResource(R.string.theme_dark)
                            ThemeMode.SYSTEM -> stringResource(R.string.theme_system)
                        },
                        onClick = { showThemeMenu = true }
                    )
                    DropdownMenu(expanded = showThemeMenu, onDismissRequest = { showThemeMenu = false }) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.theme_light)) },
                            onClick = { onThemeChange(ThemeMode.LIGHT); showThemeMenu = false }
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.theme_dark)) },
                            onClick = { onThemeChange(ThemeMode.DARK); showThemeMenu = false }
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.theme_system)) },
                            onClick = { onThemeChange(ThemeMode.SYSTEM); showThemeMenu = false }
                        )
                    }
                }
                SettingsDivider()
                Box {
                    SettingsRow(
                        icon = Icons.Outlined.GridView,
                        iconTint = NexoColors.TintVideo,
                        title = stringResource(R.string.grid_size_label),
                        trailingText = when (preferences.gridSizeSetting) {
                            GridSizeSetting.AUTO -> stringResource(R.string.grid_auto)
                            GridSizeSetting.COMPACT -> stringResource(R.string.grid_compact)
                            GridSizeSetting.LARGE -> stringResource(R.string.grid_large)
                        },
                        onClick = { showGridMenu = true }
                    )
                    DropdownMenu(expanded = showGridMenu, onDismissRequest = { showGridMenu = false }) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.grid_auto)) },
                            onClick = { onGridSizeChange(GridSizeSetting.AUTO); showGridMenu = false }
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.grid_compact)) },
                            onClick = { onGridSizeChange(GridSizeSetting.COMPACT); showGridMenu = false }
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.grid_large)) },
                            onClick = { onGridSizeChange(GridSizeSetting.LARGE); showGridMenu = false }
                        )
                    }
                }
                SettingsDivider()
                Box {
                    val currentLangLabel = languageNames.firstOrNull { it.first == preferences.languageCode }?.second
                        ?: stringResource(R.string.language_system)
                    SettingsRow(
                        icon = Icons.Outlined.Translate,
                        iconTint = NexoColors.SuccessGreen,
                        title = stringResource(R.string.language_label),
                        trailingText = currentLangLabel,
                        onClick = { showLanguageMenu = true }
                    )
                    DropdownMenu(expanded = showLanguageMenu, onDismissRequest = { showLanguageMenu = false }) {
                        languageNames.forEach { (code, label) ->
                            DropdownMenuItem(
                                text = { Text(label ?: stringResource(R.string.language_system)) },
                                onClick = {
                                    onLanguageChange(code)
                                    showLanguageMenu = false
                                }
                            )
                        }
                    }
                }
            }
        }

        // Other preferences & Background Permissions
        item {
            SettingsGroup(title = stringResource(R.string.section_other)) {
                SettingsSwitchRow(
                    title = stringResource(R.string.pref_background),
                    checked = preferences.backgroundTransferEnabled,
                    onCheckedChange = { enabled ->
                        if (enabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !hasNotifPerm) {
                            notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        }
                        onBackgroundTransferChange(enabled)
                    }
                )
                SettingsDivider()
                SettingsRow(
                    icon = Icons.Outlined.BatteryChargingFull,
                    iconTint = if (hasUnrestrictedBattery) NexoColors.SuccessGreen else NexoColors.WarningAmber,
                    title = stringResource(R.string.bg_perm_battery_label),
                    trailingText = stringResource(
                        if (hasUnrestrictedBattery) R.string.bg_perm_battery_unrestricted
                        else R.string.bg_perm_battery_optimized
                    ),
                    onClick = { BackgroundPermissionHelper.openBatteryOptimizationSettings(context) }
                )
                SettingsDivider()
                SettingsRow(
                    icon = Icons.Outlined.NotificationsActive,
                    iconTint = if (hasNotifPerm) NexoColors.SuccessGreen else NexoColors.WarningAmber,
                    title = stringResource(R.string.bg_perm_notif_label),
                    trailingText = stringResource(
                        if (hasNotifPerm) R.string.bg_perm_granted
                        else R.string.bg_perm_not_granted
                    ),
                    onClick = {
                        if (!hasNotifPerm && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        } else {
                            BackgroundPermissionHelper.openAppNotificationSettings(context)
                        }
                    }
                )
                SettingsDivider()
                SettingsSwitchRow(
                    title = stringResource(R.string.pref_notifications),
                    checked = preferences.notificationsEnabled,
                    onCheckedChange = { enabled ->
                        if (enabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !hasNotifPerm) {
                            notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        }
                        onNotificationsChange(enabled)
                    }
                )
                SettingsDivider()
                SettingsSwitchRow(
                    title = stringResource(R.string.pref_auto_download),
                    checked = preferences.autoDownloadPreviews,
                    onCheckedChange = onAutoDownloadChange
                )
                SettingsDivider()
                SettingsSwitchRow(
                    title = stringResource(R.string.pref_confirm_delete),
                    checked = preferences.confirmBeforeDelete,
                    onCheckedChange = onConfirmDeleteChange
                )
            }
        }

        // About, Author & App Updates
        item {
            SettingsGroup(title = stringResource(R.string.section_about)) {
                SettingsSwitchRow(
                    title = stringResource(R.string.auto_update_enable),
                    checked = preferences.autoUpdateEnabled,
                    onCheckedChange = onAutoUpdateChange
                )
                SettingsDivider()
                Box {
                    SettingsRow(
                        icon = Icons.Outlined.Tune,
                        iconTint = NexoColors.TintPhoto,
                        title = stringResource(R.string.update_channel_label),
                        trailingText = preferences.updateChannel.uppercase(),
                        onClick = { showUpdateChannelMenu = true }
                    )
                    DropdownMenu(expanded = showUpdateChannelMenu, onDismissRequest = { showUpdateChannelMenu = false }) {
                        DropdownMenuItem(
                            text = { Text("Stable") },
                            onClick = { onUpdateChannelChange("stable"); showUpdateChannelMenu = false }
                        )
                        DropdownMenuItem(
                            text = { Text("Beta") },
                            onClick = { onUpdateChannelChange("beta"); showUpdateChannelMenu = false }
                        )
                    }
                }
                SettingsDivider()
                SettingsRow(
                    icon = Icons.Outlined.SystemUpdate,
                    iconTint = NexoColors.SuccessGreen,
                    title = stringResource(R.string.update_check_action),
                    trailingText = when {
                        isCheckingUpdates -> "…"
                        availableUpdate?.isUpdateAvailable == true -> "v${availableUpdate.latestVersionName}!"
                        else -> "v${BuildConfig.VERSION_NAME}"
                    },
                    onClick = { if (!isCheckingUpdates) onCheckForUpdates() }
                )
                SettingsDivider()
                SettingsRow(
                    icon = Icons.Outlined.Code,
                    iconTint = NexoColors.TintArchive,
                    title = stringResource(R.string.about_github_repo),
                    trailingText = "NexoCloud",
                    onClick = {
                        runCatching {
                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(AppUpdateChecker.REPO_URL)))
                        }
                    }
                )
                SettingsDivider()
                SettingsRow(
                    icon = Icons.Outlined.Verified,
                    iconTint = NexoColors.TintPhoto,
                    title = stringResource(R.string.about_version),
                    trailingText = "v${BuildConfig.VERSION_NAME} (${BuildConfig.RELEASE_CHANNEL})",
                    onClick = {}
                )
                SettingsDivider()
                SettingsRow(
                    icon = Icons.Outlined.PersonOutline,
                    iconTint = NexoColors.SuccessGreen,
                    title = stringResource(R.string.about_author_label),
                    trailingText = stringResource(R.string.about_author_name),
                    onClick = { showAboutDialog = true }
                )
                SettingsDivider()
                SettingsRow(
                    icon = Icons.Outlined.Info,
                    iconTint = NexoColors.TintArchive,
                    title = stringResource(R.string.about_app_action),
                    trailingText = null,
                    onClick = { showAboutDialog = true }
                )
                SettingsDivider()
                SettingsRow(
                    icon = Icons.AutoMirrored.Outlined.HelpOutline,
                    iconTint = NexoColors.TintVideo,
                    title = stringResource(R.string.replay_tutorial),
                    trailingText = null,
                    onClick = onReplayTutorial
                )
            }
        }

        item {
            Text(
                text = "NexoCloud • ${stringResource(R.string.about_author_name)} • Workflow v${BuildConfig.WORKFLOW_VERSION}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 12.dp)
            )
        }
    }

    if (showAuthSheet) {
        TelegramAuthSheet(
            authState = authState,
            authError = authError,
            isLoading = isAuthLoading,
            onSubmitPhone = onSubmitPhone,
            onSubmitCode = onSubmitCode,
            onSubmitPassword = onSubmitPassword,
            onLogout = onLogout,
            onDismiss = { showAuthSheet = false }
        )
    }

    if (showPeerSheet) {
        PeerPickerBottomSheet(
            peers = availablePeers,
            activePeerId = preferences.activePeerId,
            isConnected = isConnected,
            isRefreshing = isRefreshingPeers,
            isCreatingChannel = isCreatingChannel,
            onRefreshPeers = onRefreshPeers,
            onCreatePrivateChannel = onCreatePrivateChannel,
            onCreateSharedCloud = onCreateSharedCloud,
            onJoinSharedCloud = onJoinSharedCloud,
            onRequestInviteLink = onRequestInviteLink,
            onSelectPeer = onSwitchPeer,
            onDismiss = { showPeerSheet = false }
        )
    }

    if (showSetPinDialog) {
        SetAppPinDialog(
            onConfirm = { pin ->
                onAppLockToggle(true, pin)
                showSetPinDialog = false
            },
            onDismiss = { showSetPinDialog = false }
        )
    }

    if (showAboutDialog) {
        AboutAppDialog(onDismiss = { showAboutDialog = false })
    }
}

@Composable
private fun SettingsGroup(
    title: String,
    content: @Composable ColumnScope.() -> Unit
) {
    Column {
        Text(
            text = title,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 6.dp, bottom = 8.dp)
        )
        NexoBentoCard(
            cornerRadius = 20.dp,
            modifier = Modifier.fillMaxWidth(),
            content = content
        )
    }
}

@Composable
private fun SettingsRow(
    icon: ImageVector,
    iconTint: Color,
    title: String,
    trailingText: String?,
    onClick: () -> Unit
) {
    val isDark = isNexoDarkSurface()
    val effectiveTint = if (isDark) iconTint.copy(alpha = 0.92f) else iconTint
    val iconBg = effectiveTint.copy(alpha = if (isDark) 0.16f else 0.12f)

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 10.dp)
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(iconBg),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = effectiveTint,
                modifier = Modifier.size(19.dp)
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.weight(1f)
        )
        if (!trailingText.isNullOrBlank()) {
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = trailingText,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.widthIn(max = 130.dp)
            )
        }
        Spacer(modifier = Modifier.width(4.dp))
        Icon(
            imageVector = Icons.Outlined.ChevronRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(18.dp)
        )
    }
}

@Composable
private fun SettingsSwitchRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 54.dp)
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = 16.dp, vertical = 6.dp)
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.weight(1f)
        )
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun SettingsDivider() {
    HorizontalDivider(
        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
        modifier = Modifier.padding(horizontal = 14.dp)
    )
}
