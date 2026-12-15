package com.nexo.cloud.an.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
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
import androidx.compose.ui.platform.testTag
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
import com.nexo.cloud.an.core.model.PeerType
import com.nexo.cloud.an.core.model.StoragePeer
import com.nexo.cloud.an.core.model.TelegramAuthState
import com.nexo.cloud.an.core.util.DeviceStorageStats
import com.nexo.cloud.an.ui.components.FeatureDiscoveryBanner
import com.nexo.cloud.an.ui.components.FileThumbnailBox
import com.nexo.cloud.an.ui.components.NexoBentoCard
import com.nexo.cloud.an.ui.components.PeerPickerBottomSheet
import com.nexo.cloud.an.ui.components.PeerSwitcherPill
import com.nexo.cloud.an.ui.components.categoryAccentColor
import com.nexo.cloud.an.ui.components.categoryContainerColor
import com.nexo.cloud.an.ui.theme.MonoFontFamily
import com.nexo.cloud.an.ui.theme.NexoColors
import com.nexo.cloud.an.ui.util.Formatters
import kotlin.math.roundToInt

@Composable
fun HomeScreen(
    preferences: AppPreferences,
    authState: TelegramAuthState,
    availablePeers: List<StoragePeer>,
    allFiles: List<FileEntity> = emptyList(),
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
    onCreatePrivateChannel: (String) -> Unit = {},
    onCreateSharedCloud: (String) -> Unit = {},
    onJoinSharedCloud: (String) -> Unit = {},
    onRequestInviteLink: (StoragePeer) -> Unit = {},
    onInviteActiveSharedPeer: () -> Unit = {},
    onQuickUploadClick: () -> Unit = {}
) {
    var showPeerSheet by remember { mutableStateOf(false) }
    val isConnected = authState is TelegramAuthState.Connected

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
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        // Editorial Bento Header
        item {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.home_greeting),
                        style = MaterialTheme.typography.headlineLarge,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        PeerSwitcherPill(
                            peerTitle = preferences.activePeerTitle,
                            peerType = preferences.activePeerType,
                            onClick = { showPeerSheet = true }
                        )
                        if (preferences.activePeerType == PeerType.SHARED_GROUP && isConnected) {
                            Surface(
                                onClick = onInviteActiveSharedPeer,
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.secondaryContainer,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
                                modifier = Modifier.testTag("home_shared_invite_pill")
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.PersonAdd,
                                        contentDescription = stringResource(R.string.shared_invite_action),
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.width(10.dp))
                Surface(
                    onClick = onOpenSearchInFiles,
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("home_search_button")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Outlined.Search,
                            contentDescription = stringResource(R.string.search_library_hint),
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.width(10.dp))
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primaryContainer)
                        .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f), CircleShape)
                        .clickable(onClick = onOpenSettings)
                        .testTag("home_avatar_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Person,
                        contentDescription = stringResource(R.string.nav_settings),
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(22.dp)
                    )
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(2.dp)
                            .size(11.dp)
                            .clip(CircleShape)
                            .background(if (isConnected) NexoColors.SuccessGreen else NexoColors.WarningAmber)
                            .border(2.dp, MaterialTheme.colorScheme.background, CircleShape)
                    )
                }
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

        if (!isConnected) {
            item {
                NexoBentoCard(
                    onClick = onOpenSettings,
                    borderColor = NexoColors.WarningAmber.copy(alpha = 0.35f),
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
                                .clip(RoundedCornerShape(14.dp))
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
                                style = MaterialTheme.typography.titleSmall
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
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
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
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("home_update_banner")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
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
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }

        // Hero Bento Storage Card
        item {
            HeroStorageBentoCard(
                cloudUsedBytes = totalBytes,
                totalFiles = totalCount,
                maxUploadLimitBytes = preferences.maxUploadFileSizeBytes,
                deviceStorage = deviceStorage
            )
        }

        // Bento Quick Actions Row
        item {
            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                NexoBentoCard(
                    onClick = onQuickUploadClick,
                    containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
                    borderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.25f),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("home_quick_upload_card")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(14.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(MaterialTheme.colorScheme.primary),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.CloudUpload,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = stringResource(R.string.home_quick_upload),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                NexoBentoCard(
                    onClick = { onOpenCategoryInFiles(null) },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("home_browse_library_card")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(14.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.FolderOpen,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.nav_files),
                                style = MaterialTheme.typography.labelLarge,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = stringResource(R.string.folder_item_count, totalCount),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }

        // Quick Access Categories Carousel
        item {
            Column {
                SectionHeader(
                    title = stringResource(R.string.browse_by_type),
                    actionText = stringResource(R.string.see_all),
                    onAction = { onOpenCategoryInFiles(null) }
                )
                Spacer(modifier = Modifier.height(10.dp))
                val categories = remember {
                    listOf(
                        MediaCategory.PHOTO to R.string.cat_photos,
                        MediaCategory.VIDEO to R.string.cat_videos,
                        MediaCategory.DOCUMENT to R.string.cat_documents,
                        MediaCategory.AUDIO to R.string.cat_audio,
                        MediaCategory.ARCHIVE to R.string.cat_archives
                    )
                }
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    items(categories) { (category, titleRes) ->
                        val count = remember(allFiles, category) {
                            allFiles.count { it.category == category }
                        }
                        CategoryBentoTile(
                            label = stringResource(titleRes),
                            count = count,
                            icon = when (category) {
                                MediaCategory.PHOTO -> Icons.Outlined.Image
                                MediaCategory.VIDEO -> Icons.Outlined.PlayCircle
                                MediaCategory.DOCUMENT -> Icons.Outlined.Description
                                MediaCategory.AUDIO -> Icons.Outlined.MusicNote
                                else -> Icons.Outlined.FolderZip
                            },
                            bg = categoryContainerColor(category),
                            tint = categoryAccentColor(category),
                            onClick = { onOpenCategoryInFiles(category) }
                        )
                    }
                }
            }
        }

        // Recent Files Horizontal Carousel
        item {
            Column {
                SectionHeader(
                    title = stringResource(R.string.recent_files),
                    actionText = stringResource(R.string.see_all),
                    onAction = { onOpenCategoryInFiles(null) }
                )
                Spacer(modifier = Modifier.height(10.dp))
                if (recentFiles.isEmpty()) {
                    NexoBentoCard(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(24.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(72.dp)
                                    .clip(RoundedCornerShape(22.dp))
                                    .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.CloudQueue,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(36.dp)
                                )
                            }
                            Spacer(modifier = Modifier.height(12.dp))
                            Text(
                                text = stringResource(R.string.empty_library_title),
                                style = MaterialTheme.typography.titleMedium
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = stringResource(R.string.empty_library_desc),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                } else {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        items(recentFiles.take(10), key = { it.clientFileId }) { file ->
                            NexoBentoCard(
                                onClick = { onOpenFilePreview(file.clientFileId) },
                                cornerRadius = 18.dp,
                                modifier = Modifier.width(136.dp)
                            ) {
                                Column(modifier = Modifier.padding(8.dp)) {
                                    FileThumbnailBox(
                                        file = file,
                                        cornerRadius = 14.dp,
                                        onRequestThumbnail = onEnsureThumbnail,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(112.dp)
                                    )
                                    Spacer(modifier = Modifier.height(8.dp))
                                    Text(
                                        text = file.fileName,
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.padding(horizontal = 2.dp)
                                    )
                                    Text(
                                        text = "${Formatters.formatBytes(file.fileSize)} • ${Formatters.formatRelativeTime(file.uploadedAt)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.padding(horizontal = 2.dp, vertical = 2.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Recent Activity Bento Card
        if (recentActivities.isNotEmpty()) {
            item {
                Column {
                    Text(
                        text = stringResource(R.string.recent_activity),
                        style = MaterialTheme.typography.titleLarge
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    NexoBentoCard(modifier = Modifier.fillMaxWidth()) {
                        val list = recentActivities.take(4)
                        list.forEachIndexed { idx, act ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 12.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clip(RoundedCornerShape(10.dp))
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
                            if (idx < list.lastIndex) {
                                HorizontalDivider(
                                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
                                    modifier = Modifier.padding(horizontal = 14.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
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
}

@Composable
private fun HeroStorageBentoCard(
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
            .clip(RoundedCornerShape(24.dp))
            .background(
                Brush.linearGradient(
                    colors = listOf(
                        Color(0xFF1A6DFF),
                        Color(0xFF1447B8),
                        Color(0xFF0E348C)
                    )
                )
            )
    ) {
        Canvas(modifier = Modifier.matchParentSize()) {
            drawCircle(
                color = Color.White.copy(alpha = 0.08f),
                radius = size.height * 0.6f,
                center = Offset(size.width * 0.92f, size.height * 0.15f)
            )
            drawCircle(
                color = Color(0xFF38BDF8).copy(alpha = 0.15f),
                radius = size.height * 0.42f,
                center = Offset(size.width * 0.78f, size.height * 0.48f)
            )
        }
        Column(modifier = Modifier.padding(18.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(
                    imageVector = Icons.Outlined.CloudDone,
                    contentDescription = null,
                    tint = Color.White.copy(alpha = 0.9f),
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = stringResource(R.string.storage_cloud_used_label),
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White.copy(alpha = 0.85f),
                    modifier = Modifier.weight(1f)
                )
                Surface(
                    shape = RoundedCornerShape(50),
                    color = Color.White.copy(alpha = 0.18f),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.28f))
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

            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = Formatters.formatBytes(cloudUsedBytes),
                style = MaterialTheme.typography.headlineLarge,
                color = Color.White
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "${stringResource(R.string.storage_total_files, totalFiles)} • ${
                    stringResource(
                        R.string.storage_per_file_cap,
                        Formatters.formatBytes(maxUploadLimitBytes)
                    )
                }",
                fontFamily = MonoFontFamily,
                fontSize = 11.sp,
                color = Color.White.copy(alpha = 0.8f)
            )

            Spacer(modifier = Modifier.height(14.dp))

            // Frosted Inner Bento Strip for Device Storage
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = Color.White.copy(alpha = 0.13f),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.16f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.PhoneAndroid,
                            contentDescription = null,
                            tint = Color.White.copy(alpha = 0.85f),
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.storage_device_label),
                            style = MaterialTheme.typography.labelMedium,
                            color = Color.White.copy(alpha = 0.85f),
                            modifier = Modifier.weight(1f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "$devicePercent%",
                            fontFamily = MonoFontFamily,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "${Formatters.formatBytes(deviceStorage.usedBytes)} / ${Formatters.formatBytes(deviceStorage.totalBytes)}",
                            fontFamily = MonoFontFamily,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            color = Color.White,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    LinearProgressIndicator(
                        progress = { deviceRatio.coerceAtLeast(0.02f) },
                        color = Color.White,
                        trackColor = Color.White.copy(alpha = 0.24f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(CircleShape)
                    )
                }
            }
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
        TextButton(
            onClick = onAction,
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
        ) {
            Text(actionText, style = MaterialTheme.typography.labelMedium)
            Spacer(modifier = Modifier.width(3.dp))
            Icon(
                imageVector = Icons.AutoMirrored.Outlined.ArrowForward,
                contentDescription = null,
                modifier = Modifier.size(15.dp)
            )
        }
    }
}

@Composable
private fun CategoryBentoTile(
    label: String,
    count: Int,
    icon: ImageVector,
    bg: Color,
    tint: Color,
    onClick: () -> Unit
) {
    NexoBentoCard(
        onClick = onClick,
        cornerRadius = 18.dp,
        modifier = Modifier.width(96.dp)
    ) {
        Column(
            modifier = Modifier.padding(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(bg),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = tint,
                    modifier = Modifier.size(20.dp)
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = count.toString(),
                fontFamily = MonoFontFamily,
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
