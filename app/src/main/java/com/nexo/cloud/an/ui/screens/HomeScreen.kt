package com.nexo.cloud.an.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nexo.cloud.an.R
import com.nexo.cloud.an.core.data.local.ActivityEntity
import com.nexo.cloud.an.core.data.local.FileEntity
import com.nexo.cloud.an.core.data.preferences.AppPreferences
import com.nexo.cloud.an.core.model.AppUpdateInfo
import com.nexo.cloud.an.core.model.MediaCategory
import com.nexo.cloud.an.core.model.StoragePeer
import com.nexo.cloud.an.core.model.TelegramAuthState
import com.nexo.cloud.an.core.util.DeviceStorageStats
import com.nexo.cloud.an.ui.components.FeatureDiscoveryBanner
import com.nexo.cloud.an.ui.components.FileThumbnailBox
import com.nexo.cloud.an.ui.components.PeerPickerBottomSheet
import com.nexo.cloud.an.ui.components.PeerSwitcherPill
import com.nexo.cloud.an.ui.theme.NexoColors
import com.nexo.cloud.an.ui.util.Formatters
import kotlin.math.roundToInt

@Composable
fun HomeScreen(
    preferences: AppPreferences,
    authState: TelegramAuthState,
    availablePeers: List<StoragePeer>,
    totalBytes: Long,
    totalCount: Int,
    deviceStorage: DeviceStorageStats,
    availableUpdate: AppUpdateInfo?,
    recentFiles: List<FileEntity>,
    recentActivities: List<ActivityEntity>,
    showDiscoveryBanner: Boolean,
    onDismissDiscovery: () -> Unit,
    onSkipDiscovery: () -> Unit,
    onSwitchPeer: (StoragePeer) -> Unit,
    onOpenSearchInFiles: () -> Unit,
    onOpenCategoryInFiles: (MediaCategory?) -> Unit,
    onOpenFilePreview: (String) -> Unit,
    onOpenSettings: () -> Unit,
    onOpenUpdateDialog: () -> Unit,
    onDismissUpdateBanner: () -> Unit,
    onEnsureThumbnail: (FileEntity) -> Unit = {},
    isRefreshingPeers: Boolean = false,
    isCreatingChannel: Boolean = false,
    onRefreshPeers: () -> Unit = {},
    onCreatePrivateChannel: (String) -> Unit = {}
) {
    var showPeerSheet by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(22.dp)
    ) {
        item {
            Column {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Cloud,
                            contentDescription = stringResource(R.string.app_name),
                            tint = Color.White,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.home_greeting),
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            text = stringResource(R.string.home_subtitle),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(
                        onClick = onOpenSearchInFiles,
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.surface)
                            .testTag("home_search_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Search,
                            contentDescription = stringResource(R.string.search_library_hint),
                            tint = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primaryContainer)
                            .clickable(onClick = onOpenSettings)
                            .testTag("home_avatar_button"),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Person,
                            contentDescription = stringResource(R.string.nav_settings),
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
                PeerSwitcherPill(
                    peerTitle = preferences.activePeerTitle,
                    peerType = preferences.activePeerType,
                    onClick = { showPeerSheet = true }
                )
            }
        }

        if (showDiscoveryBanner) {
            item {
                FeatureDiscoveryBanner(
                    message = stringResource(R.string.discovery_step_home),
                    onGotIt = onDismissDiscovery,
                    onDismissAll = onSkipDiscovery
                )
            }
        }

        if (authState !is TelegramAuthState.Connected) {
            item {
                Surface(
                    onClick = onOpenSettings,
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 1.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("home_connect_telegram_card")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(16.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(MaterialTheme.colorScheme.primaryContainer),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Outlined.Send,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.connect_telegram_banner_title),
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text(
                                text = stringResource(R.string.connect_telegram_banner_desc),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.ArrowForward,
                            contentDescription = stringResource(R.string.open_settings),
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        }

        if (availableUpdate != null && (availableUpdate.isUpdateAvailable || availableUpdate.isBelowMinimumSupported)) {
            item {
                Surface(
                    onClick = onOpenUpdateDialog,
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("home_update_banner")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(MaterialTheme.colorScheme.primary),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.SystemUpdate,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.update_available_title, availableUpdate.latestVersionName),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            Text(
                                text = "${availableUpdate.channel.uppercase()} • ${stringResource(R.string.update_tap_to_view)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                            )
                        }
                        IconButton(onClick = onDismissUpdateBanner) {
                            Icon(
                                imageVector = Icons.Outlined.Close,
                                contentDescription = stringResource(R.string.cancel),
                                tint = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                    }
                }
            }
        }

        item {
            StorageSummaryCard(
                cloudUsedBytes = totalBytes,
                totalFiles = totalCount,
                maxUploadLimitBytes = preferences.maxUploadFileSizeBytes,
                deviceStorage = deviceStorage
            )
        }

        item {
            Column {
                SectionHeader(
                    title = stringResource(R.string.browse_by_type),
                    actionText = stringResource(R.string.see_all),
                    onAction = { onOpenCategoryInFiles(null) }
                )
                Spacer(modifier = Modifier.height(12.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    QuickCategoryTile(
                        label = stringResource(R.string.cat_photos),
                        icon = Icons.Outlined.Image,
                        bg = NexoColors.PastelPhoto,
                        tint = Color(0xFF2689D8),
                        onClick = { onOpenCategoryInFiles(MediaCategory.PHOTO) }
                    )
                    QuickCategoryTile(
                        label = stringResource(R.string.cat_videos),
                        icon = Icons.Outlined.PlayCircle,
                        bg = NexoColors.PastelVideo,
                        tint = Color(0xFF7B5CE6),
                        onClick = { onOpenCategoryInFiles(MediaCategory.VIDEO) }
                    )
                    QuickCategoryTile(
                        label = stringResource(R.string.cat_documents),
                        icon = Icons.Outlined.Description,
                        bg = NexoColors.PastelDoc,
                        tint = Color(0xFFE68A2E),
                        onClick = { onOpenCategoryInFiles(MediaCategory.DOCUMENT) }
                    )
                    QuickCategoryTile(
                        label = stringResource(R.string.cat_audio),
                        icon = Icons.Outlined.MusicNote,
                        bg = NexoColors.PastelAudio,
                        tint = Color(0xFF27AE60),
                        onClick = { onOpenCategoryInFiles(MediaCategory.AUDIO) }
                    )
                    QuickCategoryTile(
                        label = stringResource(R.string.cat_archives),
                        icon = Icons.Outlined.FolderZip,
                        bg = NexoColors.PastelArchive,
                        tint = Color(0xFF5D6B82),
                        onClick = { onOpenCategoryInFiles(MediaCategory.ARCHIVE) }
                    )
                }
            }
        }

        item {
            Column {
                SectionHeader(
                    title = stringResource(R.string.recent_files),
                    actionText = stringResource(R.string.see_all),
                    onAction = { onOpenCategoryInFiles(null) }
                )
                Spacer(modifier = Modifier.height(12.dp))
                if (recentFiles.isEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.padding(20.dp)
                        ) {
                            Image(
                                painter = painterResource(id = R.drawable.img_empty_library),
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(110.dp)
                                    .clip(RoundedCornerShape(16.dp))
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = stringResource(R.string.empty_library_title),
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text(
                                text = stringResource(R.string.empty_library_desc),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                } else {
                    val rows = recentFiles.take(6).chunked(3)
                    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        rows.forEach { rowItems ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                rowItems.forEach { file ->
                                    Column(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(RoundedCornerShape(14.dp))
                                            .clickable { onOpenFilePreview(file.clientFileId) }
                                    ) {
                                        FileThumbnailBox(
                                            file = file,
                                            onRequestThumbnail = onEnsureThumbnail,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .aspectRatio(1.1f)
                                        )
                                        Spacer(modifier = Modifier.height(6.dp))
                                        Text(
                                            text = file.fileName,
                                            style = MaterialTheme.typography.bodySmall,
                                            fontWeight = FontWeight.Medium,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = Formatters.formatRelativeTime(file.uploadedAt),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                repeat(3 - rowItems.size) {
                                    Spacer(modifier = Modifier.weight(1f))
                                }
                            }
                        }
                    }
                }
            }
        }

        if (recentActivities.isNotEmpty()) {
            item {
                Column {
                    Text(
                        text = stringResource(R.string.recent_activity),
                        style = MaterialTheme.typography.titleLarge
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    recentActivities.take(5).forEachIndexed { idx, act ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 10.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.primaryContainer),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = when (act.type) {
                                        "UPLOAD" -> Icons.Outlined.CloudUpload
                                        "DOWNLOAD" -> Icons.Outlined.CloudDownload
                                        "BACKUP" -> Icons.Outlined.Backup
                                        else -> Icons.Outlined.Sync
                                    },
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Text(
                                text = act.title,
                                style = MaterialTheme.typography.bodyMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = Formatters.formatRelativeTime(act.timestamp),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (idx < recentActivities.take(5).lastIndex) {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        }
                    }
                }
            }
        }

        item { Spacer(modifier = Modifier.height(12.dp)) }
    }

    if (showPeerSheet) {
        PeerPickerBottomSheet(
            peers = availablePeers,
            activePeerId = preferences.activePeerId,
            isConnected = authState is TelegramAuthState.Connected,
            isRefreshing = isRefreshingPeers,
            isCreatingChannel = isCreatingChannel,
            onRefreshPeers = onRefreshPeers,
            onCreatePrivateChannel = onCreatePrivateChannel,
            onSelectPeer = onSwitchPeer,
            onDismiss = { showPeerSheet = false }
        )
    }
}

@Composable
private fun StorageSummaryCard(
    cloudUsedBytes: Long,
    totalFiles: Int,
    maxUploadLimitBytes: Long,
    deviceStorage: DeviceStorageStats
) {
    val deviceRatio = deviceStorage.usageRatio
    val devicePercent = (deviceRatio * 100f).roundToInt()

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(
                Brush.linearGradient(
                    colors = listOf(
                        MaterialTheme.colorScheme.surface,
                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.85f)
                    )
                )
            )
    ) {
        Canvas(modifier = Modifier.matchParentSize()) {
            drawCircle(
                color = Color(0xFF2689D8).copy(alpha = 0.08f),
                radius = size.height * 0.52f,
                center = Offset(size.width * 0.86f, size.height * 0.42f)
            )
            drawCircle(
                color = Color(0xFF2689D8).copy(alpha = 0.06f),
                radius = size.height * 0.36f,
                center = Offset(size.width * 0.72f, size.height * 0.56f)
            )
        }
        Column(modifier = Modifier.padding(18.dp)) {
            // 1. Cloud Storage Used (Unlimited Telegram Cloud)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = stringResource(R.string.storage_cloud_used_label),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f)
                )
                Surface(
                    shape = RoundedCornerShape(50),
                    color = MaterialTheme.colorScheme.primary
                ) {
                    Text(
                        text = stringResource(R.string.storage_cloud_unlimited),
                        color = Color.White,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = Formatters.formatBytes(cloudUsedBytes),
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(4.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Outlined.CloudDone,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "${stringResource(R.string.storage_total_files, totalFiles)} • ${
                        stringResource(
                            R.string.storage_per_file_cap,
                            Formatters.formatBytes(maxUploadLimitBytes)
                        )
                    }",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(modifier = Modifier.height(14.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f))
            Spacer(modifier = Modifier.height(14.dp))

            // 2. Device Storage (Used / Total)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(
                    imageVector = Icons.Outlined.PhoneAndroid,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = stringResource(R.string.storage_device_label),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = "$devicePercent%",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            Spacer(modifier = Modifier.height(4.dp))
            Row(
                verticalAlignment = Alignment.Bottom,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = Formatters.formatBytes(deviceStorage.usedBytes),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "/ ${Formatters.formatBytes(deviceStorage.totalBytes)}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            LinearProgressIndicator(
                progress = { deviceRatio.coerceAtLeast(0.02f) },
                color = MaterialTheme.colorScheme.primary,
                trackColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(CircleShape)
            )
        }
    }
}

@Composable
private fun SectionHeader(
    title: String,
    actionText: String,
    onAction: () -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.weight(1f)
        )
        TextButton(onClick = onAction) {
            Text(actionText, fontSize = 13.sp)
            Spacer(modifier = Modifier.width(2.dp))
            Icon(
                imageVector = Icons.AutoMirrored.Outlined.ArrowForward,
                contentDescription = null,
                modifier = Modifier.size(15.dp)
            )
        }
    }
}

@Composable
private fun QuickCategoryTile(
    label: String,
    icon: ImageVector,
    bg: Color,
    tint: Color,
    onClick: () -> Unit
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .width(68.dp)
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 4.dp)
    ) {
        Box(
            modifier = Modifier
                .size(56.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(bg),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = tint,
                modifier = Modifier.size(26.dp)
            )
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
