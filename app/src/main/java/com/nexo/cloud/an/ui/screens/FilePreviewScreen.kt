package com.nexo.cloud.an.ui.screens

import android.graphics.Bitmap
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.view.LayoutInflater
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import coil3.compose.AsyncImagePainter
import coil3.compose.SubcomposeAsyncImage
import coil3.compose.SubcomposeAsyncImageContent
import coil3.request.ImageRequest
import coil3.request.crossfade
import com.nexo.cloud.an.R
import com.nexo.cloud.an.core.data.local.FileEntity
import com.nexo.cloud.an.core.data.local.FolderEntity
import com.nexo.cloud.an.core.model.DeleteChoice
import com.nexo.cloud.an.core.model.LinkStatus
import com.nexo.cloud.an.core.model.MediaCategory
import com.nexo.cloud.an.core.telegram.TdLibTelegramGateway
import com.nexo.cloud.an.ui.components.*
import com.nexo.cloud.an.ui.theme.MonoFontFamily
import com.nexo.cloud.an.ui.theme.NexoColors
import com.nexo.cloud.an.ui.util.Formatters
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.File

@Composable
fun FilePreviewScreen(
    files: List<FileEntity>,
    initialFileId: String,
    folders: List<FolderEntity>,
    vaultUnlocked: Boolean = false,
    recentFolderIds: List<String> = emptyList(),
    confirmBeforeDelete: Boolean,
    ensureLocalPreview: suspend (FileEntity, Boolean) -> Result<String>,
    onBack: () -> Unit,
    onDownload: (String) -> Unit,
    onToggleFavorite: (FileEntity) -> Unit,
    onRename: (String, String) -> Unit,
    onUpdateTags: (String, String) -> Unit,
    onMove: (String, String?) -> Unit,
    onCreateFolder: ((String, String?, String, Boolean, (String) -> Unit) -> Unit)? = null,
    onDelete: (String, DeleteChoice) -> Unit
) {
    BackHandler(onBack = onBack)

    val initialIdx = files.indexOfFirst { it.clientFileId == initialFileId }.coerceAtLeast(0)
    if (files.isEmpty()) {
        onBack()
        return
    }
    val pagerState = rememberPagerState(initialPage = initialIdx, pageCount = { files.size })
    val currentFile = files.getOrNull(pagerState.currentPage) ?: files.first()
    val context = LocalContext.current

    var showMoreMenu by remember { mutableStateOf(false) }
    var showMoveDialog by remember { mutableStateOf(false) }
    var showRenameDialog by remember { mutableStateOf(false) }
    var showTagsDialog by remember { mutableStateOf(false) }
    var showDeleteDialog by remember { mutableStateOf(false) }
    var showPermanentDeleteConfirm by remember { mutableStateOf(false) }

    val hasValidLocalFile = currentFile.localFilePath?.let { path ->
        val f = File(path)
        f.exists() && f.length() > 0L
    } == true

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF0B0F17))
            .windowInsetsPadding(WindowInsets.safeDrawing)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
        ) {
            HorizontalPager(
                state = pagerState,
                modifier = Modifier.fillMaxSize()
            ) { page ->
                val item = files[page]
                PreviewCanvas(
                    file = item,
                    isActivePage = pagerState.currentPage == page,
                    ensureLocalPreview = ensureLocalPreview
                )
            }

            // Top Overlay Bar
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp)
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.42f))
                        .testTag("preview_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                        contentDescription = stringResource(R.string.cancel),
                        tint = Color.White
                    )
                }
                Spacer(modifier = Modifier.weight(1f))
                IconButton(
                    onClick = { onToggleFavorite(currentFile) },
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.42f))
                ) {
                    Icon(
                        imageVector = if (currentFile.isFavorite) Icons.Filled.Star else Icons.Outlined.StarOutline,
                        contentDescription = stringResource(R.string.favorite),
                        tint = if (currentFile.isFavorite) Color(0xFFFFD166) else Color.White
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Box {
                    IconButton(
                        onClick = { showMoreMenu = true },
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.42f))
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.MoreVert,
                            contentDescription = stringResource(R.string.preview_more),
                            tint = Color.White
                        )
                    }
                    DropdownMenu(expanded = showMoreMenu, onDismissRequest = { showMoreMenu = false }) {
                        if (hasValidLocalFile && currentFile.localFilePath != null) {
                            DropdownMenuItem(
                                leadingIcon = {
                                    Icon(Icons.AutoMirrored.Outlined.OpenInNew, contentDescription = null)
                                },
                                text = { Text(stringResource(R.string.preview_open_external)) },
                                onClick = {
                                    showMoreMenu = false
                                    Formatters.openLocalFileExternal(
                                        context = context,
                                        localPath = currentFile.localFilePath,
                                        mimeType = currentFile.mimeType,
                                        title = currentFile.fileName
                                    )
                                }
                            )
                        }
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.rename)) },
                            onClick = { showMoreMenu = false; showRenameDialog = true }
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.edit_tags_title)) },
                            onClick = { showMoreMenu = false; showTagsDialog = true }
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.move)) },
                            onClick = { showMoreMenu = false; showMoveDialog = true }
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.delete), color = NexoColors.ErrorRed) },
                            onClick = {
                                showMoreMenu = false
                                if (confirmBeforeDelete) showDeleteDialog = true
                                else {
                                    onDelete(currentFile.clientFileId, DeleteChoice.DEVICE_ONLY)
                                    onBack()
                                }
                            }
                        )
                    }
                }
            }

            // Counter pill
            Surface(
                shape = RoundedCornerShape(50),
                color = Color.Black.copy(alpha = 0.55f),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 14.dp)
            ) {
                Text(
                    text = "${pagerState.currentPage + 1} / ${files.size}",
                    color = Color.White,
                    fontFamily = MonoFontFamily,
                    style = MaterialTheme.typography.labelMedium,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                )
            }
        }

        // Bottom Info & Action Sheet
        Surface(
            shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
            color = MaterialTheme.colorScheme.surface,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(20.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    FileThumbnailBox(file = currentFile, modifier = Modifier.size(54.dp))
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = currentFile.fileName,
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        val ext = currentFile.fileName.substringAfterLast('.', "").uppercase()
                        Text(
                            text = "${Formatters.formatBytes(currentFile.fileSize)} • $ext",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = stringResource(R.string.preview_uploaded_date, Formatters.formatDate(currentFile.uploadedAt)),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (currentFile.tagsCsv.isNotBlank()) {
                            Text(
                                text = "#${currentFile.tagsCsv}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    PreviewActionButton(
                        icon = Icons.Outlined.Download,
                        label = stringResource(R.string.preview_download),
                        isPrimary = true,
                        enabled = currentFile.linkStatus == LinkStatus.LINKED,
                        onClick = { onDownload(currentFile.clientFileId) },
                        modifier = Modifier.weight(1f).testTag("preview_download_button")
                    )
                    PreviewActionButton(
                        icon = Icons.Outlined.Share,
                        label = stringResource(R.string.preview_share),
                        isPrimary = false,
                        enabled = hasValidLocalFile,
                        onClick = { Formatters.shareLocalFile(context, currentFile) },
                        modifier = Modifier.weight(1f).testTag("preview_share_button")
                    )
                    PreviewActionButton(
                        icon = Icons.Outlined.DriveFileMove,
                        label = stringResource(R.string.preview_move),
                        isPrimary = false,
                        enabled = true,
                        onClick = { showMoveDialog = true },
                        modifier = Modifier.weight(1f)
                    )
                    PreviewActionButton(
                        icon = Icons.Outlined.DeleteOutline,
                        label = stringResource(R.string.delete),
                        isPrimary = false,
                        enabled = true,
                        onClick = {
                            if (confirmBeforeDelete) showDeleteDialog = true
                            else {
                                onDelete(currentFile.clientFileId, DeleteChoice.DEVICE_ONLY)
                                onBack()
                            }
                        },
                        modifier = Modifier.weight(1f).testTag("preview_delete_button")
                    )
                }
            }
        }
    }

    if (showRenameDialog) {
        RenameDialog(
            initialName = currentFile.fileName,
            onConfirm = { newName ->
                onRename(currentFile.clientFileId, newName)
                showRenameDialog = false
            },
            onDismiss = { showRenameDialog = false }
        )
    }

    if (showMoveDialog) {
        MoveFolderDialog(
            folders = folders,
            vaultUnlocked = vaultUnlocked,
            recentFolderIds = recentFolderIds,
            onCreateFolder = onCreateFolder,
            onConfirm = { targetId ->
                onMove(currentFile.clientFileId, targetId)
                showMoveDialog = false
            },
            onDismiss = { showMoveDialog = false }
        )
    }

    if (showTagsDialog) {
        EditTagsDialog(
            initialTagsCsv = currentFile.tagsCsv,
            onConfirm = { tags ->
                onUpdateTags(currentFile.clientFileId, tags)
                showTagsDialog = false
            },
            onDismiss = { showTagsDialog = false }
        )
    }

    if (showDeleteDialog) {
        DeleteChoiceDialog(
            targetName = currentFile.fileName,
            isInsideTrash = currentFile.isTrashed,
            onChoice = { choice ->
                showDeleteDialog = false
                when (choice) {
                    DeleteChoice.CANCEL -> Unit
                    DeleteChoice.CLOUD_AND_DEVICE -> showPermanentDeleteConfirm = true
                    DeleteChoice.MOVE_TO_TRASH -> {
                        onDelete(currentFile.clientFileId, choice)
                        onBack()
                    }
                    DeleteChoice.DEVICE_ONLY -> onDelete(currentFile.clientFileId, choice)
                }
            }
        )
    }

    if (showPermanentDeleteConfirm) {
        ConfirmPermanentCloudDeleteDialog(
            targetName = currentFile.fileName,
            onConfirm = {
                showPermanentDeleteConfirm = false
                onDelete(currentFile.clientFileId, DeleteChoice.CLOUD_AND_DEVICE)
                onBack()
            },
            onDismiss = { showPermanentDeleteConfirm = false }
        )
    }
}

