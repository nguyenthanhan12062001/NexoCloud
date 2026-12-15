package com.nexo.cloud.an.ui.screens

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nexo.cloud.an.R
import com.nexo.cloud.an.core.data.local.FileEntity
import com.nexo.cloud.an.core.data.local.FolderEntity
import com.nexo.cloud.an.core.data.preferences.AppPreferences
import com.nexo.cloud.an.core.model.*
import com.nexo.cloud.an.ui.components.*
import com.nexo.cloud.an.ui.theme.MonoFontFamily
import com.nexo.cloud.an.ui.theme.NexoColors
import com.nexo.cloud.an.ui.util.Formatters
import com.nexo.cloud.an.ui.viewmodel.FilesFilterState
import com.nexo.cloud.an.ui.viewmodel.PendingUploadItem

@OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3Api::class)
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
    onToggleSelectAll: (Set<String>) -> Unit = {},
    onClearSelection: () -> Unit,
    onOpenFilePreview: (String) -> Unit,
    onPrepareUploadUris: (List<Uri>) -> Unit,
    onClearPendingUploads: () -> Unit,
    onStartUpload: (String?, Boolean, Boolean, Set<MediaCategory>?) -> Unit,
    onCreateFolder: (String, String, Boolean) -> Unit,
    onCreateFolderAndReturn: (String, String?, String, Boolean, (String) -> Unit) -> Unit = { n, _, c, v, _ -> onCreateFolder(n, c, v) },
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
    onRestoreSelectedFiles: () -> Unit = {},
    onEmptyTrash: () -> Unit,
    onDeleteFile: (String, DeleteChoice) -> Unit,
    onDeleteSelectedFiles: (DeleteChoice) -> Unit,
    onSyncNow: () -> Unit,
    onFullRescan: () -> Unit = {},
    onEnsureThumbnail: (FileEntity) -> Unit = {},
    isConnected: Boolean = false,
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
    val haptic = LocalHapticFeedback.current
    var showPeerSheet by remember { mutableStateOf(false) }
    var showFilterSheet by remember { mutableStateOf(false) }
    var showCreateFolderDialog by remember { mutableStateOf(false) }
    var showUploadPickerMenu by remember { mutableStateOf(false) }
    var showHeaderOverflow by remember { mutableStateOf(false) }
    var renameTargetFile by remember { mutableStateOf<FileEntity?>(null) }
    var tagsTargetFile by remember { mutableStateOf<FileEntity?>(null) }
    var renameTargetFolder by remember { mutableStateOf<FolderEntity?>(null) }
    var moveTargetFile by remember { mutableStateOf<FileEntity?>(null) }
    var showMoveSelectedDialog by remember { mutableStateOf(false) }
    var deleteTargetFile by remember { mutableStateOf<FileEntity?>(null) }
    var showDeleteSelectedDialog by remember { mutableStateOf(false) }
    var confirmPermanentSingleFile by remember { mutableStateOf<FileEntity?>(null) }
    var confirmPermanentBatch by remember { mutableStateOf(false) }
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

    val activeFilterCount = remember(filterState) {
        var count = 0
        if (filterState.smartFilter != SmartFilter.ALL) count++
        if (filterState.selectedCategory != null) count++
        if (!filterState.selectedTag.isNullOrBlank()) count++
        if (filterState.sortOption != SortOption.NEWEST) count++
        count
    }

    BackHandler(enabled = isSelectionMode || filterState.currentFolderId != null || isInTrash) {
        when {
            isSelectionMode -> onClearSelection()
            isInTrash -> onSmartFilterChange(SmartFilter.ALL)
            currentFolder != null -> onOpenFolder(currentFolder.parentFolderId)
        }
    }

    val visibleFileIds = remember(files) { files.map { it.clientFileId }.toSet() }
    val allVisibleSelected = visibleFileIds.isNotEmpty() && filterState.selectedFileIds.containsAll(visibleFileIds)
    val selectedTotalSize = remember(files, filterState.selectedFileIds) {
        files.filter { it.clientFileId in filterState.selectedFileIds }.sumOf { it.fileSize }
    }
    val breadcrumbTrail = remember(allFolders, filterState.currentFolderId) {
        buildBreadcrumbTrail(allFolders, filterState.currentFolderId)
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        val baseCols = when (preferences.gridSizeSetting) {
            GridSizeSetting.COMPACT -> 4
            GridSizeSetting.LARGE -> 2
            GridSizeSetting.AUTO -> if (maxWidth >= 600.dp) 4 else 3
        }
        val columns = if (maxWidth >= 840.dp && preferences.gridSizeSetting != GridSizeSetting.LARGE) {
            baseCols + 1
        } else {
            baseCols
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = 20.dp,
                end = 20.dp,
                top = 12.dp + WindowInsets.statusBars.asPaddingValues().calculateTopPadding(),
                bottom = 112.dp
            ),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // 1. Clean Top Header
            item {
                if (isSelectionMode) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        IconButton(
                            onClick = onClearSelection,
                            modifier = Modifier.testTag("files_clear_selection_button")
                        ) {
                            Icon(Icons.Outlined.Close, contentDescription = stringResource(R.string.cancel))
                        }
                        Text(
                            text = stringResource(
                                R.string.selected_count_of_total,
                                filterState.selectedFileIds.size,
                                files.size
                            ),
                            style = MaterialTheme.typography.titleLarge,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(
                            onClick = { onToggleSelectAll(visibleFileIds) },
                            modifier = Modifier.testTag("files_select_all_button")
                        ) {
                            Text(
                                text = stringResource(
                                    if (allVisibleSelected) R.string.deselect_all else R.string.select_all
                                ),
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            if (currentFolder != null) {
                                IconButton(
                                    onClick = { onOpenFolder(currentFolder.parentFolderId) },
                                    modifier = Modifier.size(48.dp)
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
                            Box {
                                IconButton(
                                    onClick = { showHeaderOverflow = true },
                                    modifier = Modifier.testTag("files_overflow_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.MoreVert,
                                        contentDescription = stringResource(R.string.preview_more)
                                    )
                                }
                                DropdownMenu(
                                    expanded = showHeaderOverflow,
                                    onDismissRequest = { showHeaderOverflow = false }
                                ) {
                                    if (visibleFileIds.isNotEmpty()) {
                                        DropdownMenuItem(
                                            leadingIcon = { Icon(Icons.Outlined.SelectAll, contentDescription = null) },
                                            text = { Text(stringResource(R.string.select_all)) },
                                            onClick = {
                                                showHeaderOverflow = false
                                                onToggleSelectAll(visibleFileIds)
                                            }
                                        )
                                    }
                                    DropdownMenuItem(
                                        leadingIcon = { Icon(Icons.Outlined.History, contentDescription = null) },
                                        text = { Text(stringResource(R.string.files_full_rescan_action)) },
                                        onClick = {
                                            showHeaderOverflow = false
                                            onFullRescan()
                                        }
                                    )
                                }
                            }
                        }

                        if (breadcrumbTrail.isNotEmpty()) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState())
                            ) {
                                TextButton(
                                    onClick = { onOpenFolder(null) },
                                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp)
                                ) {
                                    Text(stringResource(R.string.breadcrumb_root), style = MaterialTheme.typography.labelMedium)
                                }
                                breadcrumbTrail.forEachIndexed { idx, crumb ->
                                    Icon(
                                        imageVector = Icons.Outlined.ChevronRight,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    val isCurrent = idx == breadcrumbTrail.lastIndex
                                    TextButton(
                                        onClick = { if (!isCurrent) onOpenFolder(crumb.folderId) },
                                        enabled = !isCurrent,
                                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp)
                                    ) {
                                        Text(
                                            text = crumb.folderName,
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium
                                        )
                                    }
                                }
                            }
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            PeerSwitcherPill(
                                peerTitle = preferences.activePeerTitle,
                                peerType = preferences.activePeerType,
                                onClick = { showPeerSheet = true }
                            )
                            Spacer(modifier = Modifier.weight(1f))
                            Text(
                                text = stringResource(R.string.folder_item_count, folders.size + files.size),
                                fontFamily = MonoFontFamily,
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        if (preferences.activePeerType == PeerType.SHARED_GROUP && isConnected) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("files_shared_cloud_actions")
                            ) {
                                AssistChip(
                                    onClick = onInviteActiveSharedPeer,
                                    label = { Text(stringResource(R.string.shared_invite_action)) },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Outlined.PersonAdd,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    },
                                    shape = CircleShape
                                )
                                AssistChip(
                                    onClick = onPublishSharedFolders,
                                    label = { Text(stringResource(R.string.shared_publish_folders_action)) },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Outlined.CloudSync,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    },
                                    shape = CircleShape
                                )
                            }
                        }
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

            // 2. Single Unified Search + Filter + View Mode Row
            item {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    OutlinedTextField(
                        value = filterState.searchQuery,
                        onValueChange = onSearchChange,
                        placeholder = {
                            Text(
                                text = stringResource(R.string.search_library_hint),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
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
                            focusedBorderColor = MaterialTheme.colorScheme.primary,
                            unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("files_search_input")
                    )

                    // Filter Sheet Trigger
                    Surface(
                        onClick = { showFilterSheet = true },
                        shape = RoundedCornerShape(16.dp),
                        color = if (activeFilterCount > 0) {
                            MaterialTheme.colorScheme.primaryContainer
                        } else {
                            MaterialTheme.colorScheme.surface
                        },
                        border = BorderStroke(
                            1.dp,
                            if (activeFilterCount > 0) {
                                MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
                            } else {
                                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)
                            }
                        ),
                        modifier = Modifier
                            .size(54.dp)
                            .testTag("files_filter_sheet_button")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Outlined.Tune,
                                contentDescription = stringResource(R.string.files_filter_sort),
                                tint = if (activeFilterCount > 0) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurface
                                },
                                modifier = Modifier.size(22.dp)
                            )
                            if (activeFilterCount > 0) {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(8.dp)
                                        .size(16.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.primary),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = activeFilterCount.toString(),
                                        color = Color.White,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }

                    // View Toggle Pill
                    Surface(
                        onClick = onToggleGridMode,
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
                        modifier = Modifier
                            .size(54.dp)
                            .testTag("files_view_toggle")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = if (filterState.gridMode == GridMode.GRID) {
                                    Icons.AutoMirrored.Outlined.ViewList
                                } else {
                                    Icons.Outlined.GridView
                                },
                                contentDescription = if (filterState.gridMode == GridMode.GRID) "List" else "Grid",
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                }
            }

            // 3. Single Compact Active Filter Strip (Only shown when filters are applied)
            if (activeFilterCount > 0) {
                item {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                    ) {
                        if (filterState.smartFilter != SmartFilter.ALL) {
                            ActiveFilterChip(
                                label = smartFilterLabel(filterState.smartFilter, trashedCount),
                                onClear = { onSmartFilterChange(SmartFilter.ALL) }
                            )
                        }
                        if (filterState.selectedCategory != null) {
                            ActiveFilterChip(
                                label = categoryLabel(filterState.selectedCategory),
                                onClear = { onCategoryChange(null) }
                            )
                        }
                        if (!filterState.selectedTag.isNullOrBlank()) {
                            ActiveFilterChip(
                                label = "#${filterState.selectedTag}",
                                onClear = { onTagFilterChange(filterState.selectedTag) }
                            )
                        }
                        if (filterState.sortOption != SortOption.NEWEST) {
                            ActiveFilterChip(
                                label = sortLabel(filterState.sortOption),
                                onClear = { onSortChange(SortOption.NEWEST) }
                            )
                        }
                        TextButton(
                            onClick = {
                                onSmartFilterChange(SmartFilter.ALL)
                                onCategoryChange(null)
                                filterState.selectedTag?.let(onTagFilterChange)
                                onSortChange(SortOption.NEWEST)
                            },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.files_reset_filters),
                                style = MaterialTheme.typography.labelMedium
                            )
                        }
                    }
                }
            }

            if (isInTrash) {
                item {
                    NexoBentoCard(
                        containerColor = if (isNexoDarkSurface()) {
                            NexoColors.WarningAmber.copy(alpha = 0.14f)
                        } else {
                            NexoColors.PastelDoc
                        },
                        borderColor = NexoColors.WarningAmber.copy(alpha = 0.35f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(14.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.DeleteSweep,
                                contentDescription = null,
                                tint = NexoColors.WarningAmber
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = stringResource(R.string.trash_banner_desc),
                                style = MaterialTheme.typography.bodySmall,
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
                    NexoBentoCard(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(28.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(76.dp)
                                    .clip(RoundedCornerShape(22.dp))
                                    .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = if (isInTrash) Icons.Outlined.DeleteOutline else Icons.Outlined.CloudDone,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(38.dp)
                                )
                            }
                            Spacer(modifier = Modifier.height(14.dp))
                            Text(
                                text = stringResource(if (isInTrash) R.string.trash_empty_title else R.string.empty_library_title),
                                style = MaterialTheme.typography.titleLarge
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = stringResource(if (isInTrash) R.string.trash_empty_desc else R.string.empty_library_desc),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            // 4. Folders Bento Grid
            if (folders.isNotEmpty()) {
                item {
                    Text(
                        text = stringResource(R.string.folders_section),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                }
                val folderCols = if (columns >= 3) 2 else columns
                val folderRows = folders.chunked(folderCols)
                items(folderRows) { rowFolders ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        rowFolders.forEach { folder ->
                            val countInFolder = allFilesForPeer.count { it.folderId == folder.folderId }
                            FolderBentoCard(
                                folder = folder,
                                itemCount = countInFolder,
                                onClick = { onOpenFolder(folder.folderId) },
                                onRename = { renameTargetFolder = folder },
                                onToggleVault = { onToggleFolderVault(folder) },
                                onDelete = { onDeleteFolder(folder.folderId) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                        repeat(folderCols - rowFolders.size) {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }
            }

            // 5. Files Grid or List
            if (files.isNotEmpty()) {
                item {
                    Text(
                        text = stringResource(R.string.files_section),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onBackground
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
                                    onLongClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        onToggleFileSelect(file.clientFileId)
                                    },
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
                            onLongClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                onToggleFileSelect(file.clientFileId)
                            },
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

        // Floating Selection Action Pill
        AnimatedVisibility(
            visible = isSelectionMode,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(horizontal = 20.dp, vertical = 16.dp)
        ) {
            Surface(
                shadowElevation = 10.dp,
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                shape = RoundedCornerShape(24.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    Text(
                        text = stringResource(
                            R.string.selected_summary_size,
                            filterState.selectedFileIds.size,
                            Formatters.formatBytes(selectedTotalSize)
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = MonoFontFamily,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.testTag("files_selection_summary")
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Row(
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        if (isInTrash) {
                            TextButton(
                                onClick = onRestoreSelectedFiles,
                                modifier = Modifier.testTag("files_restore_selected_button")
                            ) {
                                Icon(Icons.Outlined.RestoreFromTrash, contentDescription = null)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(stringResource(R.string.trash_restore))
                            }
                            VerticalDivider(
                                modifier = Modifier.height(22.dp),
                                color = MaterialTheme.colorScheme.outlineVariant
                            )
                            TextButton(onClick = { showDeleteSelectedDialog = true }) {
                                Icon(Icons.Outlined.DeleteForever, contentDescription = null, tint = NexoColors.ErrorRed)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(stringResource(R.string.trash_delete_permanently), color = NexoColors.ErrorRed)
                            }
                        } else {
                            TextButton(onClick = { showMoveSelectedDialog = true }) {
                                Icon(Icons.Outlined.DriveFileMove, contentDescription = null)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(stringResource(R.string.move))
                            }
                            VerticalDivider(
                                modifier = Modifier.height(22.dp),
                                color = MaterialTheme.colorScheme.outlineVariant
                            )
                            TextButton(onClick = { showDeleteSelectedDialog = true }) {
                                Icon(Icons.Outlined.DeleteOutline, contentDescription = null, tint = NexoColors.ErrorRed)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(stringResource(R.string.delete), color = NexoColors.ErrorRed)
                            }
                        }
                    }
                }
            }
        }

        if (!isSelectionMode && !isInTrash) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(20.dp)
            ) {
                FloatingActionButton(
                    onClick = { showUploadPickerMenu = true },
                    shape = RoundedCornerShape(18.dp),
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
                        leadingIcon = { Icon(Icons.Outlined.UploadFile, contentDescription = null) },
                        text = { Text(stringResource(R.string.upload_pick_all_files)) },
                        onClick = {
                            showUploadPickerMenu = false
                            documentPickerLauncher.launch(arrayOf("*/*"))
                        }
                    )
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
                        leadingIcon = { Icon(Icons.Outlined.Image, contentDescription = null) },
                        text = { Text(stringResource(R.string.upload_pick_photos)) },
                        onClick = {
                            showUploadPickerMenu = false
                            mediaPickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        }
                    )
                    DropdownMenuItem(
                        leadingIcon = { Icon(Icons.Outlined.Videocam, contentDescription = null) },
                        text = { Text(stringResource(R.string.upload_pick_videos)) },
                        onClick = {
                            showUploadPickerMenu = false
                            mediaPickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)
                            )
                        }
                    )
                    DropdownMenuItem(
                        leadingIcon = { Icon(Icons.Outlined.Description, contentDescription = null) },
                        text = { Text(stringResource(R.string.upload_pick_docs_audio)) },
                        onClick = {
                            showUploadPickerMenu = false
                            documentPickerLauncher.launch(arrayOf("application/*", "text/*", "audio/*"))
                        }
                    )
                }
            }
        }
    }

    if (showFilterSheet) {
        FilesFilterBottomSheet(
            filterState = filterState,
            trashedCount = trashedCount,
            availableTags = availableTags,
            onSmartFilterChange = onSmartFilterChange,
            onCategoryChange = onCategoryChange,
            onSortChange = onSortChange,
            onTagFilterChange = onTagFilterChange,
            onDismiss = { showFilterSheet = false }
        )
    }

    if (pendingUploadItems.isNotEmpty()) {
        val validCurrentFolderId = filterState.currentFolderId?.takeIf { id ->
            allFolders.any { it.folderId == id }
        }
        val validLastUploadFolderId = preferences.lastUploadFolderId?.takeIf { id ->
            allFolders.any { it.folderId == id }
        }
        UploadConfirmationSheet(
            items = pendingUploadItems,
            folders = allFolders,
            initialFolderId = validCurrentFolderId ?: validLastUploadFolderId,
            vaultUnlocked = vaultUnlocked,
            recentFolderIds = preferences.recentFolderIds,
            preserveOriginalPhotoQuality = preferences.preserveOriginalPhotoQuality,
            maxUploadFileSizeBytes = preferences.maxUploadFileSizeBytes,
            onCreateFolder = onCreateFolderAndReturn,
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
            onCreateSharedCloud = onCreateSharedCloud,
            onJoinSharedCloud = onJoinSharedCloud,
            onRequestInviteLink = onRequestInviteLink,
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
            vaultUnlocked = vaultUnlocked,
            recentFolderIds = preferences.recentFolderIds,
            onCreateFolder = onCreateFolderAndReturn,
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
            vaultUnlocked = vaultUnlocked,
            recentFolderIds = preferences.recentFolderIds,
            onCreateFolder = onCreateFolderAndReturn,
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
                deleteTargetFile = null
                if (choice == DeleteChoice.CLOUD_AND_DEVICE) {
                    confirmPermanentSingleFile = file
                } else {
                    onDeleteFile(file.clientFileId, choice)
                }
            }
        )
    }

    confirmPermanentSingleFile?.let { file ->
        ConfirmPermanentCloudDeleteDialog(
            targetName = file.fileName,
            onConfirm = {
                onDeleteFile(file.clientFileId, DeleteChoice.CLOUD_AND_DEVICE)
                confirmPermanentSingleFile = null
            },
            onDismiss = { confirmPermanentSingleFile = null }
        )
    }

    if (showDeleteSelectedDialog) {
        DeleteChoiceDialog(
            targetName = stringResource(R.string.selected_count, filterState.selectedFileIds.size),
            isInsideTrash = isInTrash,
            onChoice = { choice ->
                showDeleteSelectedDialog = false
                if (choice == DeleteChoice.CLOUD_AND_DEVICE) {
                    confirmPermanentBatch = true
                } else {
                    onDeleteSelectedFiles(choice)
                }
            }
        )
    }

    if (confirmPermanentBatch) {
        ConfirmPermanentCloudDeleteDialog(
            targetName = stringResource(R.string.selected_count, filterState.selectedFileIds.size),
            onConfirm = {
                onDeleteSelectedFiles(DeleteChoice.CLOUD_AND_DEVICE)
                confirmPermanentBatch = false
            },
            onDismiss = { confirmPermanentBatch = false }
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
private fun ActiveFilterChip(
    label: String,
    onClear: () -> Unit
) {
    Surface(
        onClick = onClear,
        shape = CircleShape,
        color = MaterialTheme.colorScheme.primaryContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f))
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary
            )
            Spacer(modifier = Modifier.width(6.dp))
            Icon(
                imageVector = Icons.Outlined.Close,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(14.dp)
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun FilesFilterBottomSheet(
    filterState: FilesFilterState,
    trashedCount: Int,
    availableTags: List<String>,
    onSmartFilterChange: (SmartFilter) -> Unit,
    onCategoryChange: (MediaCategory?) -> Unit,
    onSortChange: (SortOption) -> Unit,
    onTagFilterChange: (String?) -> Unit,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(18.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = stringResource(R.string.files_filter_sort),
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.weight(1f)
                )
                TextButton(
                    onClick = {
                        onSmartFilterChange(SmartFilter.ALL)
                        onCategoryChange(null)
                        filterState.selectedTag?.let(onTagFilterChange)
                        onSortChange(SortOption.NEWEST)
                    }
                ) {
                    Text(stringResource(R.string.files_reset_filters))
                }
            }

            // Smart Views
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = stringResource(R.string.files_filter_smart),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SmartFilter.entries.forEach { sf ->
                        FilterChip(
                            selected = filterState.smartFilter == sf,
                            onClick = { onSmartFilterChange(sf) },
                            label = { Text(smartFilterLabel(sf, trashedCount)) },
                            shape = CircleShape
                        )
                    }
                }
            }

            // File Type
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = stringResource(R.string.files_filter_type),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val cats = listOf<MediaCategory?>(
                        null,
                        MediaCategory.PHOTO,
                        MediaCategory.VIDEO,
                        MediaCategory.DOCUMENT,
                        MediaCategory.AUDIO,
                        MediaCategory.ARCHIVE
                    )
                    cats.forEach { cat ->
                        FilterChip(
                            selected = filterState.selectedCategory == cat,
                            onClick = { onCategoryChange(cat) },
                            label = { Text(categoryLabel(cat)) },
                            shape = CircleShape
                        )
                    }
                }
            }

            // Sort Order
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = stringResource(R.string.files_filter_sort_by),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SortOption.entries.forEach { option ->
                        FilterChip(
                            selected = filterState.sortOption == option,
                            onClick = { onSortChange(option) },
                            label = { Text(sortLabel(option)) },
                            shape = CircleShape
                        )
                    }
                }
            }

            // Tags
            if (availableTags.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = stringResource(R.string.files_filter_tags),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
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

            Button(
                onClick = onDismiss,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
            ) {
                Text(stringResource(R.string.files_apply_filters), fontWeight = FontWeight.SemiBold)
            }
            Spacer(modifier = Modifier.height(14.dp))
        }
    }
}

