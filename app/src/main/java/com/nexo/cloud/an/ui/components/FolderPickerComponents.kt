package com.nexo.cloud.an.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.nexo.cloud.an.R
import com.nexo.cloud.an.core.data.local.FolderEntity
import com.nexo.cloud.an.core.model.MediaCategory
import com.nexo.cloud.an.core.transfer.TransferManager
import com.nexo.cloud.an.ui.theme.MonoFontFamily
import com.nexo.cloud.an.ui.theme.NexoColors
import com.nexo.cloud.an.ui.util.Formatters
import com.nexo.cloud.an.ui.viewmodel.PendingUploadItem

data class TreeFolderNode(
    val folder: FolderEntity,
    val depth: Int,
    val breadcrumbPath: String
)

fun buildFlattenedFolderTree(
    folders: List<FolderEntity>,
    vaultUnlocked: Boolean
): List<TreeFolderNode> {
    val visible = folders.filter { !it.isVault || vaultUnlocked }
    val byId = visible.associateBy { it.folderId }
    val childrenMap = visible.groupBy { folder ->
        val p = folder.parentFolderId
        if (p != null && byId.containsKey(p)) p else null
    }
    val result = mutableListOf<TreeFolderNode>()
    val visited = mutableSetOf<String>()

    fun traverse(parentId: String?, depth: Int, prefixPath: String) {
        val children = childrenMap[parentId].orEmpty()
            .sortedWith(compareBy<FolderEntity> { it.isVault }.thenBy { it.folderName.lowercase() })
        for (folder in children) {
            if (!visited.add(folder.folderId)) continue
            val path = if (prefixPath.isEmpty()) folder.folderName else "$prefixPath › ${folder.folderName}"
            result.add(TreeFolderNode(folder = folder, depth = depth, breadcrumbPath = path))
            traverse(folder.folderId, depth + 1, path)
        }
    }

    traverse(null, 0, "")
    return result
}

fun buildBreadcrumbTrail(
    folders: List<FolderEntity>,
    targetFolderId: String?
): List<FolderEntity> {
    if (targetFolderId.isNullOrBlank()) return emptyList()
    val byId = folders.associateBy { it.folderId }
    val trail = mutableListOf<FolderEntity>()
    val seen = mutableSetOf<String>()
    var cursor: String? = targetFolderId
    while (cursor != null && seen.add(cursor)) {
        val folder = byId[cursor] ?: break
        trail.add(folder)
        cursor = folder.parentFolderId
    }
    return trail.reversed()
}