@Composable
private fun PreviewCanvas(
    file: FileEntity,
    isActivePage: Boolean,
    ensureLocalPreview: suspend (FileEntity, Boolean) -> Result<String>
) {
    val context = LocalContext.current
    var retryNonce by remember(file.clientFileId) { mutableIntStateOf(0) }
    var forceRedownload by remember(file.clientFileId) { mutableStateOf(false) }

    val effectiveCategory = remember(file.fileName, file.mimeType, file.category) {
        val detected = TdLibTelegramGateway.categorizeFile(file.fileName, file.mimeType)
        if (detected != MediaCategory.OTHER) detected else file.category
    }
    val isPdf = remember(file.fileName, file.mimeType) {
        file.fileName.endsWith(".pdf", ignoreCase = true) ||
            file.mimeType?.contains("pdf", ignoreCase = true) == true
    }
    val supportsPreview = effectiveCategory == MediaCategory.PHOTO ||
        effectiveCategory == MediaCategory.VIDEO ||
        effectiveCategory == MediaCategory.AUDIO ||
        isPdf

    val initialDiskPath = remember(file.clientFileId, file.localFilePath) {
        file.localFilePath?.takeIf { path ->
            val f = File(path)
            f.exists() && f.length() > 0L
        }
    }
    var localPath by remember(file.clientFileId) { mutableStateOf(initialDiskPath) }
    var isLoading by remember(file.clientFileId) { mutableStateOf(false) }
    var errorMsg by remember(file.clientFileId) { mutableStateOf<String?>(null) }

    LaunchedEffect(file.clientFileId, file.localFilePath, retryNonce) {
        errorMsg = null
        val diskValid = if (!forceRedownload) {
            file.localFilePath?.takeIf { path ->
                val f = File(path)
                f.exists() && f.length() > 0L
            } ?: localPath?.takeIf { path ->
                val f = File(path)
                f.exists() && f.length() > 0L
            }
        } else {
            null
        }

        if (diskValid != null) {
            localPath = diskValid
            isLoading = false
            return@LaunchedEffect
        }

        if (file.linkStatus == LinkStatus.MISSING_ON_CLOUD) {
            errorMsg = "MISSING"
            isLoading = false
            return@LaunchedEffect
        }

        if (supportsPreview) {
            isLoading = true
            val res = ensureLocalPreview(file, forceRedownload)
            forceRedownload = false
            res.onSuccess { resolved ->
                val f = File(resolved)
                if (f.exists() && f.length() > 0L) {
                    localPath = resolved
                } else {
                    errorMsg = context.getString(R.string.preview_load_failed)
                }
            }.onFailure { err ->
                errorMsg = err.message ?: context.getString(R.string.preview_load_failed)
            }
            isLoading = false
        }
    }

    val validLocalPath = localPath?.takeIf { path ->
        val f = File(path)
        f.exists() && f.length() > 0L
    }

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        when {
            errorMsg == "MISSING" -> {
                Text(
                    text = stringResource(R.string.preview_source_missing_error),
                    color = Color.White,
                    textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(24.dp)
                )
            }
            isLoading -> {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = stringResource(R.string.preview_loading_cloud),
                        color = Color.White.copy(alpha = 0.85f),
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
            errorMsg != null -> {
                PreviewErrorCard(
                    message = errorMsg ?: stringResource(R.string.preview_load_failed),
                    localPath = validLocalPath,
                    mimeType = file.mimeType,
                    fileName = file.fileName,
                    onRetry = {
                        forceRedownload = true
                        retryNonce++
                    }
                )
            }
            effectiveCategory == MediaCategory.PHOTO && validLocalPath != null -> {
                ZoomablePhoto(
                    path = validLocalPath,
                    fileName = file.fileName,
                    mimeType = file.mimeType,
                    onRetryRedownload = {
                        forceRedownload = true
                        retryNonce++
                    }
                )
            }
            effectiveCategory == MediaCategory.VIDEO && validLocalPath != null -> {
                InlineVideoPlayer(
                    path = validLocalPath,
                    fileName = file.fileName,
                    mimeType = file.mimeType,
                    isActivePage = isActivePage,
                    onRetryRedownload = {
                        forceRedownload = true
                        retryNonce++
                    }
                )
            }
            effectiveCategory == MediaCategory.AUDIO && validLocalPath != null -> {
                InlineAudioPlayer(
                    path = validLocalPath,
                    fileName = file.fileName,
                    isActivePage = isActivePage,
                    onOpenExternal = {
                        Formatters.openLocalFileExternal(context, validLocalPath, file.mimeType, file.fileName)
                    }
                )
            }
            isPdf && validLocalPath != null -> {
                PdfPageListViewer(
                    path = validLocalPath,
                    fileName = file.fileName,
                    mimeType = file.mimeType
                )
            }
            else -> {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.padding(24.dp)
                ) {
                    Icon(
                        imageVector = categoryIcon(effectiveCategory),
                        contentDescription = null,
                        tint = Color.White.copy(alpha = 0.8f),
                        modifier = Modifier.size(64.dp)
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = stringResource(R.string.preview_not_supported),
                        color = Color.White.copy(alpha = 0.85f),
                        textAlign = TextAlign.Center,
                        style = MaterialTheme.typography.bodyMedium
                    )
                    if (validLocalPath != null) {
                        Spacer(modifier = Modifier.height(14.dp))
                        OutlinedButton(
                            onClick = {
                                Formatters.openLocalFileExternal(context, validLocalPath, file.mimeType, file.fileName)
                            }
                        ) {
                            Icon(Icons.AutoMirrored.Outlined.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(stringResource(R.string.preview_open_external), color = Color.White)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PreviewErrorCard(
    message: String,
    localPath: String?,
    mimeType: String?,
    fileName: String,
    onRetry: () -> Unit
) {
    val context = LocalContext.current
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.padding(24.dp)
    ) {
        Icon(
            imageVector = Icons.Outlined.ErrorOutline,
            contentDescription = null,
            tint = NexoColors.ErrorRed,
            modifier = Modifier.size(52.dp)
        )
        Spacer(modifier = Modifier.height(12.dp))
        Text(
            text = message,
            color = Color.White.copy(alpha = 0.9f),
            textAlign = TextAlign.Center,
            style = MaterialTheme.typography.bodyMedium
        )
        Spacer(modifier = Modifier.height(16.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Button(
                onClick = onRetry,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.testTag("preview_retry_button")
            ) {
                Icon(Icons.Outlined.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(stringResource(R.string.preview_retry))
            }
            if (localPath != null) {
                OutlinedButton(
                    onClick = {
                        Formatters.openLocalFileExternal(context, localPath, mimeType, fileName)
                    },
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(
                        Icons.AutoMirrored.Outlined.OpenInNew,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(stringResource(R.string.preview_open_external), color = Color.White)
                }
            }
        }
    }
}

@Composable
private fun ZoomablePhoto(
    path: String,
    fileName: String,
    mimeType: String?,
    onRetryRedownload: () -> Unit
) {
    val context = LocalContext.current
    var scale by remember(path) { mutableFloatStateOf(1f) }
    var offset by remember(path) { mutableStateOf(Offset.Zero) }

    val imageRequest = remember(path, context) {
        ImageRequest.Builder(context)
            .data(File(path))
            .crossfade(true)
            .build()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(path) {
                detectTapGestures(
                    onDoubleTap = {
                        if (scale > 1.05f) {
                            scale = 1f
                            offset = Offset.Zero
                        } else {
                            scale = 2.5f
                        }
                    }
                )
            }
            .pointerInput(path) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    do {
                        val event = awaitPointerEvent()
                        val pressedCount = event.changes.count { it.pressed }
                        val zoomChange = event.calculateZoom()
                        val panChange = event.calculatePan()
                        // Only intercept gestures for multi-touch pinch or while already zoomed in
                        // so single-finger horizontal swipes pass through smoothly to HorizontalPager.
                        if (pressedCount >= 2 || scale > 1.02f) {
                            val newScale = (scale * zoomChange).coerceIn(1f, 4f)
                            scale = newScale
                            if (newScale <= 1.02f) {
                                scale = 1f
                                offset = Offset.Zero
                            } else {
                                val maxOffsetX = (size.width * (newScale - 1f)) / 2f
                                val maxOffsetY = (size.height * (newScale - 1f)) / 2f
                                offset = Offset(
                                    x = (offset.x + panChange.x).coerceIn(-maxOffsetX, maxOffsetX),
                                    y = (offset.y + panChange.y).coerceIn(-maxOffsetY, maxOffsetY)
                                )
                            }
                            event.changes.forEach { it.consume() }
                        }
                    } while (event.changes.any { it.pressed })
                }
            },
        contentAlignment = Alignment.Center
    ) {
        SubcomposeAsyncImage(
            model = imageRequest,
            contentDescription = fileName,
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer(
                    scaleX = scale,
                    scaleY = scale,
                    translationX = offset.x,
                    translationY = offset.y
                )
        ) {
            when (val state = painter.state.collectAsState().value) {
                is AsyncImagePainter.State.Loading, AsyncImagePainter.State.Empty -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                    }
                }
                is AsyncImagePainter.State.Error -> {
                    PreviewErrorCard(
                        message = state.result.throwable.message
                            ?: stringResource(R.string.preview_load_failed),
                        localPath = path,
                        mimeType = mimeType,
                        fileName = fileName,
                        onRetry = onRetryRedownload
                    )
                }
                is AsyncImagePainter.State.Success -> {
                    SubcomposeAsyncImageContent()
                }
            }
        }
    }
}

@Composable
private fun InlineVideoPlayer(
    path: String,
    fileName: String,
    mimeType: String?,
    isActivePage: Boolean,
    onRetryRedownload: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var playerError by remember(path) { mutableStateOf<String?>(null) }
    var isBuffering by remember(path) { mutableStateOf(true) }

    val player = remember(path) {
        ExoPlayer.Builder(context).build().apply {
            setMediaItem(MediaItem.fromUri(Uri.fromFile(File(path))))
            repeatMode = Player.REPEAT_MODE_OFF
            prepare()
        }
    }

    LaunchedEffect(player, isActivePage) {
        player.playWhenReady = isActivePage
        if (!isActivePage) {
            player.pause()
        }
    }

    DisposableEffect(player, lifecycleOwner) {
        val listener = object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                isBuffering = playbackState == Player.STATE_BUFFERING
            }

            override fun onPlayerError(error: PlaybackException) {
                isBuffering = false
                playerError = error.localizedMessage ?: context.getString(R.string.preview_load_failed)
            }
        }
        val lifecycleObserver = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE || event == Lifecycle.Event.ON_STOP) {
                player.pause()
            }
        }
        player.addListener(listener)
        lifecycleOwner.lifecycle.addObserver(lifecycleObserver)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(lifecycleObserver)
            player.removeListener(listener)
            player.release()
        }
    }

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        if (playerError != null) {
            PreviewErrorCard(
                message = playerError ?: stringResource(R.string.preview_load_failed),
                localPath = path,
                mimeType = mimeType,
                fileName = fileName,
                onRetry = {
                    playerError = null
                    onRetryRedownload()
                }
            )
        } else {
            AndroidView(
                factory = { ctx ->
                    val view = LayoutInflater.from(ctx).inflate(R.layout.view_texture_player, null, false) as PlayerView
                    view.player = player
                    view.useController = true
                    view.keepScreenOn = true
                    view
                },
                update = { view ->
                    if (view.player !== player) {
                        view.player = player
                    }
                    view.keepScreenOn = isActivePage
                },
                onRelease = { view ->
                    view.player = null
                    view.keepScreenOn = false
                },
                modifier = Modifier.fillMaxSize()
            )
            if (isBuffering) {
                CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
            }
        }
    }
}