@Composable
private fun FolderBentoCard(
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
    NexoBentoCard(
        onClick = onClick,
        cornerRadius = 18.dp,
        modifier = modifier
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(folderTint.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Outlined.Folder,
                    contentDescription = folder.folderName,
                    tint = folderTint,
                    modifier = Modifier.size(24.dp)
                )
                if (folder.isVault) {
                    Icon(
                        imageVector = Icons.Outlined.Lock,
                        contentDescription = stringResource(R.string.vault_badge),
                        tint = folderTint,
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(3.dp)
                            .size(12.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = folder.folderName,
                    style = MaterialTheme.typography.titleSmall,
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
            .clip(RoundedCornerShape(16.dp))
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
    ) {
        Box {
            FileThumbnailBox(
                file = file,
                cornerRadius = 16.dp,
                isSelectionMode = isSelectionMode,
                isSelected = isSelected,
                onRequestThumbnail = onRequestThumbnail,
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f)
            )
            if (file.isFavorite && !isSelectionMode) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(6.dp)
                        .size(22.dp)
                        .clip(CircleShape)
                        .background(Color(0xA60F172A)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.Star,
                        contentDescription = stringResource(R.string.favorite),
                        tint = Color(0xFFFFD166),
                        modifier = Modifier.size(13.dp)
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 2.dp)
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = file.fileName,
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = Formatters.formatBytes(file.fileSize),
                    fontFamily = MonoFontFamily,
                    fontSize = 10.sp,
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
    NexoBentoCard(
        cornerRadius = 16.dp,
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
                cornerRadius = 12.dp,
                isSelectionMode = isSelectionMode,
                isSelected = isSelected,
                onRequestThumbnail = onRequestThumbnail,
                modifier = Modifier.size(54.dp)
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = file.fileName,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (file.isFavorite) {
                        Spacer(modifier = Modifier.width(4.dp))
                        Icon(
                            imageVector = Icons.Filled.Star,
                            contentDescription = null,
                            tint = Color(0xFFF59E0B),
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }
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
                text = { Text(stringResource(R.string.trash_delete_permanently), color = NexoColors.ErrorRed) },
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
                text = { Text(stringResource(R.string.delete), color = NexoColors.ErrorRed) },
                onClick = { onDismiss(); onDelete() }
            )
        }
    }
}

@Composable
private fun smartFilterLabel(sf: SmartFilter, trashedCount: Int): String = when (sf) {
    SmartFilter.ALL -> stringResource(R.string.filter_all)
    SmartFilter.FAVORITES -> stringResource(R.string.filter_favorites)
    SmartFilter.LARGE_FILES -> stringResource(R.string.filter_large)
    SmartFilter.UNFILED -> stringResource(R.string.filter_unfiled)
    SmartFilter.OFFLINE_READY -> stringResource(R.string.filter_offline)
    SmartFilter.DUPLICATES -> stringResource(R.string.filter_duplicates)
    SmartFilter.TRASH -> stringResource(R.string.filter_trash_count, trashedCount)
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
