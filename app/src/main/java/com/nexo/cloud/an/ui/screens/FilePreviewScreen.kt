package com.nexo.cloud.an.ui.screens

import android.graphics.Bitmap
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import coil3.compose.AsyncImage
import com.nexo.cloud.an.R
import com.nexo.cloud.an.core.data.local.FileEntity
import com.nexo.cloud.an.core.data.local.FolderEntity
import com.nexo.cloud.an.core.model.DeleteChoice
import com.nexo.cloud.an.core.model.LinkStatus
import com.nexo.cloud.an.core.model.MediaCategory
import com.nexo.cloud.an.ui.components.*
import com.nexo.cloud.an.ui.theme.NexoColors
import com.nexo.cloud.an.ui.util.Formatters
import kotlinx.coroutines.Dispatchers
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
    ensureLocalPreview: suspend (FileEntity) -> Result<String>,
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
                    fontFamily = com.nexo.cloud.an.ui.theme.MonoFontFamily,
                    style = MaterialTheme.typography.labelMedium,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                )
            }
        }

        // Bottom White Info & Action Sheet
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
                        enabled = currentFile.localFilePath != null,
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
    ensureLocalPreview: suspend (FileEntity) -> Result<String>
) {
    var localPath by remember(file.clientFileId) { mutableStateOf(file.localFilePath) }
    var isLoading by remember(file.clientFileId) { mutableStateOf(false) }
    var errorMsg by remember(file.clientFileId) { mutableStateOf<String?>(null) }

    val isPdf = file.fileName.endsWith(".pdf", ignoreCase = true) || file.mimeType?.contains("pdf") == true
    val supportsPreview = file.category == MediaCategory.PHOTO || file.category == MediaCategory.VIDEO || isPdf

    LaunchedEffect(file.clientFileId) {
        if (file.linkStatus == LinkStatus.MISSING_ON_CLOUD && (localPath == null || !File(localPath!!).exists())) {
            errorMsg = "MISSING"
            return@LaunchedEffect
        }
        if (supportsPreview && (localPath == null || !File(localPath!!).exists())) {
            isLoading = true
            val res = ensureLocalPreview(file)
            res.onSuccess { localPath = it }.onFailure { errorMsg = it.message }
            isLoading = false
        }
    }

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        when {
            errorMsg == "MISSING" -> {
                Text(
                    text = stringResource(R.string.preview_source_missing_error),
                    color = Color.White,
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
            file.category == MediaCategory.PHOTO && localPath != null -> {
                ZoomablePhoto(path = localPath!!, contentDescription = file.fileName)
            }
            file.category == MediaCategory.VIDEO && localPath != null -> {
                InlineVideoPlayer(path = localPath!!)
            }
            isPdf && localPath != null -> {
                PdfPageListViewer(path = localPath!!)
            }
            else -> {
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(24.dp)) {
                    Icon(
                        imageVector = categoryIcon(file.category),
                        contentDescription = null,
                        tint = Color.White.copy(alpha = 0.8f),
                        modifier = Modifier.size(64.dp)
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = stringResource(R.string.preview_not_supported),
                        color = Color.White.copy(alpha = 0.85f),
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }
        }
    }
}

@Composable
private fun ZoomablePhoto(path: String, contentDescription: String) {
    var scale by remember { mutableFloatStateOf(1f) }
    val state = rememberTransformableState { zoomChange, _, _ ->
        scale = (scale * zoomChange).coerceIn(1f, 4f)
    }
    AsyncImage(
        model = File(path),
        contentDescription = contentDescription,
        contentScale = ContentScale.Fit,
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer(scaleX = scale, scaleY = scale)
            .transformable(state = state)
    )
}

@Composable
private fun InlineVideoPlayer(path: String) {
    val context = LocalContext.current
    val player = remember(path) {
        ExoPlayer.Builder(context).build().apply {
            setMediaItem(MediaItem.fromUri(File(path).toURI().toString()))
            prepare()
        }
    }
    DisposableEffect(player) {
        onDispose { player.release() }
    }
    AndroidView(
        factory = { ctx ->
            PlayerView(ctx).apply {
                this.player = player
                useController = true
            }
        },
        modifier = Modifier.fillMaxSize()
    )
}

@Composable
private fun PdfPageListViewer(path: String) {
    var pages by remember(path) { mutableStateOf<List<Bitmap>>(emptyList()) }
    LaunchedEffect(path) {
        pages = withContext(Dispatchers.IO) {
            val result = mutableListOf<Bitmap>()
            runCatching {
                ParcelFileDescriptor.open(File(path), ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                    PdfRenderer(pfd).use { renderer ->
                        val count = renderer.pageCount.coerceAtMost(15)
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
            }
            result
        }
    }
    LazyColumn(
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
