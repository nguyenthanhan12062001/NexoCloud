package com.nexo.cloud.an.ui.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.InsertDriveFile
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.nexo.cloud.an.BuildConfig
import com.nexo.cloud.an.R
import com.nexo.cloud.an.core.data.local.FileEntity
import com.nexo.cloud.an.core.data.local.FolderEntity
import com.nexo.cloud.an.core.model.*
import com.nexo.cloud.an.core.transfer.TransferManager
import com.nexo.cloud.an.ui.theme.MonoFontFamily
import com.nexo.cloud.an.ui.theme.NexoColors
import com.nexo.cloud.an.ui.util.Formatters
import com.nexo.cloud.an.ui.viewmodel.PendingUploadItem
import java.io.File

@Composable
fun isNexoDarkSurface(): Boolean = MaterialTheme.colorScheme.background.luminance() < 0.5f

@Composable
fun NexoBentoCard(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 20.dp,
    containerColor: Color = MaterialTheme.colorScheme.surface,
    borderColor: Color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f),
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val shape = RoundedCornerShape(cornerRadius)
    val border = BorderStroke(1.dp, borderColor)
    if (onClick != null) {
        Surface(
            onClick = onClick,
            shape = shape,
            color = containerColor,
            border = border,
            modifier = modifier
        ) {
            Column(content = content)
        }
    } else {
        Surface(
            shape = shape,
            color = containerColor,
            border = border,
            modifier = modifier
        ) {
            Column(content = content)
        }
    }
}

@Composable
fun FileThumbnailBox(
    file: FileEntity,
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 16.dp,
    isSelectionMode: Boolean = false,
    isSelected: Boolean = false,
    onRequestThumbnail: ((FileEntity) -> Unit)? = null
) {
    val thumbPath = file.thumbnailCachePath?.takeIf { File(it).exists() }
        ?: file.localFilePath?.takeIf {
            file.category == MediaCategory.PHOTO && File(it).exists()
        }
    LaunchedEffect(file.clientFileId, thumbPath, file.linkStatus) {
        if (thumbPath == null && file.linkStatus == LinkStatus.LINKED) {
            onRequestThumbnail?.invoke(file)
        }
    }
    val isMissing = file.linkStatus == LinkStatus.MISSING_ON_CLOUD
    val isPdf = file.fileName.endsWith(".pdf", ignoreCase = true) || file.mimeType?.contains("pdf") == true
    val selectionScale by animateFloatAsState(
        targetValue = if (isSelected) 0.93f else 1f,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "thumb_scale"
    )
    val shape = RoundedCornerShape(cornerRadius)
    val containerBg = categoryContainerColor(file.category)
    val tintColor = categoryAccentColor(file.category)

    Box(
        modifier = modifier
            .scale(selectionScale)
            .clip(shape)
            .background(containerBg)
            .border(
                width = if (isSelected) 2.dp else 1.dp,
                color = if (isSelected) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
                },
                shape = shape
            )
            .alpha(if (isMissing) 0.55f else 1f),
        contentAlignment = Alignment.Center
    ) {
        if (thumbPath != null) {
            AsyncImage(
                model = File(thumbPath),
                contentDescription = file.fileName,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(tintColor.copy(alpha = 0.12f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = categoryIcon(file.category),
                    contentDescription = file.fileName,
                    tint = tintColor,
                    modifier = Modifier.size(26.dp)
                )
            }
        }

        if (file.category == MediaCategory.VIDEO) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(Color(0xA60F172A))
                    .border(1.dp, Color.White.copy(alpha = 0.25f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Outlined.PlayArrow,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(20.dp)
                )
            }
            val dur = Formatters.formatDuration(file.durationSec)
            if (dur.isNotEmpty()) {
                Text(
                    text = dur,
                    color = Color.White,
                    fontFamily = MonoFontFamily,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(6.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color(0xB30F172A))
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                )
            }
        }

        if (isPdf) {
            Text(
                text = "PDF",
                color = Color.White,
                fontFamily = MonoFontFamily,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(6.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(NexoColors.ErrorRed)
                    .padding(horizontal = 6.dp, vertical = 2.dp)
            )
        }

        if (file.isUserDownloaded && !isSelectionMode) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(6.dp)
                    .size(20.dp)
                    .clip(CircleShape)
                    .background(NexoColors.SuccessGreen)
                    .border(1.5.dp, Color.White, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Outlined.Check,
                    contentDescription = stringResource(R.string.status_offline_ready),
                    tint = Color.White,
                    modifier = Modifier.size(12.dp)
                )
            }
        }

        if (isMissing) {
            Text(
                text = stringResource(R.string.status_missing_source),
                color = Color.White,
                fontSize = 10.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(6.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(NexoColors.ErrorRed)
                    .padding(horizontal = 6.dp, vertical = 2.dp)
            )
        }

        if (isSelectionMode) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(8.dp)
                    .size(24.dp)
                    .clip(CircleShape)
                    .background(
                        if (isSelected) MaterialTheme.colorScheme.primary
                        else Color(0xCCFFFFFF)
                    )
                    .border(
                        width = 1.5.dp,
                        color = if (isSelected) MaterialTheme.colorScheme.primary else Color(0xFF64748B),
                        shape = CircleShape
                    ),
                contentAlignment = Alignment.Center
            ) {
                if (isSelected) {
                    Icon(
                        imageVector = Icons.Outlined.Check,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(14.dp)
                    )
                }
            }
        }
    }
}

