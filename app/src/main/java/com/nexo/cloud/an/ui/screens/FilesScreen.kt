package com.nexo.cloud.an.ui.screens

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.ViewList
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.nexo.cloud.an.R
import com.nexo.cloud.an.core.data.local.FileEntity
import com.nexo.cloud.an.core.data.local.FolderEntity
import com.nexo.cloud.an.core.data.preferences.AppPreferences
import com.nexo.cloud.an.core.model.*
import com.nexo.cloud.an.ui.components.*
import com.nexo.cloud.an.ui.theme.NexoColors
import com.nexo.cloud.an.ui.util.Formatters
import com.nexo.cloud.an.ui.viewmodel.FilesFilterState
import com.nexo.cloud.an.ui.viewmodel.PendingUploadItem

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun FilesScreen(
    preferences: AppPreferences,
    availablePeers: List<StoragePeer>,
    filterState: FilesFilterState,
    folders: List<FolderEntity>,
    allFolders: List<FolderEntity>,
    files: List<FileEntity>,
    allFilesForPeer: List<FileEntity>,
    trashedCount: Int,
    availableTags: List<String>,
    vaultUnlocked: Boolean,
    pendingUploadItems: List<PendingUploadItem>,
    isSyncing: Boolean,
    showDiscoveryBanner: Boolean,
    onDismissDiscovery: () -> Unit,
    onSkipDiscovery: () -> Unit,
    onSwitchPeer: (StoragePeer) -> Unit,
    onSearchChange: (String) -> Unit,
    onCategoryChange: (MediaCategory?) -> Unit,
    onSmartFilterChange: (SmartFilter) -> Unit,
    onTagFilterChange: (String?) -> Unit,
    onSortChange: (SortOption) -> Unit,
    onToggleGridMode: () -> Unit,
    onOpenFolder: (String?) -> Unit,
    onToggleVaultAccess: () -> Unit,
    onToggleFileSelect: (String) -> Unit,
    onClearSelection: () -> Unit,
    onOpenFilePreview: (String) -> Unit,
    onPrepareUploadUris: (List<Uri>) -> Unit,
    onClearPendingUploads: () -> Unit,
    onStartUpload: (String?, Boolean, Boolean) -> Unit,
    onCreateFolder: (String, String, Boolean) -> Unit,
    onRenameFolder: (String, String) -> Unit,
    onToggleFolderVault: (FolderEntity) -> Unit,
    onDeleteFolder: (String) -> Unit,
    onRenameFile: (String, String) -> Unit,
    onUpdateTags: (String, String) -> Unit,
    onMoveFile: (String, String?) -> Unit,
    onMoveSelectedFiles: (String?) -> Unit,
    onToggleFavorite: (FileEntity) -> Unit,
    onDownloadFile: (String) -> Unit,
    onRestoreFile: (String) -> Unit,
    onEmptyTrash: () -> Unit,
    onDeleteFile: (String, DeleteChoice) -> Unit,
    onDeleteSelectedFiles: (DeleteChoice) -> Unit,
    onSyncNow: () -> Unit,
    onEnsureThumbnail: (FileEntity) -> Unit = {},
    isConnected: Boolean = false,
    isRefreshingPeers: Boolean = false,
    isCreatingChannel: Boolean = false,
    onRefreshPeers: () -> Unit = {},
    onCreatePrivateChannel: (String) -> Unit = {}
) {
    var showPeerSheet by remember { mutableStateOf(false) }
    var showCategoryMenu by remember { mutableStateOf(false) }
    var showSortMenu by remember { mutableStateOf(false) }
    var showCreateFolderDialog by remember { mutableStateOf(false) }
    var showUploadPickerMenu by remember { mutableStateOf(false) }
    var renameTargetFile by remember { mutableStateOf<FileEntity?>(null) }
    var tagsTargetFile by remember { mutableStateOf<FileEntity?>(null) }
    var renameTargetFolder by remember { mutableStateOf<FolderEntity?>(null) }
    var moveTargetFile by remember { mutableStateOf<FileEntity?>(null) }
    var showMoveSelectedDialog by remember { mutableStateOf(false) }
    var deleteTargetFile by remember { mutableStateOf<FileEntity?>(null) }
    var showDeleteSelectedDialog by remember { mutableStateOf(false) }
    var showEmptyTrashConfirm by remember { mutableStateOf(false) }

    val mediaPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia()
    ) { uris ->
        if (uris.isNotEmpty()) onPrepareUploadUris(uris)
    }

    val documentPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) onPrepareUploadUris(uris)
    }

    val isSelectionMode = filterState.selectedFileIds.isNotEmpty()
    val currentFolder = allFolders.firstOrNull { it.folderId == filterState.currentFolderId }
    val isInTrash = filterState.smartFilter == SmartFilter.TRASH

    BackHandler(enabled = isSelectionMode || filterState.currentFolderId != null || isInTrash) {
        when {
            isSelectionMode -> onClearSelection()
            isInTrash -> onSmartFilterChange(SmartFilter.ALL)
            currentFolder != null -> onOpenFolder(currentFolder.parentFolderId)
        }
    }

    val columns = when (preferences.gridSizeSetting) {
        GridSizeSetting.COMPACT -> 4
        GridSizeSetting.LARGE -> 2
        GridSizeSetting.AUTO -> 3
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                if (isSelectionMode) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        IconButton(onClick = onClearSelection) {
                            Icon(Icons.Outlined.Close, contentDescription = stringResource(R.string.cancel))
                        }
                        Text(
                            text = stringResource(R.string.selected_count, filterState.selectedFileIds.size),
                            style = MaterialTheme.typography.titleLarge,
                            modifier = Modifier.weight(1f)
                        )
                    }
                } else {
                    Column {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            if (currentFolder != null) {
                                IconButton(
                                    onClick = { onOpenFolder(currentFolder.parentFolderId) },
                                    modifier = Modifier.size(44.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                                        contentDescription = stringResource(R.string.cancel)
                                    )
                                }
                            }
                            Text(
                                text = currentFolder?.folderName ?: stringResource(R.string.files_title),
                                style = MaterialTheme.typography.headlineLarge,
                                modifier = Modifier.weight(1f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            IconButton(
                                onClick = onToggleVaultAccess,
                                modifier = Modifier.testTag("files_vault_toggle_button")
                            ) {
                                Icon(
                                    imageVector = if (vaultUnlocked) Icons.Outlined.LockOpen else Icons.Outlined.Lock,
                                    contentDescription = stringResource(R.string.vault_toggle_desc),
                                    tint = if (vaultUnlocked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            IconButton(
                                onClick = { showCreateFolderDialog = true },
                                modifier = Modifier.testTag("files_new_folder_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.CreateNewFolder,
                                    contentDescription = stringResource(R.string.new_folder)
                                )
                            }
                            IconButton(
                                onClick = onSyncNow,
                                modifier = Modifier.testTag("files_sync_button")
                            ) {
                                if (isSyncing) {
                                    CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                                } else {
                                    Icon(
                                        imageVector = Icons.Outlined.Sync,
                                        contentDescription = stringResource(R.string.sync_now)
                                    )
                                }
                            }
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        PeerSwitcherPill(
                            peerTitle = preferences.activePeerTitle,
                            peerType = preferences.activePeerType,
                            onClick = { showPeerSheet = true }
                        )
                    }
                }
            }

            if (showDiscoveryBanner) {
                item {
                    FeatureDiscoveryBanner(
                        message = stringResource(R.string.discovery_step_files),
                        onGotIt = onDismissDiscovery,
                        onDismissAll = onSkipDiscovery
                    )
                }
            }

            item {
                OutlinedTextField(
                    value = filterState.searchQuery,
                    onValueChange = onSearchChange,
                    placeholder = { Text(stringResource(R.string.search_library_hint)) },
                    leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                    trailingIcon = {
                        if (filterState.searchQuery.isNotEmpty()) {
                            IconButton(onClick = { onSearchChange("") }) {
                                Icon(Icons.Outlined.Close, contentDescription = null)
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = MaterialTheme.colorScheme.surface,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                        unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("files_search_input")
                )
            }

            // Smart filter chips row
            item {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                ) {
                    SmartFilterChip(
                        label = stringResource(R.string.filter_all),
                        selected = filterState.smartFilter == SmartFilter.ALL,
                        onClick = { onSmartFilterChange(SmartFilter.ALL) }
                    )
                    SmartFilterChip(
                        label = stringResource(R.string.filter_favorites),
                        selected = filterState.smartFilter == SmartFilter.FAVORITES,
                        onClick = { onSmartFilterChange(SmartFilter.FAVORITES) }
                    )
                    SmartFilterChip(
                        label = stringResource(R.string.filter_large),
                        selected = filterState.smartFilter == SmartFilter.LARGE_FILES,
                        onClick = { onSmartFilterChange(SmartFilter.LARGE_FILES) }
                    )
                    SmartFilterChip(
                        label = stringResource(R.string.filter_unfiled),
                        selected = filterState.smartFilter == SmartFilter.UNFILED,
                        onClick = { onSmartFilterChange(SmartFilter.UNFILED) }
                    )
                    SmartFilterChip(
                        label = stringResource(R.string.filter_offline),
                        selected = filterState.smartFilter == SmartFilter.OFFLINE_READY,
                        onClick = { onSmartFilterChange(SmartFilter.OFFLINE_READY) }
                    )
                    SmartFilterChip(
                        label = stringResource(R.string.filter_duplicates),
                        selected = filterState.smartFilter == SmartFilter.DUPLICATES,
                        onClick = { onSmartFilterChange(SmartFilter.DUPLICATES) }
                    )
                    SmartFilterChip(
                        label = stringResource(R.string.filter_trash_count, trashedCount),
                        selected = filterState.smartFilter == SmartFilter.TRASH,
                        onClick = { onSmartFilterChange(SmartFilter.TRASH) }
                    )
                }
            }

            if (availableTags.isNotEmpty() && !isInTrash) {
                item {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                    ) {
                        availableTags.forEach { tag ->
                            val selected = filterState.selectedTag.equals(tag, ignoreCase = true)
                            FilterChip(
                                selected = selected,
                                onClick = { onTagFilterChange(tag) },
                                leadingIcon = {
                                    Icon(Icons.Outlined.Tag, contentDescription = null, modifier = Modifier.size(14.dp))
                                },
                                label = { Text(tag) },
                                shape = CircleShape
                            )
                        }
                    }
                }
            }

            item {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Box {
                        FilterChip(
                            selected = filterState.selectedCategory != null,
                            onClick = { showCategoryMenu = true },
                            label = { Text(categoryLabel(filterState.selectedCategory)) },
                            trailingIcon = {
                                Icon(Icons.Outlined.KeyboardArrowDown, contentDescription = null, modifier = Modifier.size(16.dp))
                            },
                            shape = CircleShape
                        )
                        DropdownMenu(expanded = showCategoryMenu, onDismissRequest = { showCategoryMenu = false }) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.cat_all)) },
                                onClick = { onCategoryChange(null); showCategoryMenu = false }
                            )
                            listOf(
                                MediaCategory.PHOTO,
                                MediaCategory.VIDEO,
                                MediaCategory.DOCUMENT,
                                MediaCategory.AUDIO,
                                MediaCategory.ARCHIVE
                            ).forEach { cat ->
                                DropdownMenuItem(
                                    text = { Text(categoryLabel(cat)) },
                                    onClick = { onCategoryChange(cat); showCategoryMenu = false }
                                )
                            }
                        }
                    }

                    Box {
                        FilterChip(
                            selected = false,
                            onClick = { showSortMenu = true },
                            label = { Text(sortLabel(filterState.sortOption)) },
                            trailingIcon = {
                                Icon(Icons.Outlined.KeyboardArrowDown, contentDescription = null, modifier = Modifier.size(16.dp))
                            },
                            shape = CircleShape
                        )
                        DropdownMenu(expanded = showSortMenu, onDismissRequest = { showSortMenu = false }) {
                            SortOption.entries.forEach { option ->
                                DropdownMenuItem(
                                    text = { Text(sortLabel(option)) },
                                    onClick = { onSortChange(option); showSortMenu = false }
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.weight(1f))

                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.testTag("files_view_toggle")
                    ) {
                        Row(modifier = Modifier.padding(3.dp)) {
                            IconButton(
                                onClick = { if (filterState.gridMode != GridMode.GRID) onToggleGridMode() },
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(RoundedCornerShape(9.dp))
                                    .background(
                                        if (filterState.gridMode == GridMode.GRID) MaterialTheme.colorScheme.primary
                                        else Color.Transparent
                                    )
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.GridView,
                                    contentDescription = "Grid",
                                    tint = if (filterState.gridMode == GridMode.GRID) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            IconButton(
                                onClick = { if (filterState.gridMode != GridMode.LIST) onToggleGridMode() },
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(RoundedCornerShape(9.dp))
                                    .background(
                                        if (filterState.gridMode == GridMode.LIST) MaterialTheme.colorScheme.primary
                                        else Color.Transparent
                                    )
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Outlined.ViewList,
                                    contentDescription = "List",
                                    tint = if (filterState.gridMode == GridMode.LIST) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }

            if (isInTrash) {
                item {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = NexoColors.PastelDoc,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(14.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.DeleteSweep,
                                contentDescription = null,
                                tint = Color(0xFFB54708)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = stringResource(R.string.trash_banner_desc),
                                style = MaterialTheme.typography.bodySmall,
                                color = Color(0xFF7A2E0E),
                                modifier = Modifier.weight(1f)
                            )
                            if (files.isNotEmpty()) {
                                TextButton(onClick = { showEmptyTrashConfirm = true }) {
                                    Text(
                                        text = stringResource(R.string.trash_empty_action),
                                        color = NexoColors.ErrorRed,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (folders.isEmpty() && files.isEmpty()) {
                item {
                    Surface(
                        shape = RoundedCornerShape(22.dp),
                        color = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.padding(28.dp)
                        ) {
                            Image(
                                painter = painterResource(id = R.drawable.img_empty_library),
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(140.dp)
                                    .clip(RoundedCornerShape(18.dp))
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            Text(
                                text = stringResource(if (isInTrash) R.string.trash_empty_title else R.string.empty_library_title),
                                style = MaterialTheme.typography.titleLarge
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = stringResource(if (isInTrash) R.string.trash_empty_desc else R.string.empty_library_desc),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            if (folders.isNotEmpty()) {
                item {
                    Text(
                        text = stringResource(R.string.folders_section),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                val folderRows = folders.chunked(columns)
                items(folderRows) { rowFolders ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        rowFolders.forEach { folder ->
                            val countInFolder = allFilesForPeer.count { it.folderId == folder.folderId }
                            FolderGridCard(
                                folder = folder,
                                itemCount = countInFolder,
                                onClick = { onOpenFolder(folder.folderId) },
                                onRename = { renameTargetFolder = folder },
                                onToggleVault = { onToggleFolderVault(folder) },
                                onDelete = { onDeleteFolder(folder.folderId) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                        repeat(columns - rowFolders.size) {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }
            }

            if (files.isNotEmpty()) {
                item {
                    Text(
                        text = stringResource(R.string.files_section),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (filterState.gridMode == GridMode.GRID && !isInTrash) {
                    val fileRows = files.chunked(columns)
                    items(fileRows) { rowFiles ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            rowFiles.forEach { file ->
                                val selected = filterState.selectedFileIds.contains(file.clientFileId)
                                FileGridItem(
                                    file = file,
                                    isSelectionMode = isSelectionMode,
                                    isSelected = selected,
                                    onClick = {
                                        if (isSelectionMode) onToggleFileSelect(file.clientFileId)
                                        else onOpenFilePreview(file.clientFileId)
                                    },
                                    onLongClick = { onToggleFileSelect(file.clientFileId) },
                                    onRename = { renameTargetFile = file },
                                    onEditTags = { tagsTargetFile = file },
                                    onMove = { moveTargetFile = file },
                                    onFavorite = { onToggleFavorite(file) },
                                    onDownload = { onDownloadFile(file.clientFileId) },
                                    onDelete = {
                                        if (preferences.confirmBeforeDelete) {
                                            deleteTargetFile = file
                                        } else {
                                            onDeleteFile(file.clientFileId, DeleteChoice.DEVICE_ONLY)
                                        }
                                    },
                                    onRequestThumbnail = onEnsureThumbnail,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            repeat(columns - rowFiles.size) {
                                Spacer(modifier = Modifier.weight(1f))
                            }
                        }
                    }
                } else {
                    items(files, key = { it.clientFileId }) { file ->
                        val selected = filterState.selectedFileIds.contains(file.clientFileId)
                        FileListRow(
                            file = file,
                            isInTrash = isInTrash,
                            isSelectionMode = isSelectionMode,
                            isSelected = selected,
                            onClick = {
                                if (isSelectionMode) onToggleFileSelect(file.clientFileId)
                                else if (!isInTrash) onOpenFilePreview(file.clientFileId)
                            },
                            onLongClick = { if (!isInTrash) onToggleFileSelect(file.clientFileId) },
                            onRename = { renameTargetFile = file },
                            onEditTags = { tagsTargetFile = file },
                            onMove = { moveTargetFile = file },
                            onFavorite = { onToggleFavorite(file) },
                            onDownload = { onDownloadFile(file.clientFileId) },
                            onRestore = { onRestoreFile(file.clientFileId) },
                            onDelete = {
                                if (preferences.confirmBeforeDelete || isInTrash) {
                                    deleteTargetFile = file
                                } else {
                                    onDeleteFile(file.clientFileId, DeleteChoice.DEVICE_ONLY)
                                }
                            },
                            onRequestThumbnail = onEnsureThumbnail
                        )
                    }
                }
            }
        }

        if (isSelectionMode) {
            Surface(
                shadowElevation = 8.dp,
                color = MaterialTheme.colorScheme.surface,
                shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
                modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth()
            ) {
                Row(
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    modifier = Modifier.padding(vertical = 10.dp)
                ) {
                    TextButton(onClick = { showMoveSelectedDialog = true }) {
                        Icon(Icons.Outlined.DriveFileMove, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(stringResource(R.string.move))
                    }
                    TextButton(onClick = { showDeleteSelectedDialog = true }) {
                        Icon(Icons.Outlined.DeleteOutline, contentDescription = null, tint = Color(0xFFE05252))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(stringResource(R.string.delete), color = Color(0xFFE05252))
                    }
                }
            }
        } else if (!isInTrash) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(20.dp)
            ) {
                FloatingActionButton(
                    onClick = { showUploadPickerMenu = true },
                    shape = CircleShape,
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = Color.White,
                    modifier = Modifier.testTag("files_upload_fab")
                ) {
                    Icon(Icons.Outlined.Add, contentDescription = stringResource(R.string.upload_sheet_title))
                }
                DropdownMenu(
                    expanded = showUploadPickerMenu,
                    onDismissRequest = { showUploadPickerMenu = false }
                ) {
                    DropdownMenuItem(
                        leadingIcon = { Icon(Icons.Outlined.PhotoLibrary, contentDescription = null) },
                        text = { Text(stringResource(R.string.upload_pick_media)) },
                        onClick = {
                            showUploadPickerMenu = false
                            mediaPickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)
                            )
                        }
                    )
                    DropdownMenuItem(
                        leadingIcon = { Icon(Icons.Outlined.UploadFile, contentDescription = null) },
                        text = { Text(stringResource(R.string.upload_pick_documents)) },
                        onClick = {
                            showUploadPickerMenu = false
                            documentPickerLauncher.launch(arrayOf("*/*"))
                        }
                    )
                }
            }
        }
    }

    if (pendingUploadItems.isNotEmpty()) {
        UploadConfirmationSheet(
            items = pendingUploadItems,
            folders = allFolders,
            initialFolderId = filterState.currentFolderId,
            maxUploadFileSizeBytes = preferences.maxUploadFileSizeBytes,
            onStartUpload = onStartUpload,
            onRepickViaSystemFiles = {
                onClearPendingUploads()
                documentPickerLauncher.launch(arrayOf("image/*", "video/*"))
            },
            onDismiss = onClearPendingUploads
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
            onSelectPeer = onSwitchPeer,
            onDismiss = { showPeerSheet = false }
        )
    }

    if (showCreateFolderDialog) {
        CreateFolderDialog(
            onConfirm = { name, color, isVault ->
                onCreateFolder(name, color, isVault)
                showCreateFolderDialog = false
            },
            onDismiss = { showCreateFolderDialog = false }
        )
    }

    renameTargetFile?.let { file ->
        RenameDialog(
            initialName = file.fileName,
            onConfirm = { newName ->
                onRenameFile(file.clientFileId, newName)
                renameTargetFile = null
            },
            onDismiss = { renameTargetFile = null }
        )
    }

    tagsTargetFile?.let { file ->
        EditTagsDialog(
            initialTagsCsv = file.tagsCsv,
            onConfirm = { newTags ->
                onUpdateTags(file.clientFileId, newTags)
                tagsTargetFile = null
            },
            onDismiss = { tagsTargetFile = null }
        )
    }

    renameTargetFolder?.let { folder ->
        RenameDialog(
            initialName = folder.folderName,
            onConfirm = { newName ->
                onRenameFolder(folder.folderId, newName)
                renameTargetFolder = null
            },
            onDismiss = { renameTargetFolder = null }
        )
    }

    moveTargetFile?.let { file ->
        MoveFolderDialog(
            folders = allFolders,
            onConfirm = { targetId ->
                onMoveFile(file.clientFileId, targetId)
                moveTargetFile = null
            },
            onDismiss = { moveTargetFile = null }
        )
    }

    if (showMoveSelectedDialog) {
        MoveFolderDialog(
            folders = allFolders,
            onConfirm = { targetId ->
                onMoveSelectedFiles(targetId)
                showMoveSelectedDialog = false
            },
            onDismiss = { showMoveSelectedDialog = false }
        )
    }

    deleteTargetFile?.let { file ->
        DeleteChoiceDialog(
            targetName = file.fileName,
            isInsideTrash = file.isTrashed,
            onChoice = { choice ->
                onDeleteFile(file.clientFileId, choice)
                deleteTargetFile = null
            }
        )
    }

    if (showDeleteSelectedDialog) {
        DeleteChoiceDialog(
            targetName = stringResource(R.string.selected_count, filterState.selectedFileIds.size),
            isInsideTrash = isInTrash,
            onChoice = { choice ->
                onDeleteSelectedFiles(choice)
                showDeleteSelectedDialog = false
            }
        )
    }

    if (showEmptyTrashConfirm) {
        AlertDialog(
            onDismissRequest = { showEmptyTrashConfirm = false },
            title = { Text(stringResource(R.string.trash_empty_action)) },
            text = { Text(stringResource(R.string.trash_permanent_warning)) },
            confirmButton = {
                Button(
                    onClick = {
                        onEmptyTrash()
                        showEmptyTrashConfirm = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = NexoColors.ErrorRed)
                ) { Text(stringResource(R.string.trash_delete_permanently)) }
            },
            dismissButton = {
                TextButton(onClick = { showEmptyTrashConfirm = false }) { Text(stringResource(R.string.cancel)) }
            }
        )
    }
}

@Composable
private fun SmartFilterChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(label) },
        shape = CircleShape
    )
}

@Composable
private fun FolderGridCard(
    folder: FolderEntity,
    itemCount: Int,
    onClick: () -> Unit,
    onRename: () -> Unit,
    onToggleVault: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier
) {
    var menuOpen by remember { mutableStateOf(false) }
    val folderTint = folderColorForKey(folder.colorKey)
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(68.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(folderTint.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Outlined.Folder,
                    contentDescription = folder.folderName,
                    tint = folderTint,
                    modifier = Modifier.size(38.dp)
                )
                if (folder.isVault) {
                    Icon(
                        imageVector = Icons.Outlined.Lock,
                        contentDescription = stringResource(R.string.vault_badge),
                        tint = folderTint,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(6.dp)
                            .size(16.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = folder.folderName,
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = stringResource(R.string.folder_item_count, itemCount),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Box {
                    IconButton(onClick = { menuOpen = true }, modifier = Modifier.size(28.dp)) {
                        Icon(Icons.Outlined.MoreVert, contentDescription = null, modifier = Modifier.size(16.dp))
                    }
                    DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.rename)) },
                            onClick = { menuOpen = false; onRename() }
                        )
                        DropdownMenuItem(
                            text = {
                                Text(
                                    stringResource(if (folder.isVault) R.string.vault_unlock_folder else R.string.vault_lock_folder)
                                )
                            },
                            onClick = { menuOpen = false; onToggleVault() }
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.delete)) },
                            onClick = { menuOpen = false; onDelete() }
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FileGridItem(
    file: FileEntity,
    isSelectionMode: Boolean,
    isSelected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onRename: () -> Unit,
    onEditTags: () -> Unit,
    onMove: () -> Unit,
    onFavorite: () -> Unit,
    onDownload: () -> Unit,
    onDelete: () -> Unit,
    onRequestThumbnail: (FileEntity) -> Unit,
    modifier: Modifier = Modifier
) {
    var menuOpen by remember { mutableStateOf(false) }
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
    ) {
        FileThumbnailBox(
            file = file,
            isSelectionMode = isSelectionMode,
            isSelected = isSelected,
            onRequestThumbnail = onRequestThumbnail,
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
        )
        Spacer(modifier = Modifier.height(6.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = file.fileName,
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Medium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = Formatters.formatBytes(file.fileSize),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Box {
                IconButton(onClick = { menuOpen = true }, modifier = Modifier.size(26.dp)) {
                    Icon(Icons.Outlined.MoreVert, contentDescription = null, modifier = Modifier.size(16.dp))
                }
                FileContextMenu(
                    expanded = menuOpen,
                    isInTrash = false,
                    isFavorite = file.isFavorite,
                    onDismiss = { menuOpen = false },
                    onDownload = onDownload,
                    onFavorite = onFavorite,
                    onRename = onRename,
                    onEditTags = onEditTags,
                    onMove = onMove,
                    onRestore = {},
                    onDelete = onDelete
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FileListRow(
    file: FileEntity,
    isInTrash: Boolean,
    isSelectionMode: Boolean,
    isSelected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onRename: () -> Unit,
    onEditTags: () -> Unit,
    onMove: () -> Unit,
    onFavorite: () -> Unit,
    onDownload: () -> Unit,
    onRestore: () -> Unit,
    onDelete: () -> Unit,
    onRequestThumbnail: (FileEntity) -> Unit
) {
    var menuOpen by remember { mutableStateOf(false) }
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(10.dp)
        ) {
            FileThumbnailBox(
                file = file,
                isSelectionMode = isSelectionMode,
                isSelected = isSelected,
                onRequestThumbnail = onRequestThumbnail,
                modifier = Modifier.size(52.dp)
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = file.fileName,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                val tagSuffix = if (file.tagsCsv.isNotBlank()) " • #${file.tagsCsv}" else ""
                Text(
                    text = "${Formatters.formatBytes(file.fileSize)} • ${Formatters.formatRelativeTime(file.uploadedAt)}$tagSuffix",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (isInTrash) {
                IconButton(onClick = onRestore) {
                    Icon(
                        imageVector = Icons.Outlined.RestoreFromTrash,
                        contentDescription = stringResource(R.string.trash_restore),
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }
            Box {
                IconButton(onClick = { menuOpen = true }) {
                    Icon(Icons.Outlined.MoreVert, contentDescription = null)
                }
                FileContextMenu(
                    expanded = menuOpen,
                    isInTrash = isInTrash,
                    isFavorite = file.isFavorite,
                    onDismiss = { menuOpen = false },
                    onDownload = onDownload,
                    onFavorite = onFavorite,
                    onRename = onRename,
                    onEditTags = onEditTags,
                    onMove = onMove,
                    onRestore = onRestore,
                    onDelete = onDelete
                )
            }
        }
    }
}

@Composable
private fun FileContextMenu(
    expanded: Boolean,
    isInTrash: Boolean,
    isFavorite: Boolean,
    onDismiss: () -> Unit,
    onDownload: () -> Unit,
    onFavorite: () -> Unit,
    onRename: () -> Unit,
    onEditTags: () -> Unit,
    onMove: () -> Unit,
    onRestore: () -> Unit,
    onDelete: () -> Unit
) {
    DropdownMenu(expanded = expanded, onDismissRequest = onDismiss) {
        if (isInTrash) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.trash_restore)) },
                onClick = { onDismiss(); onRestore() }
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.trash_delete_permanently), color = Color(0xFFE05252)) },
                onClick = { onDismiss(); onDelete() }
            )
        } else {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.preview_download)) },
                onClick = { onDismiss(); onDownload() }
            )
            DropdownMenuItem(
                text = { Text(stringResource(if (isFavorite) R.string.unfavorite else R.string.favorite)) },
                onClick = { onDismiss(); onFavorite() }
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.rename)) },
                onClick = { onDismiss(); onRename() }
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.edit_tags_title)) },
                onClick = { onDismiss(); onEditTags() }
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.move)) },
                onClick = { onDismiss(); onMove() }
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.delete), color = Color(0xFFE05252)) },
                onClick = { onDismiss(); onDelete() }
            )
        }
    }
}

@Composable
private fun categoryLabel(category: MediaCategory?): String = when (category) {
    null -> stringResource(R.string.cat_all)
    MediaCategory.PHOTO -> stringResource(R.string.cat_photos)
    MediaCategory.VIDEO -> stringResource(R.string.cat_videos)
    MediaCategory.DOCUMENT -> stringResource(R.string.cat_documents)
    MediaCategory.AUDIO -> stringResource(R.string.cat_audio)
    MediaCategory.ARCHIVE, MediaCategory.OTHER -> stringResource(R.string.cat_archives)
}

@Composable
private fun sortLabel(sort: SortOption): String = when (sort) {
    SortOption.NEWEST -> stringResource(R.string.sort_newest)
    SortOption.OLDEST -> stringResource(R.string.sort_oldest)
    SortOption.NAME_ASC -> stringResource(R.string.sort_name)
    SortOption.SIZE_DESC -> stringResource(R.string.sort_size)
}
