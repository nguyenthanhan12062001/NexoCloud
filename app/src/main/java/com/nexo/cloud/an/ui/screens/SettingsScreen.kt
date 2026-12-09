package com.nexo.cloud.an.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.nexo.cloud.an.BuildConfig
import com.nexo.cloud.an.R
import com.nexo.cloud.an.core.data.preferences.AppPreferences
import com.nexo.cloud.an.core.model.GridSizeSetting
import com.nexo.cloud.an.core.model.StoragePeer
import com.nexo.cloud.an.core.model.TelegramAuthState
import com.nexo.cloud.an.core.model.ThemeMode
import com.nexo.cloud.an.ui.components.AboutAppDialog
import com.nexo.cloud.an.ui.components.FeatureDiscoveryBanner
import com.nexo.cloud.an.ui.components.PeerPickerBottomSheet
import com.nexo.cloud.an.ui.components.TelegramAuthSheet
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
    onExportJson: (Uri) -> Unit,
    onImportJson: (Uri) -> Unit,
    onClearCache: () -> Unit,
    onThemeChange: (ThemeMode) -> Unit,
    onGridSizeChange: (GridSizeSetting) -> Unit,
    onLanguageChange: (String) -> Unit,
    onBackgroundTransferChange: (Boolean) -> Unit,
    onNotificationsChange: (Boolean) -> Unit,
    onAutoDownloadChange: (Boolean) -> Unit,
    onConfirmDeleteChange: (Boolean) -> Unit,
    onReplayTutorial: () -> Unit
) {
    var showAuthSheet by remember { mutableStateOf(false) }
    var showPeerSheet by remember { mutableStateOf(false) }
    var showThemeMenu by remember { mutableStateOf(false) }
    var showGridMenu by remember { mutableStateOf(false) }
    var showLanguageMenu by remember { mutableStateOf(false) }
    var showAboutDialog by remember { mutableStateOf(false) }

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri -> uri?.let(onExportJson) }

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri -> uri?.let(onImportJson) }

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

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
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

        // Telegram Account Card
        item {
            Surface(
                onClick = { showAuthSheet = true },
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("settings_telegram_account_card")
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(16.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(46.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.Send,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.telegram_account_title),
                            style = MaterialTheme.typography.titleMedium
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
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Icon(
                        imageVector = Icons.Outlined.ChevronRight,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // Storage Peer & Cloud Sync
        item {
            SettingsGroup(title = stringResource(R.string.storage_peer_label)) {
                SettingsRow(
                    icon = Icons.Outlined.BookmarkBorder,
                    iconBg = NexoColors.PastelPhoto,
                    iconTint = NexoColors.AccentBlue,
                    title = stringResource(R.string.storage_peer_label),
                    trailingText = preferences.activePeerTitle,
                    onClick = { showPeerSheet = true }
                )
                SettingsDivider()
                SettingsRow(
                    icon = Icons.Outlined.Sync,
                    iconBg = NexoColors.PastelAudio,
                    iconTint = NexoColors.SuccessGreen,
                    title = stringResource(R.string.sync_now),
                    trailingText = null,
                    onClick = onSyncNow
                )
            }
        }

        // Metadata Backup & Restore
        item {
            SettingsGroup(title = stringResource(R.string.backup_restore_section)) {
                SettingsRow(
                    icon = Icons.Outlined.CloudUpload,
                    iconBg = NexoColors.PastelPhoto,
                    iconTint = NexoColors.AccentBlue,
                    title = stringResource(R.string.backup_to_saved),
                    trailingText = null,
                    onClick = onBackupToSaved
                )
                SettingsDivider()
                SettingsRow(
                    icon = Icons.Outlined.Restore,
                    iconBg = NexoColors.PastelVideo,
                    iconTint = Color(0xFF7B5CE6),
                    title = stringResource(R.string.restore_from_saved),
                    trailingText = null,
                    onClick = onRestoreFromSaved
                )
                SettingsDivider()
                SettingsRow(
                    icon = Icons.Outlined.FileDownload,
                    iconBg = NexoColors.PastelDoc,
                    iconTint = Color(0xFFE68A2E),
                    title = stringResource(R.string.export_json),
                    trailingText = null,
                    onClick = { exportLauncher.launch("nexocloud_metadata_backup_v1.json") }
                )
                SettingsDivider()
                SettingsRow(
                    icon = Icons.Outlined.FileUpload,
                    iconBg = NexoColors.PastelArchive,
                    iconTint = Color(0xFF5D6B82),
                    title = stringResource(R.string.import_json),
                    trailingText = null,
                    onClick = { importLauncher.launch(arrayOf("application/json", "*/*")) }
                )
            }
        }

        // Storage & Cache
        item {
            SettingsGroup(title = stringResource(R.string.section_storage)) {
                SettingsRow(
                    icon = Icons.Outlined.CleaningServices,
                    iconBg = NexoColors.PastelDoc,
                    iconTint = Color(0xFFE68A2E),
                    title = stringResource(R.string.clear_cache),
                    trailingText = Formatters.formatBytes(cacheSizeBytes),
                    onClick = onClearCache
                )
                SettingsDivider()
                SettingsRow(
                    icon = Icons.Outlined.FolderOpen,
                    iconBg = NexoColors.PastelPhoto,
                    iconTint = NexoColors.AccentBlue,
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
                        iconBg = NexoColors.PastelDoc,
                        iconTint = Color(0xFFE68A2E),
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
                        iconBg = NexoColors.PastelVideo,
                        iconTint = Color(0xFF7B5CE6),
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
                        iconBg = NexoColors.PastelAudio,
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

        // Other preferences
        item {
            SettingsGroup(title = stringResource(R.string.section_other)) {
                SettingsSwitchRow(
                    title = stringResource(R.string.pref_background),
                    checked = preferences.backgroundTransferEnabled,
                    onCheckedChange = onBackgroundTransferChange
                )
                SettingsDivider()
                SettingsSwitchRow(
                    title = stringResource(R.string.pref_notifications),
                    checked = preferences.notificationsEnabled,
                    onCheckedChange = onNotificationsChange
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

        // About & Author
        item {
            SettingsGroup(title = stringResource(R.string.section_about)) {
                SettingsRow(
                    icon = Icons.Outlined.Verified,
                    iconBg = NexoColors.PastelPhoto,
                    iconTint = NexoColors.AccentBlue,
                    title = stringResource(R.string.about_version),
                    trailingText = "v${BuildConfig.VERSION_NAME} (${BuildConfig.RELEASE_CHANNEL})",
                    onClick = {}
                )
                SettingsDivider()
                SettingsRow(
                    icon = Icons.Outlined.PersonOutline,
                    iconBg = NexoColors.PastelAudio,
                    iconTint = NexoColors.SuccessGreen,
                    title = stringResource(R.string.about_author_label),
                    trailingText = stringResource(R.string.about_author_name),
                    onClick = { showAboutDialog = true }
                )
                SettingsDivider()
                SettingsRow(
                    icon = Icons.Outlined.Info,
                    iconBg = NexoColors.PastelArchive,
                    iconTint = Color(0xFF5D6B82),
                    title = stringResource(R.string.about_app_action),
                    trailingText = null,
                    onClick = { showAboutDialog = true }
                )
                SettingsDivider()
                SettingsRow(
                    icon = Icons.AutoMirrored.Outlined.HelpOutline,
                    iconBg = NexoColors.PastelVideo,
                    iconTint = Color(0xFF7B5CE6),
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
                    .padding(bottom = 16.dp)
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
            onSelectPeer = onSwitchPeer,
            onDismiss = { showPeerSheet = false }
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
            modifier = Modifier.padding(start = 4.dp, bottom = 8.dp)
        )
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surface,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(content = content)
        }
    }
}

@Composable
private fun SettingsRow(
    icon: ImageVector,
    iconBg: Color,
    iconTint: Color,
    title: String,
    trailingText: String?,
    onClick: () -> Unit
) {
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
                tint = iconTint,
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
                color = MaterialTheme.colorScheme.onSurfaceVariant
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
            modifier = Modifier.weight(1f)
        )
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun SettingsDivider() {
    HorizontalDivider(
        color = MaterialTheme.colorScheme.outlineVariant,
        modifier = Modifier.padding(horizontal = 16.dp)
    )
}