@Composable
fun categoryContainerColor(category: MediaCategory): Color {
    val isDark = isNexoDarkSurface()
    return if (isDark) {
        categoryAccentColor(category).copy(alpha = 0.16f)
    } else {
        categoryPastelColor(category)
    }
}

@Composable
fun categoryAccentColor(category: MediaCategory): Color {
    val isDark = isNexoDarkSurface()
    return when (category) {
        MediaCategory.PHOTO -> if (isDark) Color(0xFF60A5FA) else NexoColors.TintPhoto
        MediaCategory.VIDEO -> if (isDark) Color(0xFFA78BFA) else NexoColors.TintVideo
        MediaCategory.DOCUMENT -> if (isDark) Color(0xFFFBBF24) else NexoColors.TintDoc
        MediaCategory.AUDIO -> if (isDark) Color(0xFF4ADE80) else NexoColors.TintAudio
        MediaCategory.ARCHIVE, MediaCategory.OTHER -> if (isDark) Color(0xFF94A3B8) else NexoColors.TintArchive
    }
}

fun categoryPastelColor(category: MediaCategory): Color = when (category) {
    MediaCategory.PHOTO -> NexoColors.PastelPhoto
    MediaCategory.VIDEO -> NexoColors.PastelVideo
    MediaCategory.DOCUMENT -> NexoColors.PastelDoc
    MediaCategory.AUDIO -> NexoColors.PastelAudio
    MediaCategory.ARCHIVE -> NexoColors.PastelArchive
    MediaCategory.OTHER -> NexoColors.PastelArchive
}

fun categoryTintColor(category: MediaCategory): Color = when (category) {
    MediaCategory.PHOTO -> NexoColors.TintPhoto
    MediaCategory.VIDEO -> NexoColors.TintVideo
    MediaCategory.DOCUMENT -> NexoColors.TintDoc
    MediaCategory.AUDIO -> NexoColors.TintAudio
    MediaCategory.ARCHIVE -> NexoColors.TintArchive
    MediaCategory.OTHER -> NexoColors.TintArchive
}

fun categoryIcon(category: MediaCategory) = when (category) {
    MediaCategory.PHOTO -> Icons.Outlined.Image
    MediaCategory.VIDEO -> Icons.Outlined.PlayCircle
    MediaCategory.DOCUMENT -> Icons.Outlined.Description
    MediaCategory.AUDIO -> Icons.Outlined.MusicNote
    MediaCategory.ARCHIVE -> Icons.Outlined.FolderZip
    MediaCategory.OTHER -> Icons.AutoMirrored.Outlined.InsertDriveFile
}

@Composable
fun PeerSwitcherPill(
    peerTitle: String,
    peerType: PeerType,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(50),
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.85f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.22f)),
        modifier = modifier.testTag("peer_switcher_pill")
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
        ) {
            Icon(
                imageVector = when (peerType) {
                    PeerType.SAVED_MESSAGES -> Icons.Outlined.BookmarkBorder
                    PeerType.PRIVATE_CHANNEL -> Icons.Outlined.Lock
                    PeerType.SHARED_GROUP -> Icons.Outlined.Groups
                },
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(15.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = peerTitle,
                color = MaterialTheme.colorScheme.primary,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.width(4.dp))
            Icon(
                imageVector = Icons.Outlined.KeyboardArrowDown,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(16.dp)
            )
        }
    }
}