@Composable
private fun InlineAudioPlayer(
    path: String,
    fileName: String,
    isActivePage: Boolean,
    onOpenExternal: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var isPlaying by remember(path) { mutableStateOf(false) }
    var positionMs by remember(path) { mutableLongStateOf(0L) }
    var durationMs by remember(path) { mutableLongStateOf(0L) }

    val player = remember(path) {
        ExoPlayer.Builder(context).build().apply {
            setMediaItem(MediaItem.fromUri(Uri.fromFile(File(path))))
            prepare()
        }
    }

    LaunchedEffect(isActivePage) {
        if (!isActivePage) {
            player.pause()
        }
    }

    LaunchedEffect(player, isPlaying) {
        while (true) {
            positionMs = player.currentPosition.coerceAtLeast(0L)
            durationMs = player.duration.takeIf { it > 0L } ?: 0L
            isPlaying = player.isPlaying
            delay(350L)
        }
    }

    DisposableEffect(player, lifecycleOwner) {
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
            }
        }
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE || event == Lifecycle.Event.ON_STOP) {
                player.pause()
            }
        }
        player.addListener(listener)
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            player.removeListener(listener)
            player.release()
        }
    }

    Surface(
        shape = RoundedCornerShape(24.dp),
        color = Color(0xFF171E2C),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp)
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(24.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(72.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.2f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Outlined.AudioFile,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(36.dp)
                )
            }
            Spacer(modifier = Modifier.height(14.dp))
            Text(
                text = fileName,
                color = Color.White,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 2,
                textAlign = TextAlign.Center,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(16.dp))
            if (durationMs > 0L) {
                Slider(
                    value = (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f),
                    onValueChange = { frac ->
                        player.seekTo((frac * durationMs).toLong())
                    },
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = Formatters.formatDuration((positionMs / 1000L).toInt()).ifBlank { "00:00" },
                        color = Color.White.copy(alpha = 0.7f),
                        fontFamily = MonoFontFamily,
                        style = MaterialTheme.typography.labelSmall
                    )
                    Text(
                        text = Formatters.formatDuration((durationMs / 1000L).toInt()).ifBlank { "00:00" },
                        color = Color.White.copy(alpha = 0.7f),
                        fontFamily = MonoFontFamily,
                        style = MaterialTheme.typography.labelSmall
                    )
                }
            }
            Spacer(modifier = Modifier.height(14.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                FilledIconButton(
                    onClick = { if (player.isPlaying) player.pause() else player.play() },
                    modifier = Modifier.size(56.dp)
                ) {
                    Icon(
                        imageVector = if (isPlaying) Icons.Outlined.Pause else Icons.Outlined.PlayArrow,
                        contentDescription = fileName,
                        modifier = Modifier.size(28.dp)
                    )
                }
                OutlinedButton(onClick = onOpenExternal, shape = RoundedCornerShape(14.dp)) {
                    Icon(Icons.AutoMirrored.Outlined.OpenInNew, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(stringResource(R.string.preview_open_external), color = Color.White)
                }
            }
        }
    }
}