@Composable
fun TreeFolderPicker(
    folders: List<FolderEntity>,
    selectedFolderId: String?,
    vaultUnlocked: Boolean,
    recentFolderIds: List<String> = emptyList(),
    onSelectFolder: (String?) -> Unit,
    onCreateFolder: ((name: String, parentFolderId: String?, colorKey: String, isVault: Boolean, onCreated: (String) -> Unit) -> Unit)? = null,
    modifier: Modifier = Modifier,
    showSearch: Boolean = true,
    maxListHeightDp: Int = 220
) {
    var searchQuery by remember { mutableStateOf("") }
    var showCreateDialog by remember { mutableStateOf(false) }

    val treeNodes = remember(folders, vaultUnlocked) {
        buildFlattenedFolderTree(folders, vaultUnlocked)
    }
    val nodeById = remember(treeNodes) { treeNodes.associateBy { it.folder.folderId } }
    val recentNodes = remember(recentFolderIds, nodeById) {
        recentFolderIds.mapNotNull { nodeById[it] }.take(3)
    }
    val filteredNodes = remember(treeNodes, searchQuery) {
        val q = searchQuery.trim().lowercase()
        if (q.isEmpty()) treeNodes else treeNodes.filter { it.breadcrumbPath.lowercase().contains(q) }
    }
    val selectedTrail = remember(folders, selectedFolderId) {
        buildBreadcrumbTrail(folders, selectedFolderId)
    }

    Column(modifier = modifier.fillMaxWidth()) {
        // Current selection breadcrumb + inline Create Folder button
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 6.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .weight(1f)
                    .horizontalScroll(rememberScrollState())
            ) {
                Icon(
                    imageVector = Icons.Outlined.AccountTree,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = if (selectedTrail.isEmpty()) {
                        stringResource(R.string.upload_root_folder)
                    } else {
                        "${stringResource(R.string.breadcrumb_root)} › " +
                            selectedTrail.joinToString(" › ") { it.folderName }
                    },
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1
                )
            }
            if (onCreateFolder != null) {
                TextButton(
                    onClick = { showCreateDialog = true },
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                    modifier = Modifier.testTag("tree_picker_new_folder_button")
                ) {
                    Icon(Icons.Outlined.CreateNewFolder, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(stringResource(R.string.new_folder), fontSize = 12.sp)
                }
            }
        }

        if (showSearch && treeNodes.size >= 4) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text(stringResource(R.string.folder_search_hint), fontSize = 13.sp) },
                leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp)
                    .testTag("tree_picker_search")
            )
        }

        if (recentNodes.isNotEmpty() && searchQuery.isBlank()) {
            Text(
                text = stringResource(R.string.recent_folders_label),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(bottom = 4.dp)
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(bottom = 8.dp)
            ) {
                recentNodes.forEach { node ->
                    val isSelected = selectedFolderId == node.folder.folderId
                    FilterChip(
                        selected = isSelected,
                        onClick = { onSelectFolder(node.folder.folderId) },
                        label = { Text(node.folder.folderName, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        leadingIcon = {
                            Icon(
                                imageVector = if (node.folder.isVault) Icons.Outlined.Lock else Icons.Outlined.History,
                                contentDescription = null,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    )
                }
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = maxListHeightDp.dp)
                .verticalScroll(rememberScrollState())
        ) {
            FolderTreePickRow(
                label = stringResource(R.string.upload_root_folder),
                depth = 0,
                color = MaterialTheme.colorScheme.primary,
                isVault = false,
                selected = selectedFolderId == null,
                onClick = { onSelectFolder(null) }
            )
            filteredNodes.forEach { node ->
                key(node.folder.folderId) {
                    FolderTreePickRow(
                        label = if (searchQuery.isBlank()) node.folder.folderName else node.breadcrumbPath,
                        depth = if (searchQuery.isBlank()) node.depth + 1 else 0,
                        color = folderColorForKey(node.folder.colorKey),
                        isVault = node.folder.isVault,
                        selected = selectedFolderId == node.folder.folderId,
                        onClick = { onSelectFolder(node.folder.folderId) }
                    )
                }
            }
        }
    }

    if (showCreateDialog && onCreateFolder != null) {
        CreateFolderDialog(
            onConfirm = { name, colorKey, isVault ->
                onCreateFolder(name, selectedFolderId, colorKey, isVault) { newFolderId ->
                    onSelectFolder(newFolderId)
                }
                showCreateDialog = false
            },
            onDismiss = { showCreateDialog = false }
        )
    }
}

@Composable
private fun FolderTreePickRow(
    label: String,
    depth: Int,
    color: Color,
    isVault: Boolean,
    selected: Boolean,
    onClick: () -> Unit
) {
    val startIndent = (depth.coerceAtMost(4) * 16).dp
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = startIndent)
            .clip(RoundedCornerShape(10.dp))
            .background(if (selected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp)
    ) {
        if (depth > 0) {
            Icon(
                imageVector = Icons.Outlined.SubdirectoryArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
        }
        Icon(
            imageVector = if (isVault) Icons.Outlined.Lock else Icons.Outlined.Folder,
            contentDescription = null,
            tint = color,
            modifier = Modifier.size(18.dp)
        )
        Spacer(modifier = Modifier.width(10.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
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
fun FolderPickerDialog(
    title: String,
    folders: List<FolderEntity>,
    initialFolderId: String?,
    vaultUnlocked: Boolean,
    recentFolderIds: List<String> = emptyList(),
    onCreateFolder: ((name: String, parentFolderId: String?, colorKey: String, isVault: Boolean, onCreated: (String) -> Unit) -> Unit)? = null,
    onConfirm: (String?) -> Unit,
    onDismiss: () -> Unit
) {
    var selectedFolderId by remember(initialFolderId) { mutableStateOf(initialFolderId) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            TreeFolderPicker(
                folders = folders,
                selectedFolderId = selectedFolderId,
                vaultUnlocked = vaultUnlocked,
                recentFolderIds = recentFolderIds,
                onSelectFolder = { selectedFolderId = it },
                onCreateFolder = onCreateFolder
            )
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(selectedFolderId) },
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.testTag("folder_picker_confirm_button")
            ) {
                Text(stringResource(R.string.save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
        }
    )
}

@Composable
fun MoveFolderDialog(
    folders: List<FolderEntity>,
    vaultUnlocked: Boolean = false,
    recentFolderIds: List<String> = emptyList(),
    onCreateFolder: ((name: String, parentFolderId: String?, colorKey: String, isVault: Boolean, onCreated: (String) -> Unit) -> Unit)? = null,
    onConfirm: (String?) -> Unit,
    onDismiss: () -> Unit
) {
    var selectedFolderId by remember { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.move)) },
        text = {
            TreeFolderPicker(
                folders = folders,
                selectedFolderId = selectedFolderId,
                vaultUnlocked = vaultUnlocked,
                recentFolderIds = recentFolderIds,
                onSelectFolder = { selectedFolderId = it },
                onCreateFolder = onCreateFolder
            )
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(selectedFolderId) },
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.testTag("move_folder_confirm_button")
            ) {
                Text(stringResource(R.string.move))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun UploadConfirmationSheet(
    items: List<PendingUploadItem>,
    folders: List<FolderEntity>,
    initialFolderId: String?,
    vaultUnlocked: Boolean = false,
    recentFolderIds: List<String> = emptyList(),
    preserveOriginalPhotoQuality: Boolean = true,
    maxUploadFileSizeBytes: Long,
    onCreateFolder: ((name: String, parentFolderId: String?, colorKey: String, isVault: Boolean, onCreated: (String) -> Unit) -> Unit)? = null,
    onStartUpload: (
        targetFolderId: String?,
        deleteOriginalAfterUpload: Boolean,
        skipDuplicates: Boolean,
        selectedCategories: Set<MediaCategory>?
    ) -> Unit,
    onRepickViaSystemFiles: (() -> Unit)? = null,
    onDismiss: () -> Unit
) {
    var selectedFolderId by remember(initialFolderId) { mutableStateOf(initialFolderId) }
    var deleteOriginal by remember { mutableStateOf(false) }

    val presentCategories = remember(items) {
        MediaCategory.entries.filter { cat -> items.any { it.category == cat } }
    }
    var selectedCategories by remember(items) { mutableStateOf<Set<MediaCategory>>(emptySet()) }
    val filteredItems = remember(items, selectedCategories) {
        if (selectedCategories.isEmpty()) items else items.filter { it.category in selectedCategories }
    }

    val duplicateCount = filteredItems.count { it.isDuplicate }
    val oversizedCount = filteredItems.count { it.exceedsSizeLimit }
    val hasReadOnlyPhotoPickerItems = remember(filteredItems) {
        filteredItems.any { TransferManager.isReadOnlyPhotoPickerUri(it.uri) }
    }
    val validCount = filteredItems.size - oversizedCount
    var skipDuplicates by remember(duplicateCount) { mutableStateOf(duplicateCount > 0) }
    val totalSize = filteredItems.filter { !it.exceedsSizeLimit }.sumOf { it.sizeBytes }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp),
            contentPadding = PaddingValues(top = 4.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                Text(stringResource(R.string.upload_sheet_title), style = MaterialTheme.typography.titleLarge)
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = stringResource(R.string.upload_selected_summary, validCount, Formatters.formatBytes(totalSize)),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (presentCategories.size > 1) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = stringResource(R.string.upload_filter_types_label),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            FilterChip(
                                selected = selectedCategories.isEmpty(),
                                onClick = { selectedCategories = emptySet() },
                                label = { Text("${stringResource(R.string.cat_all)} (${items.size})") },
                                shape = CircleShape,
                                modifier = Modifier.testTag("upload_filter_cat_all")
                            )
                            presentCategories.forEach { cat ->
                                val count = items.count { it.category == cat }
                                val isSelected = cat in selectedCategories
                                FilterChip(
                                    selected = isSelected,
                                    onClick = {
                                        selectedCategories = if (isSelected) {
                                            selectedCategories - cat
                                        } else {
                                            selectedCategories + cat
                                        }
                                    },
                                    label = { Text("${uploadCategoryLabel(cat)} ($count)") },
                                    shape = CircleShape,
                                    modifier = Modifier.testTag("upload_filter_cat_${cat.name.lowercase()}")
                                )
                            }
                        }
                    }
                }
            }

            // Compact preview list of selected files
            if (filteredItems.isNotEmpty()) {
                item {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.padding(10.dp)
                        ) {
                            filteredItems.take(4).forEach { uploadItem ->
                                UploadItemPreviewRow(uploadItem)
                            }
                            if (filteredItems.size > 4) {
                                Text(
                                    text = stringResource(R.string.upload_more_items, filteredItems.size - 4),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.padding(start = 4.dp)
                                )
                            }
                        }
                    }
                }
            }

            if (oversizedCount > 0) {
                item {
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
            }

            if (duplicateCount > 0) {
                item {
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
            }

            item {
                Text(
                    text = stringResource(R.string.upload_target_folder),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(4.dp))
                TreeFolderPicker(
                    folders = folders,
                    selectedFolderId = selectedFolderId,
                    vaultUnlocked = vaultUnlocked,
                    recentFolderIds = recentFolderIds,
                    onSelectFolder = { selectedFolderId = it },
                    onCreateFolder = onCreateFolder,
                    maxListHeightDp = 175
                )
            }

            item {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.HighQuality,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = stringResource(
                                if (preserveOriginalPhotoQuality) R.string.upload_photo_quality_original
                                else R.string.upload_photo_quality_compressed
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }

            item {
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
            }

            item {
                Button(
                    onClick = {
                        onStartUpload(
                            selectedFolderId,
                            deleteOriginal,
                            skipDuplicates,
                            selectedCategories.takeIf { it.isNotEmpty() }
                        )
                    },
                    enabled = validCount > 0,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("start_upload_button")
                ) {
                    Text(stringResource(R.string.start_upload), fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
private fun uploadCategoryLabel(category: MediaCategory): String = when (category) {
    MediaCategory.PHOTO -> stringResource(R.string.cat_photos)
    MediaCategory.VIDEO -> stringResource(R.string.cat_videos)
    MediaCategory.DOCUMENT -> stringResource(R.string.cat_documents)
    MediaCategory.AUDIO -> stringResource(R.string.cat_audio)
    MediaCategory.ARCHIVE -> stringResource(R.string.cat_archives)
    MediaCategory.OTHER -> stringResource(R.string.cat_other)
}

@Composable
private fun UploadItemPreviewRow(item: PendingUploadItem) {
    val isImage = item.mimeType?.startsWith("image/") == true ||
        item.fileName.endsWith(".jpg", true) || item.fileName.endsWith(".png", true) ||
        item.fileName.endsWith(".webp", true)
    val isVideo = item.mimeType?.startsWith("video/") == true || item.fileName.endsWith(".mp4", true)

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth()
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(MaterialTheme.colorScheme.surface),
            contentAlignment = Alignment.Center
        ) {
            if (isImage) {
                AsyncImage(
                    model = item.uri,
                    contentDescription = item.fileName,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Icon(
                    imageVector = if (isVideo) Icons.Outlined.PlayCircle else Icons.Outlined.Description,
                    contentDescription = item.fileName,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
        Spacer(modifier = Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = item.fileName,
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = Formatters.formatBytes(item.sizeBytes),
                style = MaterialTheme.typography.labelSmall,
                fontFamily = MonoFontFamily,
                color = if (item.exceedsSizeLimit) NexoColors.ErrorRed else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (item.isDuplicate) {
            Text(
                text = stringResource(R.string.upload_item_duplicate_badge),
                style = MaterialTheme.typography.labelSmall,
                color = Color(0xFFB54708),
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}