@Composable
fun FeatureDiscoveryBanner(
    message: String,
    onGotIt: () -> Unit,
    onDismissAll: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.primary,
        shadowElevation = 4.dp,
        modifier = modifier
            .fillMaxWidth()
            .testTag("feature_discovery_banner")
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.Top) {
                Icon(
                    imageVector = Icons.Outlined.AutoAwesome,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = message,
                    color = Color.White,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.weight(1f)
                )
            }
            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                TextButton(
                    onClick = onDismissAll,
                    colors = ButtonDefaults.textButtonColors(contentColor = Color.White.copy(alpha = 0.85f))
                ) {
                    Text(stringResource(R.string.onboarding_skip))
                }
                Spacer(modifier = Modifier.width(8.dp))
                Button(
                    onClick = onGotIt,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color.White,
                        contentColor = MaterialTheme.colorScheme.primary
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.testTag("discovery_got_it_button")
                ) {
                    Text(stringResource(R.string.discovery_got_it), fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PeerPickerBottomSheet(
    peers: List<StoragePeer>,
    activePeerId: Long,
    isConnected: Boolean = true,
    isRefreshing: Boolean = false,
    isCreatingChannel: Boolean = false,
    onRefreshPeers: () -> Unit = {},
    onCreatePrivateChannel: (String) -> Unit = {},
    onCreateSharedCloud: (String) -> Unit = {},
    onJoinSharedCloud: (String) -> Unit = {},
    onRequestInviteLink: (StoragePeer) -> Unit = {},
    onSelectPeer: (StoragePeer) -> Unit,
    onDismiss: () -> Unit
) {
    var showCreateChannelDialog by remember { mutableStateOf(false) }
    var showCreateSharedDialog by remember { mutableStateOf(false) }
    var showJoinSharedDialog by remember { mutableStateOf(false) }

    val personalPeers = remember(peers) { peers.filter { it.type != PeerType.SHARED_GROUP } }
    val sharedPeers = remember(peers) { peers.filter { it.type == PeerType.SHARED_GROUP } }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.storage_peer_label),
                        style = MaterialTheme.typography.titleLarge
                    )
                    Text(
                        text = stringResource(R.string.peer_picker_clean_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (isConnected) {
                    IconButton(
                        onClick = onRefreshPeers,
                        enabled = !isRefreshing && !isCreatingChannel,
                        modifier = Modifier.testTag("peer_refresh_button")
                    ) {
                        if (isRefreshing) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                strokeWidth = 2.dp
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Outlined.Refresh,
                                contentDescription = stringResource(R.string.peer_refresh_desc),
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(12.dp))
            if (peers.isEmpty()) {
                Text(
                    text = stringResource(R.string.connect_telegram_banner_desc),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 16.dp)
                )
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 340.dp)
                ) {
                    if (personalPeers.isNotEmpty()) {
                        item {
                            Text(
                                text = stringResource(R.string.peer_section_personal),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(vertical = 4.dp)
                            )
                        }
                        items(personalPeers, key = { it.peerId }) { peer ->
                            PeerListItemRow(
                                peer = peer,
                                selected = peer.peerId == activePeerId,
                                onSelect = {
                                    onSelectPeer(peer)
                                    onDismiss()
                                },
                                onInviteClick = null
                            )
                        }
                    }

                    item {
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = stringResource(R.string.peer_section_shared),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(vertical = 4.dp)
                        )
                    }
                    if (sharedPeers.isEmpty()) {
                        item {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp)
                            ) {
                                Text(
                                    text = stringResource(R.string.peer_shared_empty_hint),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(14.dp)
                                )
                            }
                        }
                    } else {
                        items(sharedPeers, key = { it.peerId }) { peer ->
                            PeerListItemRow(
                                peer = peer,
                                selected = peer.peerId == activePeerId,
                                onSelect = {
                                    onSelectPeer(peer)
                                    onDismiss()
                                },
                                onInviteClick = { onRequestInviteLink(peer) }
                            )
                        }
                    }
                }
            }
            if (isConnected) {
                Spacer(modifier = Modifier.height(12.dp))
                OutlinedButton(
                    onClick = { showCreateChannelDialog = true },
                    enabled = !isCreatingChannel,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("peer_create_channel_button")
                ) {
                    if (isCreatingChannel) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Outlined.Lock,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.peer_create_channel_action),
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Button(
                        onClick = { showCreateSharedDialog = true },
                        enabled = !isCreatingChannel,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("peer_create_shared_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.GroupAdd,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.peer_create_shared_action),
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    OutlinedButton(
                        onClick = { showJoinSharedDialog = true },
                        enabled = !isCreatingChannel,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("peer_join_shared_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Link,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.peer_join_shared_action),
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(20.dp))
        }
    }

    if (showCreateChannelDialog) {
        CreatePrivateChannelDialog(
            isCreating = isCreatingChannel,
            onConfirm = { channelName ->
                onCreatePrivateChannel(channelName)
                showCreateChannelDialog = false
                onDismiss()
            },
            onDismiss = { showCreateChannelDialog = false }
        )
    }

    if (showCreateSharedDialog) {
        CreateSharedCloudDialog(
            isCreating = isCreatingChannel,
            onConfirm = { groupName ->
                onCreateSharedCloud(groupName)
                showCreateSharedDialog = false
                onDismiss()
            },
            onDismiss = { showCreateSharedDialog = false }
        )
    }

    if (showJoinSharedDialog) {
        JoinSharedCloudDialog(
            isJoining = isCreatingChannel,
            onConfirm = { inviteLink ->
                onJoinSharedCloud(inviteLink)
                showJoinSharedDialog = false
                onDismiss()
            },
            onDismiss = { showJoinSharedDialog = false }
        )
    }
}

@Composable
private fun PeerListItemRow(
    peer: StoragePeer,
    selected: Boolean,
    onSelect: () -> Unit,
    onInviteClick: (() -> Unit)?
) {
    Surface(
        onClick = onSelect,
        shape = RoundedCornerShape(14.dp),
        color = if (selected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent,
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)
        ) {
            Icon(
                imageVector = when (peer.type) {
                    PeerType.SAVED_MESSAGES -> Icons.Outlined.BookmarkBorder
                    PeerType.PRIVATE_CHANNEL -> Icons.Outlined.Lock
                    PeerType.SHARED_GROUP -> Icons.Outlined.Groups
                },
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = peer.title,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = when (peer.type) {
                        PeerType.SAVED_MESSAGES -> stringResource(R.string.peer_saved_messages)
                        PeerType.PRIVATE_CHANNEL -> stringResource(R.string.peer_private_channel_owned)
                        PeerType.SHARED_GROUP -> stringResource(R.string.peer_shared_group_subtitle)
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (onInviteClick != null) {
                IconButton(
                    onClick = onInviteClick,
                    modifier = Modifier.testTag("peer_invite_button_${peer.peerId}")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Share,
                        contentDescription = stringResource(R.string.shared_invite_action),
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
            if (selected) {
                Icon(
                    imageVector = Icons.Outlined.CheckCircle,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}

@Composable
fun CreatePrivateChannelDialog(
    isCreating: Boolean,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var title by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = { if (!isCreating) onDismiss() },
        title = { Text(stringResource(R.string.peer_create_channel_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = stringResource(R.string.peer_create_channel_desc),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    placeholder = { Text(stringResource(R.string.peer_create_channel_hint)) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("peer_create_channel_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { if (title.isNotBlank()) onConfirm(title) },
                enabled = title.isNotBlank() && !isCreating,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.testTag("peer_create_channel_confirm")
            ) {
                Text(stringResource(R.string.create))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !isCreating) {
                Text(stringResource(R.string.cancel))
            }
        }
    )
}

@Composable
fun CreateSharedCloudDialog(
    isCreating: Boolean,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var title by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = { if (!isCreating) onDismiss() },
        title = { Text(stringResource(R.string.peer_create_shared_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = stringResource(R.string.peer_create_shared_desc),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    placeholder = { Text(stringResource(R.string.peer_create_shared_hint)) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("peer_create_shared_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { if (title.isNotBlank()) onConfirm(title) },
                enabled = title.isNotBlank() && !isCreating,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.testTag("peer_create_shared_confirm")
            ) {
                Text(stringResource(R.string.create))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !isCreating) {
                Text(stringResource(R.string.cancel))
            }
        }
    )
}

@Composable
fun JoinSharedCloudDialog(
    isJoining: Boolean,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var link by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = { if (!isJoining) onDismiss() },
        title = { Text(stringResource(R.string.peer_join_shared_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = stringResource(R.string.peer_join_shared_desc),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = link,
                    onValueChange = { link = it },
                    placeholder = { Text(stringResource(R.string.peer_join_shared_hint)) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("peer_join_shared_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { if (link.isNotBlank()) onConfirm(link) },
                enabled = link.isNotBlank() && !isJoining,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.testTag("peer_join_shared_confirm")
            ) {
                Text(stringResource(R.string.peer_join_button))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !isJoining) {
                Text(stringResource(R.string.cancel))
            }
        }
    )
}

@Composable
fun SharedInviteLinkDialog(
    peerTitle: String,
    inviteLink: String,
    onCopy: () -> Unit,
    onShare: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.shared_invite_dialog_title, peerTitle)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = stringResource(R.string.shared_invite_dialog_desc),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = inviteLink,
                        fontFamily = MonoFontFamily,
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onShare,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.testTag("shared_invite_share_button")
            ) {
                Icon(Icons.Outlined.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(stringResource(R.string.shared_invite_share))
            }
        },
        dismissButton = {
            Row {
                OutlinedButton(
                    onClick = onCopy,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.testTag("shared_invite_copy_button")
                ) {
                    Text(stringResource(R.string.shared_invite_copy))
                }
                Spacer(modifier = Modifier.width(6.dp))
                TextButton(onClick = onDismiss) {
                    Text(stringResource(R.string.cancel))
                }
            }
        }
    )
}

@Composable
fun DeleteChoiceDialog(
    targetName: String,
    isInsideTrash: Boolean = false,
    onChoice: (DeleteChoice) -> Unit
) {
    var softTrashInsteadOfPermanent by remember { mutableStateOf(!isInsideTrash) }

    AlertDialog(
        onDismissRequest = { onChoice(DeleteChoice.CANCEL) },
        title = { Text(stringResource(R.string.delete_dialog_title, targetName)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = if (isInsideTrash) {
                        stringResource(R.string.trash_permanent_warning)
                    } else {
                        stringResource(R.string.delete_dialog_desc)
                    }
                )
                if (!isInsideTrash) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f))
                            .clickable { softTrashInsteadOfPermanent = !softTrashInsteadOfPermanent }
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Checkbox(
                            checked = softTrashInsteadOfPermanent,
                            onCheckedChange = { softTrashInsteadOfPermanent = it }
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.delete_soft_trash_toggle),
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            }
        },
        confirmButton = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (!isInsideTrash) {
                    Button(
                        onClick = { onChoice(DeleteChoice.DEVICE_ONLY) },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = MaterialTheme.colorScheme.primary
                        ),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("delete_device_button")
                    ) {
                        Text(stringResource(R.string.delete_on_device))
                    }
                }
                Button(
                    onClick = {
                        val cloudAction = if (!isInsideTrash && softTrashInsteadOfPermanent) {
                            DeleteChoice.MOVE_TO_TRASH
                        } else {
                            DeleteChoice.CLOUD_AND_DEVICE
                        }
                        onChoice(cloudAction)
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = NexoColors.ErrorRed,
                        contentColor = Color.White
                    ),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("delete_cloud_button")
                ) {
                    Text(
                        text = if (isInsideTrash) {
                            stringResource(R.string.trash_delete_permanently)
                        } else {
                            stringResource(R.string.delete_on_cloud)
                        }
                    )
                }
                TextButton(
                    onClick = { onChoice(DeleteChoice.CANCEL) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("delete_cancel_button")
                ) {
                    Text(stringResource(R.string.cancel))
                }
            }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UploadConfirmationSheet(
    items: List<PendingUploadItem>,
    folders: List<FolderEntity>,
    initialFolderId: String?,
    maxUploadFileSizeBytes: Long,
    onStartUpload: (targetFolderId: String?, deleteOriginalAfterUpload: Boolean, skipDuplicates: Boolean) -> Unit,
    onRepickViaSystemFiles: (() -> Unit)? = null,
    onDismiss: () -> Unit
) {
    var selectedFolderId by remember { mutableStateOf(initialFolderId) }
    var deleteOriginal by remember { mutableStateOf(false) }
    val duplicateCount = items.count { it.isDuplicate }
    val oversizedCount = items.count { it.exceedsSizeLimit }
    val hasReadOnlyPhotoPickerItems = remember(items) {
        items.any { TransferManager.isReadOnlyPhotoPickerUri(it.uri) }
    }
    val validCount = items.size - oversizedCount
    var skipDuplicates by remember(duplicateCount) { mutableStateOf(duplicateCount > 0) }
    val totalSize = items.filter { !it.exceedsSizeLimit }.sumOf { it.sizeBytes }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)) {
            Text(stringResource(R.string.upload_sheet_title), style = MaterialTheme.typography.titleLarge)
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = stringResource(R.string.upload_selected_summary, validCount, Formatters.formatBytes(totalSize)),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (oversizedCount > 0) {
                Spacer(modifier = Modifier.height(10.dp))
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = NexoColors.ErrorRed.copy(alpha = 0.12f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = stringResource(
                            R.string.upload_oversized_warning,
                            oversizedCount,
                            Formatters.formatBytes(maxUploadFileSizeBytes)
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Medium,
                        color = NexoColors.ErrorRed,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }

            if (duplicateCount > 0) {
                Spacer(modifier = Modifier.height(10.dp))
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = NexoColors.PastelDoc,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .clickable { skipDuplicates = !skipDuplicates }
                            .padding(horizontal = 12.dp, vertical = 8.dp)
                            .testTag("upload_skip_duplicates_toggle")
                    ) {
                        Checkbox(checked = skipDuplicates, onCheckedChange = { skipDuplicates = it })
                        Spacer(modifier = Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.duplicate_found_banner, duplicateCount),
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = Color(0xFFB54708)
                            )
                            Text(
                                text = stringResource(R.string.duplicate_skip_toggle),
                                style = MaterialTheme.typography.bodySmall,
                                color = Color(0xFF7A2E0E)
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = stringResource(R.string.upload_target_folder),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(8.dp))
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 160.dp)
            ) {
                item {
                    FolderPickRow(
                        label = stringResource(R.string.upload_root_folder),
                        selected = selectedFolderId == null,
                        onClick = { selectedFolderId = null }
                    )
                }
                items(folders) { folder ->
                    FolderPickRow(
                        label = folder.folderName,
                        selected = selectedFolderId == folder.folderId,
                        onClick = { selectedFolderId = folder.folderId }
                    )
                }
            }
            Spacer(modifier = Modifier.height(12.dp))
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(bottom = if (deleteOriginal && hasReadOnlyPhotoPickerItems) 10.dp else 0.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .clickable { deleteOriginal = !deleteOriginal }
                            .padding(horizontal = 12.dp, vertical = 10.dp)
                            .testTag("upload_delete_original_toggle")
                    ) {
                        Checkbox(checked = deleteOriginal, onCheckedChange = { deleteOriginal = it })
                        Spacer(modifier = Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.upload_delete_original),
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                text = stringResource(R.string.upload_delete_original_note),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    if (deleteOriginal && hasReadOnlyPhotoPickerItems) {
                        Column(modifier = Modifier.padding(horizontal = 14.dp)) {
                            Text(
                                text = stringResource(R.string.upload_photopicker_delete_hint),
                                style = MaterialTheme.typography.bodySmall,
                                color = Color(0xFFB54708)
                            )
                            if (onRepickViaSystemFiles != null) {
                                Spacer(modifier = Modifier.height(6.dp))
                                OutlinedButton(
                                    onClick = onRepickViaSystemFiles,
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(stringResource(R.string.upload_repick_system_files))
                                }
                            }
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(16.dp))
            Button(
                onClick = { onStartUpload(selectedFolderId, deleteOriginal, skipDuplicates) },
                enabled = validCount > 0,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("start_upload_button")
            ) {
                Text(stringResource(R.string.start_upload), fontWeight = FontWeight.SemiBold)
            }
            Spacer(modifier = Modifier.height(20.dp))
        }
    }
}

@Composable
private fun FolderPickRow(label: String, selected: Boolean, onClick: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(if (selected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp)
    ) {
        Icon(
            imageVector = Icons.Outlined.Folder,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(18.dp)
        )
        Spacer(modifier = Modifier.width(10.dp))
        Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        if (selected) {
            Icon(
                imageVector = Icons.Outlined.Check,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@Composable
fun RenameDialog(
    initialName: String,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var text by remember { mutableStateOf(initialName) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.rename)) },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = {
            Button(onClick = { onConfirm(text) }, shape = RoundedCornerShape(12.dp)) {
                Text(stringResource(R.string.save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
        }
    )
}

@Composable
fun EditTagsDialog(
    initialTagsCsv: String,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var text by remember { mutableStateOf(initialTagsCsv) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.edit_tags_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    placeholder = { Text(stringResource(R.string.edit_tags_hint)) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                Text(
                    text = stringResource(R.string.edit_tags_helper),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            Button(onClick = { onConfirm(text) }, shape = RoundedCornerShape(12.dp)) {
                Text(stringResource(R.string.save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
        }
    )
}

@Composable
fun CreateFolderDialog(
    onConfirm: (String, String, Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    var name by remember { mutableStateOf("") }
    val colorKeys = listOf("blue", "amber", "mint", "lavender", "rose", "sky")
    var selectedColor by remember { mutableStateOf("blue") }
    var isVault by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.new_folder)) },
        text = {
            Column {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    placeholder = { Text(stringResource(R.string.folder_name_hint)) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    colorKeys.forEach { key ->
                        val color = folderColorForKey(key)
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(CircleShape)
                                .background(color)
                                .border(
                                    width = if (selectedColor == key) 2.5.dp else 0.dp,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    shape = CircleShape
                                )
                                .clickable { selectedColor = key }
                        )
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
                        .clickable { isVault = !isVault }
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    Checkbox(checked = isVault, onCheckedChange = { isVault = it })
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.vault_folder_toggle),
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { if (name.isNotBlank()) onConfirm(name, selectedColor, isVault) },
                shape = RoundedCornerShape(12.dp)
            ) { Text(stringResource(R.string.create)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
        }
    )
}

@Composable
fun MoveFolderDialog(
    folders: List<FolderEntity>,
    onConfirm: (String?) -> Unit,
    onDismiss: () -> Unit
) {
    var selectedFolderId by remember { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.move)) },
        text = {
            LazyColumn(modifier = Modifier.heightIn(max = 260.dp)) {
                item {
                    FolderPickRow(
                        label = stringResource(R.string.upload_root_folder),
                        selected = selectedFolderId == null,
                        onClick = { selectedFolderId = null }
                    )
                }
                items(folders) { folder ->
                    FolderPickRow(
                        label = folder.folderName,
                        selected = selectedFolderId == folder.folderId,
                        onClick = { selectedFolderId = folder.folderId }
                    )
                }
            }
        },
        confirmButton = {
            Button(onClick = { onConfirm(selectedFolderId) }, shape = RoundedCornerShape(12.dp)) {
                Text(stringResource(R.string.move))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TelegramAuthSheet(
    authState: TelegramAuthState,
    authError: String?,
    isLoading: Boolean,
    onSubmitPhone: (String) -> Unit,
    onSubmitCode: (String) -> Unit,
    onSubmitPassword: (String) -> Unit,
    onLogout: () -> Unit,
    onDismiss: () -> Unit
) {
    var phone by remember { mutableStateOf("") }
    var code by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp)) {
            Text(stringResource(R.string.auth_title), style = MaterialTheme.typography.titleLarge)
            Spacer(modifier = Modifier.height(10.dp))

            when (authState) {
                is TelegramAuthState.MissingCredentials -> {
                    Surface(
                        color = NexoColors.PastelDoc,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = stringResource(R.string.auth_credentials_warning),
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(14.dp)
                        )
                    }
                }
                is TelegramAuthState.Connected -> {
                    Text(
                        text = stringResource(
                            R.string.telegram_connected_status,
                            authState.username?.let { "@$it" } ?: authState.displayName
                        ),
                        style = MaterialTheme.typography.bodyLarge
                    )
                    Spacer(modifier = Modifier.height(14.dp))
                    Button(
                        onClick = {
                            onLogout()
                            onDismiss()
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = NexoColors.ErrorRed),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("telegram_logout_button")
                    ) {
                        Text(stringResource(R.string.auth_logout))
                    }
                }
                is TelegramAuthState.WaitCode -> {
                    OutlinedTextField(
                        value = code,
                        onValueChange = { code = it },
                        label = { Text(stringResource(R.string.auth_code_hint)) },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Button(
                        onClick = { onSubmitCode(code) },
                        enabled = !isLoading && code.isNotBlank(),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth().height(48.dp)
                    ) {
                        Text(stringResource(R.string.auth_verify))
                    }
                }
                is TelegramAuthState.WaitPassword -> {
                    OutlinedTextField(
                        value = password,
                        onValueChange = { password = it },
                        label = { Text(stringResource(R.string.auth_password_hint)) },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Button(
                        onClick = { onSubmitPassword(password) },
                        enabled = !isLoading && password.isNotBlank(),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth().height(48.dp)
                    ) {
                        Text(stringResource(R.string.auth_verify))
                    }
                }
                else -> {
                    OutlinedTextField(
                        value = phone,
                        onValueChange = { phone = it },
                        label = { Text(stringResource(R.string.auth_phone_hint)) },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth().testTag("telegram_phone_input")
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Button(
                        onClick = { onSubmitPhone(phone) },
                        enabled = !isLoading && phone.isNotBlank(),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("telegram_send_code_button")
                    ) {
                        Text(stringResource(R.string.auth_send_code))
                    }
                }
            }

            if (!authError.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = authError,
                    color = NexoColors.ErrorRed,
                    style = MaterialTheme.typography.bodySmall
                )
            }
            Spacer(modifier = Modifier.height(22.dp))
        }
    }
}

@Composable
fun SetAppPinDialog(
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var pin by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.app_lock_set_pin_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.app_lock_set_pin_desc), style = MaterialTheme.typography.bodySmall)
                OutlinedTextField(
                    value = pin,
                    onValueChange = { if (it.length <= 6 && it.all { ch -> ch.isDigit() }) pin = it },
                    label = { Text(stringResource(R.string.app_lock_pin_hint)) },
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(pin) },
                enabled = pin.length >= 4,
                shape = RoundedCornerShape(12.dp)
            ) { Text(stringResource(R.string.save)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
        }
    )
}

@Composable
fun AppLockOverlayScreen(
    hasPinFallback: Boolean,
    canUseBiometric: Boolean,
    onRequestBiometric: () -> Unit,
    onSubmitPin: (String) -> Boolean
) {
    var pin by remember { mutableStateOf("") }
    var pinError by remember { mutableStateOf(false) }

    LaunchedEffect(canUseBiometric) {
        if (canUseBiometric) {
            onRequestBiometric()
        }
    }

    Surface(
        color = MaterialTheme.colorScheme.background,
        modifier = Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing)
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier
                .fillMaxSize()
                .padding(28.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(72.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Outlined.Lock,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(36.dp)
                )
            }
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = stringResource(R.string.app_lock_screen_title),
                style = MaterialTheme.typography.headlineMedium,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = stringResource(R.string.app_lock_screen_desc),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(24.dp))

            if (canUseBiometric) {
                Button(
                    onClick = onRequestBiometric,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("app_lock_biometric_button")
                ) {
                    Icon(Icons.Outlined.Fingerprint, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(stringResource(R.string.app_lock_unlock_biometric))
                }
                Spacer(modifier = Modifier.height(16.dp))
            }

            if (hasPinFallback) {
                OutlinedTextField(
                    value = pin,
                    onValueChange = {
                        if (it.length <= 6 && it.all { ch -> ch.isDigit() }) {
                            pin = it
                            pinError = false
                        }
                    },
                    label = { Text(stringResource(R.string.app_lock_pin_hint)) },
                    isError = pinError,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedButton(
                    onClick = {
                        if (!onSubmitPin(pin)) {
                            pinError = true
                            pin = ""
                        }
                    },
                    enabled = pin.length >= 4,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth().height(48.dp)
                ) {
                    Text(stringResource(R.string.app_lock_unlock_pin))
                }
            }
        }
    }
}

@Composable
fun UpdateCheckDialog(
    info: AppUpdateInfo,
    onOpenRelease: (String) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = if (info.isUpdateAvailable) {
                    stringResource(R.string.update_available_title, info.latestVersionName)
                } else {
                    stringResource(R.string.update_up_to_date_title)
                }
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "${stringResource(R.string.update_channel_label)}: ${info.channel.uppercase()}",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = stringResource(
                        R.string.update_version_compare,
                        "${info.currentVersionName} (${info.currentVersionCode})",
                        "${info.latestVersionName} (${info.latestVersionCode})"
                    ),
                    style = MaterialTheme.typography.bodySmall
                )
                Text(
                    text = "github.com/nguyenthanhan12062001/NexoCloud",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (info.isBelowMinimumSupported) {
                    Surface(
                        color = NexoColors.ErrorRed.copy(alpha = 0.14f),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.update_below_minimum_warning),
                            color = NexoColors.ErrorRed,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }
                if (info.releaseNotes.isNotBlank()) {
                    Text(
                        text = info.releaseNotes,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        },
        confirmButton = {
            if (info.isUpdateAvailable) {
                val targetUrl = info.apkDownloadUrl ?: info.releaseUrl
                Button(
                    onClick = { onOpenRelease(targetUrl) },
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text(
                        text = if (info.apkDownloadUrl != null) {
                            stringResource(R.string.update_download_apk)
                        } else {
                            stringResource(R.string.update_open_release)
                        }
                    )
                }
            } else {
                TextButton(onClick = onDismiss) {
                    Text(stringResource(R.string.discovery_got_it))
                }
            }
        },
        dismissButton = {
            if (info.isUpdateAvailable) {
                Row {
                    if (info.apkDownloadUrl != null) {
                        TextButton(onClick = { onOpenRelease(info.releaseUrl) }) {
                            Text(stringResource(R.string.update_open_release))
                        }
                    }
                    TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
                }
            }
        }
    )
}

@Composable
fun AboutAppDialog(onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.about_app_action)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "NexoCloud v${BuildConfig.VERSION_NAME} (${BuildConfig.RELEASE_CHANNEL})",
                    style = MaterialTheme.typography.titleMedium
                )
                Text(
                    text = "${stringResource(R.string.about_author_label)}: ${stringResource(R.string.about_author_name)}",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = stringResource(R.string.about_description),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.discovery_got_it))
            }
        }
    )
}

@Composable
fun BackgroundPermissionPromptDialog(
    hasNotificationPermission: Boolean,
    hasUnrestrictedBattery: Boolean,
    onRequestNotification: () -> Unit,
    onOpenBatterySettings: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.bg_perm_dialog_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = stringResource(R.string.bg_perm_dialog_desc),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                PermissionActionRow(
                    title = stringResource(R.string.bg_perm_notif_label),
                    granted = hasNotificationPermission,
                    actionLabel = stringResource(R.string.bg_perm_allow),
                    onAction = onRequestNotification
                )
                PermissionActionRow(
                    title = stringResource(R.string.bg_perm_battery_label),
                    granted = hasUnrestrictedBattery,
                    actionLabel = stringResource(R.string.bg_perm_open_settings),
                    onAction = onOpenBatterySettings
                )
            }
        },
        confirmButton = {
            Button(onClick = onDismiss, shape = RoundedCornerShape(12.dp)) {
                Text(stringResource(R.string.bg_perm_done))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.bg_perm_later))
            }
        }
    )
}

@Composable
private fun PermissionActionRow(
    title: String,
    granted: Boolean,
    actionLabel: String,
    onAction: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
        ) {
            Icon(
                imageVector = if (granted) Icons.Outlined.CheckCircle else Icons.Outlined.PendingActions,
                contentDescription = null,
                tint = if (granted) NexoColors.SuccessGreen else Color(0xFFE68A2E),
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Medium
                )
                Text(
                    text = stringResource(if (granted) R.string.bg_perm_granted else R.string.bg_perm_not_granted),
                    style = MaterialTheme.typography.labelSmall,
                    color = if (granted) NexoColors.SuccessGreen else Color(0xFFE68A2E)
                )
            }
            if (!granted) {
                Spacer(modifier = Modifier.width(8.dp))
                TextButton(onClick = onAction) {
                    Text(actionLabel, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

fun folderColorForKey(key: String): Color = when (key) {
    "amber" -> Color(0xFFF3B749)
    "mint" -> Color(0xFF47B881)
    "lavender" -> Color(0xFF8B7AE8)
    "rose" -> Color(0xFFE66C84)
    "sky" -> Color(0xFF56B4E9)
    else -> Color(0xFF2689D8)
}