@Composable
private fun PdfPageListViewer(
    path: String,
    fileName: String,
    mimeType: String?
) {
    val context = LocalContext.current
    var pages by remember(path) { mutableStateOf<List<Bitmap>>(emptyList()) }
    var isRendering by remember(path) { mutableStateOf(true) }
    var failed by remember(path) { mutableStateOf(false) }

    LaunchedEffect(path) {
        isRendering = true
        failed = false
        val rendered = withContext(Dispatchers.IO) {
            val result = mutableListOf<Bitmap>()
            val ok = runCatching {
                ParcelFileDescriptor.open(File(path), ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                    PdfRenderer(pfd).use { renderer ->
                        val count = renderer.pageCount.coerceAtMost(25)
                        for (i in 0 until count) {
                            renderer.openPage(i).use { page ->
                                val bmp = Bitmap.createBitmap(
                                    (page.width * 1.5f).toInt().coerceAtLeast(1),
                                    (page.height * 1.5f).toInt().coerceAtLeast(1),
                                    Bitmap.Config.ARGB_8888
                                )
                                bmp.eraseColor(android.graphics.Color.WHITE)
                                page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                                result.add(bmp)
                            }
                        }
                    }
                }
            }.isSuccess
            if (ok && result.isNotEmpty()) result else null
        }
        if (rendered != null) {
            pages = rendered
        } else {
            failed = true
        }
        isRendering = false
    }

    when {
        isRendering -> Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
        }
        failed -> Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(24.dp)
        ) {
            Text(
                text = stringResource(R.string.preview_load_failed),
                color = Color.White,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(12.dp))
            OutlinedButton(
                onClick = { Formatters.openLocalFileExternal(context, path, mimeType, fileName) }
            ) {
                Icon(Icons.AutoMirrored.Outlined.OpenInNew, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(stringResource(R.string.preview_open_external), color = Color.White)
            }
        }
        else -> LazyColumn(
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            items(pages) { bmp ->
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = Color.White,
                    shadowElevation = 2.dp
                ) {
                    Image(
                        bitmap = bmp.asImageBitmap(),
                        contentDescription = null,
                        contentScale = ContentScale.FillWidth,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
    }
}

@Composable
private fun PreviewActionButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    isPrimary: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(14.dp),
        color = if (isPrimary) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
        modifier = modifier.height(64.dp)
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier.padding(horizontal = 4.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (isPrimary) Color.White else MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Medium,
                color = if (isPrimary) Color.White else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
