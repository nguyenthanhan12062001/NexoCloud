package com.nexo.cloud.an.ui.viewmodel

import android.app.Application
import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.nexo.cloud.an.NexoCloudApp
import com.nexo.cloud.an.core.data.local.ActivityEntity
import com.nexo.cloud.an.core.data.local.FileEntity
import com.nexo.cloud.an.core.data.local.FolderEntity
import com.nexo.cloud.an.core.data.local.TransferTaskEntity
import com.nexo.cloud.an.core.data.preferences.AppPreferences
import com.nexo.cloud.an.core.model.DeleteChoice
import com.nexo.cloud.an.core.model.GridMode
import com.nexo.cloud.an.core.model.GridSizeSetting
import com.nexo.cloud.an.core.model.LinkStatus
import com.nexo.cloud.an.core.model.MediaCategory
import com.nexo.cloud.an.core.model.SortOption
import com.nexo.cloud.an.core.model.StoragePeer
import com.nexo.cloud.an.core.model.TelegramAuthState
import com.nexo.cloud.an.core.model.ThemeMode
import com.nexo.cloud.an.core.transfer.TransferUserNotice
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class PendingUploadItem(
    val uri: Uri,
    val fileName: String,
    val sizeBytes: Long
)

data class FilesFilterState(
    val searchQuery: String = "",
    val selectedCategory: MediaCategory? = null,
    val sortOption: SortOption = SortOption.NEWEST,
    val gridMode: GridMode = GridMode.GRID,
    val currentFolderId: String? = null,
    val selectedFileIds: Set<String> = emptySet()
)

class MainViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as NexoCloudApp
    private val repository = app.repository
    private val gateway = app.telegramGateway
    private val syncEngine = app.syncEngine
    private val transferManager = app.transferManager
    private val backupManager = app.backupManager
    private val settingsStore = app.settingsStore

    val preferences: StateFlow<AppPreferences> = repository.preferences
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), AppPreferences())

    val authState: StateFlow<TelegramAuthState> = gateway.authState
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), TelegramAuthState.Uninitialized)

    val availablePeers: StateFlow<List<StoragePeer>> = gateway.availablePeers
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val isSyncing: StateFlow<Boolean> = syncEngine.isSyncing
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    val allFiles: StateFlow<List<FileEntity>> = repository.activePeerFiles
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val recentFiles: StateFlow<List<FileEntity>> = repository.activePeerRecentFiles
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val folders: StateFlow<List<FolderEntity>> = repository.activePeerFolders
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val totalBytes: StateFlow<Long> = repository.activePeerTotalBytes
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0L)

    val totalCount: StateFlow<Int> = repository.activePeerTotalCount
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    val recentActivities: StateFlow<List<ActivityEntity>> = repository.activePeerActivities
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val transfers: StateFlow<List<TransferTaskEntity>> = repository.allTransfers
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _filesFilter = MutableStateFlow(FilesFilterState())
    val filesFilter: StateFlow<FilesFilterState> = _filesFilter.asStateFlow()

    val filteredFolders: StateFlow<List<FolderEntity>> = combine(folders, _filesFilter) { list, filter ->
        if (filter.searchQuery.isNotBlank() || filter.selectedCategory != null) {
            emptyList()
        } else {
            list.filter { it.parentFolderId == filter.currentFolderId }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val filteredFiles: StateFlow<List<FileEntity>> = combine(allFiles, _filesFilter) { list, filter ->
        val query = filter.searchQuery.trim().lowercase()
        list.filter { file ->
            val matchesQuery = query.isEmpty() ||
                file.fileName.lowercase().contains(query) ||
                file.tagsCsv.lowercase().contains(query)
            val matchesCategory = filter.selectedCategory == null || file.category == filter.selectedCategory
            val matchesFolder = if (query.isNotEmpty() || filter.selectedCategory != null) {
                true
            } else {
                file.folderId == filter.currentFolderId
            }
            matchesQuery && matchesCategory && matchesFolder
        }.let { filtered ->
            when (filter.sortOption) {
                SortOption.NEWEST -> filtered.sortedByDescending { it.uploadedAt }
                SortOption.OLDEST -> filtered.sortedBy { it.uploadedAt }
                SortOption.NAME_ASC -> filtered.sortedBy { it.fileName.lowercase() }
                SortOption.SIZE_DESC -> filtered.sortedByDescending { it.fileSize }
            }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _pendingUploadItems = MutableStateFlow<List<PendingUploadItem>>(emptyList())
    val pendingUploadItems: StateFlow<List<PendingUploadItem>> = _pendingUploadItems.asStateFlow()

    private val _cacheSizeBytes = MutableStateFlow(0L)
    val cacheSizeBytes: StateFlow<Long> = _cacheSizeBytes.asStateFlow()

    private val _uiMessages = MutableSharedFlow<String>(extraBufferCapacity = 16)
    val uiMessages = _uiMessages.asSharedFlow()

    private val _authError = MutableStateFlow<String?>(null)
    val authError: StateFlow<String?> = _authError.asStateFlow()

    private val _isAuthLoading = MutableStateFlow(false)
    val isAuthLoading: StateFlow<Boolean> = _isAuthLoading.asStateFlow()

    init {
        refreshCacheSize()
        viewModelScope.launch {
            transferManager.notices.collect { notice ->
                when (notice) {
                    is TransferUserNotice.SourceDeleteRequiresPermission -> {
                        _uiMessages.emit("Cloud upload succeeded, but OS prevented deleting ${notice.fileName}")
                    }
                    is TransferUserNotice.Info -> _uiMessages.emit(notice.message)
                }
            }
        }
    }

    fun setSearchQuery(query: String) {
        _filesFilter.value = _filesFilter.value.copy(searchQuery = query)
    }

    fun setCategoryFilter(category: MediaCategory?) {
        _filesFilter.value = _filesFilter.value.copy(selectedCategory = category)
    }

    fun setSortOption(sort: SortOption) {
        _filesFilter.value = _filesFilter.value.copy(sortOption = sort)
    }

    fun toggleGridMode() {
        val next = if (_filesFilter.value.gridMode == GridMode.GRID) GridMode.LIST else GridMode.GRID
        _filesFilter.value = _filesFilter.value.copy(gridMode = next)
    }

    fun openFolder(folderId: String?) {
        _filesFilter.value = _filesFilter.value.copy(currentFolderId = folderId, selectedFileIds = emptySet())
    }

    fun toggleFileSelection(clientFileId: String) {
        val current = _filesFilter.value.selectedFileIds
        val updated = if (current.contains(clientFileId)) current - clientFileId else current + clientFileId
        _filesFilter.value = _filesFilter.value.copy(selectedFileIds = updated)
    }

    fun clearFileSelection() {
        _filesFilter.value = _filesFilter.value.copy(selectedFileIds = emptySet())
    }

    fun switchPeer(peer: StoragePeer) {
        viewModelScope.launch {
            _filesFilter.value = FilesFilterState(gridMode = _filesFilter.value.gridMode)
            repository.switchActivePeer(peer)
        }
    }

    fun syncCurrentPeer(fullRescan: Boolean = false) {
        viewModelScope.launch {
            val peerId = preferences.value.activePeerId
            if (peerId == 0L) {
                _uiMessages.emit("Connect Telegram in Settings first")
                return@launch
            }
            val res = syncEngine.syncPeer(peerId, fullRescan)
            res.onSuccess { count ->
                _uiMessages.emit("Sync complete ($count new)")
            }.onFailure { err ->
                _uiMessages.emit(err.message ?: "Sync failed")
            }
        }
    }

    fun prepareUploadUris(uris: List<Uri>) {
        if (uris.isEmpty()) return
        val items = uris.map { uri ->
            var name = "file_${System.currentTimeMillis()}"
            var size = 0L
            app.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (nameIdx >= 0) name = cursor.getString(nameIdx) ?: name
                    if (sizeIdx >= 0) size = cursor.getLong(sizeIdx)
                }
            }
            PendingUploadItem(uri, name, size)
        }
        _pendingUploadItems.value = items
    }

    fun clearPendingUploadItems() {
        _pendingUploadItems.value = emptyList()
    }

    fun startUpload(targetFolderId: String?, deleteOriginalAfterUpload: Boolean) {
        val items = _pendingUploadItems.value
        if (items.isEmpty()) return
        viewModelScope.launch {
            val peerId = preferences.value.activePeerId
            if (peerId == 0L || authState.value !is TelegramAuthState.Connected) {
                _uiMessages.emit("Connect Telegram in Settings to upload")
                return@launch
            }
            transferManager.enqueueUploads(
                peerId = peerId,
                uris = items.map { it.uri },
                folderId = targetFolderId,
                deleteOriginalAfterUpload = deleteOriginalAfterUpload
            )
            _pendingUploadItems.value = emptyList()
        }
    }

    fun downloadFile(clientFileId: String, saveToDownloads: Boolean = true) {
        viewModelScope.launch {
            val res = transferManager.enqueueDownload(clientFileId, saveToDownloads)
            if (res.isFailure) {
                _uiMessages.emit(res.exceptionOrNull()?.message ?: "Unable to start download")
            }
        }
    }

    suspend fun ensurePreviewLocalPath(file: FileEntity): Result<String> {
        val existing = file.localFilePath
        if (!existing.isNullOrBlank() && java.io.File(existing).exists()) {
            return Result.success(existing)
        }
        if (file.linkStatus == LinkStatus.MISSING_ON_CLOUD) {
            return Result.failure(IllegalStateException("Source message deleted from Telegram"))
        }
        val remote = gateway.retrieveMessageMedia(file.telegramPeerId, file.telegramMessageId).getOrElse {
            return Result.failure(it)
        }
        val path = gateway.downloadTelegramFile(remote.telegramFileId, priority = 32).getOrElse {
            return Result.failure(it)
        }
        app.database.fileDao().updateLocalFile(file.clientFileId, path, isUserDownloaded = false)
        return Result.success(path)
    }

    fun pauseTransfer(taskId: String) = transferManager.pauseTask(taskId)
    fun resumeOrRetryTransfer(taskId: String) = transferManager.resumeOrRetryTask(taskId)
    fun cancelTransfer(taskId: String) = transferManager.cancelTask(taskId)
    fun clearFinishedTransfers() = viewModelScope.launch { transferManager.clearFinishedTasks() }

    fun createFolder(name: String, colorKey: String = "blue") {
        viewModelScope.launch {
            val peerId = preferences.value.activePeerId
            if (peerId == 0L) {
                _uiMessages.emit("Connect Telegram in Settings first")
                return@launch
            }
            repository.createFolder(peerId, name, _filesFilter.value.currentFolderId, colorKey)
        }
    }

    fun renameFolder(folderId: String, newName: String) {
        viewModelScope.launch { repository.renameFolder(folderId, newName) }
    }

    fun deleteFolder(folderId: String) {
        viewModelScope.launch { repository.deleteFolderOnly(folderId, preferences.value.activePeerId) }
    }

    fun renameFile(clientFileId: String, newName: String) {
        viewModelScope.launch { repository.renameFileClientOnly(clientFileId, newName) }
    }

    fun moveFile(clientFileId: String, folderId: String?) {
        viewModelScope.launch { repository.moveFileClientOnly(clientFileId, folderId) }
    }

    fun moveSelectedFiles(folderId: String?) {
        val ids = _filesFilter.value.selectedFileIds.toList()
        viewModelScope.launch {
            ids.forEach { repository.moveFileClientOnly(it, folderId) }
            clearFileSelection()
        }
    }

    fun toggleFavorite(file: FileEntity) {
        viewModelScope.launch { repository.toggleFavorite(file.clientFileId, file.isFavorite) }
    }

    fun deleteFile(clientFileId: String, choice: DeleteChoice) {
        viewModelScope.launch {
            val res = repository.deleteFile(clientFileId, choice)
            if (res.isFailure) {
                _uiMessages.emit(res.exceptionOrNull()?.message ?: "Delete failed")
            }
        }
    }

    fun deleteSelectedFiles(choice: DeleteChoice) {
        val ids = _filesFilter.value.selectedFileIds.toList()
        viewModelScope.launch {
            ids.forEach { repository.deleteFile(it, choice) }
            clearFileSelection()
        }
    }

    // Telegram Auth inside Settings
    fun submitPhone(phone: String) {
        viewModelScope.launch {
            _isAuthLoading.value = true
            _authError.value = null
            gateway.sendPhoneNumber(phone).onFailure { _authError.value = it.message }
            _isAuthLoading.value = false
        }
    }

    fun submitCode(code: String) {
        viewModelScope.launch {
            _isAuthLoading.value = true
            _authError.value = null
            gateway.checkAuthCode(code).onFailure { _authError.value = it.message }
            _isAuthLoading.value = false
        }
    }

    fun submitPassword(password: String) {
        viewModelScope.launch {
            _isAuthLoading.value = true
            _authError.value = null
            gateway.checkPassword(password).onFailure { _authError.value = it.message }
            _isAuthLoading.value = false
        }
    }

    fun logoutTelegram() {
        viewModelScope.launch {
            _isAuthLoading.value = true
            repository.logoutAndClearClientSession()
            _isAuthLoading.value = false
        }
    }

    // Settings actions
    fun setLanguage(code: String) {
        viewModelScope.launch {
            settingsStore.setLanguageCode(code)
            NexoCloudApp.applyAppLocale(code)
        }
    }

    fun setThemeMode(mode: ThemeMode) = viewModelScope.launch { settingsStore.setThemeMode(mode) }
    fun setGridSize(size: GridSizeSetting) = viewModelScope.launch { settingsStore.setGridSizeSetting(size) }
    fun setBackgroundTransfer(enabled: Boolean) = viewModelScope.launch { settingsStore.setBackgroundTransfer(enabled) }
    fun setNotifications(enabled: Boolean) = viewModelScope.launch { settingsStore.setNotificationsEnabled(enabled) }
    fun setAutoDownload(enabled: Boolean) = viewModelScope.launch { settingsStore.setAutoDownloadPreviews(enabled) }
    fun setConfirmBeforeDelete(enabled: Boolean) = viewModelScope.launch { settingsStore.setConfirmBeforeDelete(enabled) }

    fun clearCache() {
        viewModelScope.launch {
            repository.clearAppCacheOnly()
            refreshCacheSize()
            _uiMessages.emit("Cache cleared")
        }
    }

    fun refreshCacheSize() {
        viewModelScope.launch {
            _cacheSizeBytes.value = repository.calculateCacheSizeBytes()
        }
    }

    fun backupToSavedMessages() {
        viewModelScope.launch {
            backupManager.backupToSavedMessages().onSuccess {
                _uiMessages.emit("Metadata backup saved to Saved Messages")
            }.onFailure {
                _uiMessages.emit(it.message ?: "Backup failed")
            }
        }
    }

    fun restoreFromSavedMessages() {
        viewModelScope.launch {
            backupManager.restoreFromSavedMessages().onSuccess { count ->
                _uiMessages.emit("Restored metadata for $count item(s)")
            }.onFailure {
                _uiMessages.emit(it.message ?: "Restore failed")
            }
        }
    }

    fun exportBackupJson(uri: Uri) {
        viewModelScope.launch {
            backupManager.exportToUri(uri).onSuccess {
                _uiMessages.emit("Exported JSON backup")
            }.onFailure {
                _uiMessages.emit(it.message ?: "Export failed")
            }
        }
    }

    fun importBackupJson(uri: Uri) {
        viewModelScope.launch {
            backupManager.importFromUri(uri).onSuccess { count ->
                _uiMessages.emit("Imported metadata for $count item(s)")
            }.onFailure {
                _uiMessages.emit(it.message ?: "Import failed")
            }
        }
    }

    // Onboarding & Feature Discovery
    fun completeOnboarding() {
        viewModelScope.launch { settingsStore.setOnboardingCompleted(true) }
    }

    fun advanceFeatureDiscovery(currentStep: Int) {
        viewModelScope.launch {
            val next = currentStep + 1
            settingsStore.setFeatureDiscoveryStep(step = next, completed = next >= 4)
        }
    }

    fun dismissFeatureDiscovery() {
        viewModelScope.launch { settingsStore.setFeatureDiscoveryStep(step = 4, completed = true) }
    }

    fun replayTutorial() {
        viewModelScope.launch { settingsStore.replayTutorial() }
    }
}
