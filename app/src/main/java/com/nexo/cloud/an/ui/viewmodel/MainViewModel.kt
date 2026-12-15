package com.nexo.cloud.an.ui.viewmodel

import android.app.Application
import android.net.Uri
import android.provider.OpenableColumns
import android.webkit.MimeTypeMap
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.nexo.cloud.an.NexoCloudApp
import com.nexo.cloud.an.R
import com.nexo.cloud.an.core.backup.AutoBackupWorker
import com.nexo.cloud.an.core.data.local.ActivityEntity
import com.nexo.cloud.an.core.data.local.FileEntity
import com.nexo.cloud.an.core.data.local.FolderEntity
import com.nexo.cloud.an.core.data.local.TransferTaskEntity
import com.nexo.cloud.an.core.data.preferences.AppPreferences
import com.nexo.cloud.an.core.model.AppUpdateInfo
import com.nexo.cloud.an.core.model.DeleteChoice
import com.nexo.cloud.an.core.model.GridMode
import com.nexo.cloud.an.core.model.GridSizeSetting
import com.nexo.cloud.an.core.model.LinkStatus
import com.nexo.cloud.an.core.model.MediaCategory
import com.nexo.cloud.an.core.model.PeerType
import com.nexo.cloud.an.core.model.SecureScreenMode
import com.nexo.cloud.an.core.model.SmartFilter
import com.nexo.cloud.an.core.model.SortOption
import com.nexo.cloud.an.core.model.StoragePeer
import com.nexo.cloud.an.core.model.TelegramAuthState
import com.nexo.cloud.an.core.model.ThemeMode
import com.nexo.cloud.an.core.security.PinSecurityHelper
import com.nexo.cloud.an.core.telegram.TdLibTelegramGateway
import com.nexo.cloud.an.core.transfer.TransferManager
import com.nexo.cloud.an.core.transfer.TransferUserNotice
import com.nexo.cloud.an.core.update.AppUpdateChecker
import com.nexo.cloud.an.core.update.UpdateDownloadState
import com.nexo.cloud.an.core.util.DeviceStorageHelper
import com.nexo.cloud.an.core.util.DeviceStorageStats
import com.nexo.cloud.an.core.util.HashUtils
import com.nexo.cloud.an.core.util.ThumbnailHelper
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class PendingUploadItem(
    val uri: Uri,
    val fileName: String,
    val sizeBytes: Long,
    val sha256: String? = null,
    val isDuplicate: Boolean = false,
    val exceedsSizeLimit: Boolean = false,
    val mimeType: String? = null,
    val category: MediaCategory = MediaCategory.OTHER
)

data class SharedInviteInfo(
    val peerTitle: String,
    val inviteLink: String
)

data class UndoAction(
    val message: String,
    val revert: suspend () -> Unit
)

data class FilesFilterState(
    val searchQuery: String = "",
    val selectedCategory: MediaCategory? = null,
    val sortOption: SortOption = SortOption.NEWEST,
    val gridMode: GridMode = GridMode.GRID,
    val currentFolderId: String? = null,
    val selectedFileIds: Set<String> = emptySet(),
    val smartFilter: SmartFilter = SmartFilter.ALL,
    val selectedTag: String? = null,
    val showVaultFolders: Boolean = false
)

class MainViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as NexoCloudApp
    private val repository = app.repository
    private val gateway = app.telegramGateway
    private val syncEngine = app.syncEngine
    private val transferManager = app.transferManager
    private val backupManager = app.backupManager
    private val updateChecker = app.updateChecker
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

    val trashedFiles: StateFlow<List<FileEntity>> = repository.activePeerTrashedFiles
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val folders: StateFlow<List<FolderEntity>> = repository.activePeerFolders
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _vaultUnlocked = MutableStateFlow(false)
    val vaultUnlocked: StateFlow<Boolean> = _vaultUnlocked.asStateFlow()

    private val _appLocked = MutableStateFlow(false)
    val appLocked: StateFlow<Boolean> = _appLocked.asStateFlow()

    private val _pinLockoutRemainingSec = MutableStateFlow(0)
    val pinLockoutRemainingSec: StateFlow<Int> = _pinLockoutRemainingSec.asStateFlow()
    private var lockoutTickerJob: Job? = null

    val recentFiles: StateFlow<List<FileEntity>> = combine(
        repository.activePeerRecentFiles,
        folders
    ) { recent, folderList ->
        val vaultIds = folderList.filter { it.isVault }.map { it.folderId }.toSet()
        recent.filter { it.folderId == null || !vaultIds.contains(it.folderId) }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val totalBytes: StateFlow<Long> = repository.activePeerTotalBytes
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0L)

    val totalCount: StateFlow<Int> = repository.activePeerTotalCount
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    val recentActivities: StateFlow<List<ActivityEntity>> = repository.activePeerActivities
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val transfers: StateFlow<List<TransferTaskEntity>> = repository.allTransfers
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val isNetworkAvailable: StateFlow<Boolean> = transferManager.isNetworkAvailable
    val floodWaitUntilMs: StateFlow<Long> = transferManager.floodWaitUntilMs

    private val _filesFilter = MutableStateFlow(FilesFilterState())
    val filesFilter: StateFlow<FilesFilterState> = _filesFilter.asStateFlow()

    val availableTags: StateFlow<List<String>> = combine(allFiles, folders, _vaultUnlocked) { list, folderList, unlocked ->
        val vaultIds = if (unlocked) emptySet() else folderList.filter { it.isVault }.map { it.folderId }.toSet()
        list.asSequence()
            .filter { it.folderId == null || !vaultIds.contains(it.folderId) }
            .flatMap { it.tagsCsv.split(",").asSequence() }
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinctBy { it.lowercase() }
            .sorted()
            .toList()
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val filteredFolders: StateFlow<List<FolderEntity>> = combine(
        folders,
        _filesFilter,
        _vaultUnlocked
    ) { list, filter, unlocked ->
        if (filter.searchQuery.isNotBlank() ||
            filter.selectedCategory != null ||
            filter.smartFilter != SmartFilter.ALL ||
            filter.selectedTag != null
        ) {
            emptyList()
        } else {
            list.filter { folder ->
                folder.parentFolderId == filter.currentFolderId &&
                    (!folder.isVault || (filter.showVaultFolders && unlocked))
            }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val filteredFiles: StateFlow<List<FileEntity>> = combine(
        allFiles,
        trashedFiles,
        folders,
        _filesFilter,
        _vaultUnlocked
    ) { activeList, trashList, folderList, filter, unlocked ->
        val query = filter.searchQuery.trim().lowercase()
        val vaultIds = folderList.filter { it.isVault }.map { it.folderId }.toSet()
        val showVault = filter.showVaultFolders && unlocked

        if (filter.smartFilter == SmartFilter.TRASH) {
            return@combine trashList.filter { file ->
                val matchesQuery = query.isEmpty() ||
                    file.fileName.lowercase().contains(query) ||
                    file.tagsCsv.lowercase().contains(query)
                val matchesCategory = filter.selectedCategory == null || file.category == filter.selectedCategory
                matchesQuery && matchesCategory
            }
        }

        // Identify duplicate hashes and duplicate (name + size) pairs within active peer library
        val shaCounts = activeList.mapNotNull { it.sha256 }.groupingBy { it }.eachCount()
        val nameSizeCounts = activeList.groupingBy { "${it.originalFileName.lowercase()}:${it.fileSize}" }.eachCount()

        activeList.filter { file ->
            val inVault = file.folderId != null && vaultIds.contains(file.folderId)
            if (inVault && !showVault) return@filter false

            val matchesQuery = query.isEmpty() ||
                file.fileName.lowercase().contains(query) ||
                file.tagsCsv.lowercase().contains(query)
            val matchesCategory = filter.selectedCategory == null || file.category == filter.selectedCategory

            val matchesTag = filter.selectedTag == null || file.tagsCsv
                .split(",")
                .any { it.trim().equals(filter.selectedTag, ignoreCase = true) }

            val matchesSmart = when (filter.smartFilter) {
                SmartFilter.ALL -> true
                SmartFilter.FAVORITES -> file.isFavorite
                SmartFilter.LARGE_FILES -> file.fileSize >= 10L * 1024L * 1024L
                SmartFilter.UNFILED -> file.folderId == null
                SmartFilter.OFFLINE_READY -> file.isUserDownloaded && file.localFilePath != null
                SmartFilter.DUPLICATES -> {
                    val bySha = file.sha256 != null && (shaCounts[file.sha256] ?: 0) > 1
                    val byMeta = (nameSizeCounts["${file.originalFileName.lowercase()}:${file.fileSize}"] ?: 0) > 1
                    bySha || byMeta
                }
                SmartFilter.TRASH -> false
            }

            val bypassFolderScope = query.isNotEmpty() ||
                filter.selectedCategory != null ||
                filter.selectedTag != null ||
                filter.smartFilter != SmartFilter.ALL
            val matchesFolder = if (bypassFolderScope) true else file.folderId == filter.currentFolderId

            matchesQuery && matchesCategory && matchesTag && matchesSmart && matchesFolder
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

    private val _deviceStorage = MutableStateFlow(DeviceStorageStats())
    val deviceStorage: StateFlow<DeviceStorageStats> = _deviceStorage.asStateFlow()

    private val _uiMessages = MutableSharedFlow<String>(extraBufferCapacity = 16)
    val uiMessages = _uiMessages.asSharedFlow()

    private val _undoEvents = MutableSharedFlow<UndoAction>(extraBufferCapacity = 8)
    val undoEvents = _undoEvents.asSharedFlow()

    private val _pendingSourceDeletes = MutableSharedFlow<TransferUserNotice.SourceDeleteRequiresPermission>(extraBufferCapacity = 32)
    val pendingSourceDeletes = _pendingSourceDeletes.asSharedFlow()

    private val _authError = MutableStateFlow<String?>(null)
    val authError: StateFlow<String?> = _authError.asStateFlow()

    private val _isAuthLoading = MutableStateFlow(false)
    val isAuthLoading: StateFlow<Boolean> = _isAuthLoading.asStateFlow()

    private val _updateCheckResult = MutableStateFlow<AppUpdateInfo?>(null)
    val updateCheckResult: StateFlow<AppUpdateInfo?> = _updateCheckResult.asStateFlow()

    private val _availableUpdate = MutableStateFlow<AppUpdateInfo?>(null)
    val availableUpdate: StateFlow<AppUpdateInfo?> = _availableUpdate.asStateFlow()

    private val _isCheckingUpdates = MutableStateFlow(false)
    val isCheckingUpdates: StateFlow<Boolean> = _isCheckingUpdates.asStateFlow()

    private val _updateDownloadState = MutableStateFlow<UpdateDownloadState>(UpdateDownloadState.Idle)
    val updateDownloadState: StateFlow<UpdateDownloadState> = _updateDownloadState.asStateFlow()
    private var updateDownloadJob: Job? = null

    private val _isRefreshingPeers = MutableStateFlow(false)
    val isRefreshingPeers: StateFlow<Boolean> = _isRefreshingPeers.asStateFlow()

    private val _isCreatingChannel = MutableStateFlow(false)
    val isCreatingChannel: StateFlow<Boolean> = _isCreatingChannel.asStateFlow()

    private val _sharedInviteInfo = MutableStateFlow<SharedInviteInfo?>(null)
    val sharedInviteInfo: StateFlow<SharedInviteInfo?> = _sharedInviteInfo.asStateFlow()

    private val thumbnailAttempted = ConcurrentHashMap.newKeySet<String>()

    init {
        refreshCacheSize()
        refreshDeviceStorage()
        viewModelScope.launch {
            val prefs = settingsStore.preferences.first()
            if (prefs.appLockEnabled) {
                _appLocked.value = true
            }
            val initialLockout = PinSecurityHelper.getLockoutRemainingSeconds()
            if (initialLockout > 0) {
                startLockoutTicker(initialLockout)
            }
        }
        viewModelScope.launch {
            transferManager.notices.collect { notice ->
                when (notice) {
                    is TransferUserNotice.SourceDeleteRequiresPermission -> {
                        if (notice.intentSender != null) {
                            _pendingSourceDeletes.emit(notice)
                        } else {
                            notifySourceDeleteBlocked(notice.fileName, notice.isReadOnlyPhotoPicker)
                        }
                    }
                    is TransferUserNotice.Info -> _uiMessages.emit(notice.message)
                }
            }
        }
    }

    private fun startLockoutTicker(seconds: Int) {
        lockoutTickerJob?.cancel()
        _pinLockoutRemainingSec.value = seconds
        if (seconds <= 0) return
        lockoutTickerJob = viewModelScope.launch {
            while (true) {
                val rem = PinSecurityHelper.getLockoutRemainingSeconds()
                _pinLockoutRemainingSec.value = rem
                if (rem <= 0) break
                delay(500L)
            }
        }
    }

    fun performUndo(action: UndoAction) {
        viewModelScope.launch {
            action.revert()
        }
    }

    fun retryDeleteAfterSecurityGrant(uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching { app.contentResolver.delete(uri, null, null) }
        }
    }

    fun notifySourceDeleteBlocked(fileName: String, isReadOnlyPhotoPicker: Boolean) {
        viewModelScope.launch {
            val resId = if (isReadOnlyPhotoPicker) {
                R.string.delete_source_blocked_photopicker
            } else {
                R.string.delete_source_blocked_os
            }
            _uiMessages.emit(app.getString(resId, fileName))
        }
    }

    fun setSearchQuery(query: String) {
        _filesFilter.value = _filesFilter.value.copy(searchQuery = query)
    }

    fun setCategoryFilter(category: MediaCategory?) {
        _filesFilter.value = _filesFilter.value.copy(selectedCategory = category)
    }

    fun setSmartFilter(smartFilter: SmartFilter) {
        _filesFilter.value = _filesFilter.value.copy(
            smartFilter = smartFilter,
            selectedFileIds = emptySet()
        )
    }

    fun setTagFilter(tag: String?) {
        val next = if (_filesFilter.value.selectedTag.equals(tag, ignoreCase = true)) null else tag
        _filesFilter.value = _filesFilter.value.copy(selectedTag = next)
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
        if (!folderId.isNullOrBlank()) {
            viewModelScope.launch { settingsStore.recordRecentFolder(folderId) }
        }
    }

    fun unlockVaultSession() {
        _vaultUnlocked.value = true
        _filesFilter.value = _filesFilter.value.copy(showVaultFolders = true)
    }

    fun lockVaultSession() {
        _vaultUnlocked.value = false
        val currentFolder = folders.value.firstOrNull { it.folderId == _filesFilter.value.currentFolderId }
        _filesFilter.value = _filesFilter.value.copy(
            showVaultFolders = false,
            currentFolderId = if (currentFolder?.isVault == true) null else _filesFilter.value.currentFolderId
        )
    }

    fun markAppUnlocked() {
        _appLocked.value = false
    }

    fun verifyPinInternal(pin: String): Boolean {
        val storedHash = preferences.value.appLockPinHash ?: return false
        val res = PinSecurityHelper.verifyPin(pin, storedHash)
        if (res.matched) {
            _pinLockoutRemainingSec.value = 0
            if (res.needsRehash) {
                viewModelScope.launch {
                    settingsStore.setAppLock(enabled = true, pinHash = PinSecurityHelper.hashPin(pin))
                }
            }
        } else if (res.lockoutRemainingSeconds > 0) {
            startLockoutTicker(res.lockoutRemainingSeconds)
        }
        return res.matched
    }

    fun verifyPinAndUnlock(pin: String): Boolean {
        val ok = verifyPinInternal(pin)
        if (ok) _appLocked.value = false
        return ok
    }

    fun verifyPinAndUnlockVault(pin: String): Boolean {
        val ok = verifyPinInternal(pin)
        if (ok) unlockVaultSession()
        return ok
    }

    fun toggleFileSelection(clientFileId: String) {
        val current = _filesFilter.value.selectedFileIds
        val updated = if (current.contains(clientFileId)) current - clientFileId else current + clientFileId
        _filesFilter.value = _filesFilter.value.copy(selectedFileIds = updated)
    }

    fun toggleSelectAll(visibleFileIds: Set<String>) {
        if (visibleFileIds.isEmpty()) return
        val current = _filesFilter.value.selectedFileIds
        val updated = if (current.containsAll(visibleFileIds) && current.size == visibleFileIds.size) {
            emptySet()
        } else {
            visibleFileIds
        }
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

    fun refreshPeers() {
        if (authState.value !is TelegramAuthState.Connected) {
            viewModelScope.launch { _uiMessages.emit("Connect Telegram in Settings first") }
            return
        }
        if (_isRefreshingPeers.value) return
        viewModelScope.launch {
            _isRefreshingPeers.value = true
            runCatching { gateway.refreshPeers() }
                .onFailure { err -> _uiMessages.emit(err.message ?: "Failed to refresh peers") }
            _isRefreshingPeers.value = false
        }
    }

    fun createPrivateChannel(title: String, onCreated: () -> Unit = {}) {
        if (authState.value !is TelegramAuthState.Connected) {
            viewModelScope.launch { _uiMessages.emit("Connect Telegram in Settings first") }
            return
        }
        val trimmed = title.trim()
        if (trimmed.isEmpty() || _isCreatingChannel.value) return
        viewModelScope.launch {
            _isCreatingChannel.value = true
            gateway.createPrivateStorageChannel(trimmed)
                .onSuccess { peer ->
                    _filesFilter.value = FilesFilterState(gridMode = _filesFilter.value.gridMode)
                    repository.switchActivePeer(peer)
                    _uiMessages.emit("Private channel \"${peer.title}\" ready")
                    onCreated()
                }
                .onFailure { err ->
                    _uiMessages.emit(err.message ?: "Unable to create private channel")
                }
            _isCreatingChannel.value = false
        }
    }

    fun createSharedCloudGroup(title: String, onCreated: () -> Unit = {}) {
        if (authState.value !is TelegramAuthState.Connected) {
            viewModelScope.launch { _uiMessages.emit("Connect Telegram in Settings first") }
            return
        }
        val trimmed = title.trim()
        if (trimmed.isEmpty() || _isCreatingChannel.value) return
        viewModelScope.launch {
            _isCreatingChannel.value = true
            gateway.createSharedCloudGroup(trimmed)
                .onSuccess { peer ->
                    _filesFilter.value = FilesFilterState(gridMode = _filesFilter.value.gridMode)
                    repository.switchActivePeer(peer)
                    _uiMessages.emit("Shared Cloud \"${peer.title}\" ready")
                    onCreated()
                }
                .onFailure { err ->
                    _uiMessages.emit(err.message ?: "Unable to create Shared Cloud")
                }
            _isCreatingChannel.value = false
        }
    }

    fun joinSharedCloudByInviteLink(inviteLink: String, onJoined: () -> Unit = {}) {
        if (authState.value !is TelegramAuthState.Connected) {
            viewModelScope.launch { _uiMessages.emit("Connect Telegram in Settings first") }
            return
        }
        val trimmed = inviteLink.trim()
        if (trimmed.isEmpty() || _isCreatingChannel.value) return
        viewModelScope.launch {
            _isCreatingChannel.value = true
            gateway.joinSharedCloudByInviteLink(trimmed)
                .onSuccess { peer ->
                    _filesFilter.value = FilesFilterState(gridMode = _filesFilter.value.gridMode)
                    repository.switchActivePeer(peer)
                    _uiMessages.emit("Joined Shared Cloud \"${peer.title}\"")
                    onJoined()
                }
                .onFailure { err ->
                    _uiMessages.emit(err.message ?: "Unable to join Shared Cloud")
                }
            _isCreatingChannel.value = false
        }
    }

    fun requestInviteLink(peerId: Long, peerTitle: String) {
        if (authState.value !is TelegramAuthState.Connected) {
            viewModelScope.launch { _uiMessages.emit("Connect Telegram in Settings first") }
            return
        }
        viewModelScope.launch {
            gateway.getOrCreateInviteLink(peerId)
                .onSuccess { link ->
                    _sharedInviteInfo.value = SharedInviteInfo(peerTitle = peerTitle, inviteLink = link)
                }
                .onFailure { err ->
                    _uiMessages.emit(err.message ?: "Unable to get invite link")
                }
        }
    }

    fun requestInviteLinkForActivePeer() {
        val prefs = preferences.value
        if (prefs.activePeerId != 0L && prefs.activePeerType == PeerType.SHARED_GROUP) {
            requestInviteLink(prefs.activePeerId, prefs.activePeerTitle)
        }
    }

    fun dismissInviteDialog() {
        _sharedInviteInfo.value = null
    }

    fun publishSharedMetadataForActivePeer() {
        val prefs = preferences.value
        if (prefs.activePeerId == 0L || prefs.activePeerType != PeerType.SHARED_GROUP) return
        viewModelScope.launch {
            repository.publishSharedMetadataNow(prefs.activePeerId)
                .onSuccess { _uiMessages.emit("Synced shared folders to \"${prefs.activePeerTitle}\"") }
                .onFailure { err -> _uiMessages.emit(err.message ?: "Shared folder sync failed") }
        }
    }

    fun syncCurrentPeer(fullRescan: Boolean = false) {
        viewModelScope.launch {
            val peerId = preferences.value.activePeerId
            if (peerId == 0L) {
                _uiMessages.emit("Connect Telegram in Settings first")
                return@launch
            }
            val res = repository.syncPeerAndSharedMetadata(peerId, fullRescan)
            res.onSuccess { count ->
                _uiMessages.emit("Sync complete ($count new)")
            }.onFailure { err ->
                _uiMessages.emit(err.message ?: "Sync failed")
            }
        }
    }

    private fun currentMaxUploadBytes(prefs: AppPreferences): Long {
        val ceiling = if (prefs.isTelegramPremium || gateway.isPremiumUser.value) {
            AppPreferences.TELEGRAM_PREMIUM_MAX_UPLOAD_BYTES
        } else {
            AppPreferences.TELEGRAM_MAX_UPLOAD_BYTES
        }
        return prefs.maxUploadFileSizeBytes.coerceAtMost(ceiling)
    }

    fun prepareUploadUris(uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            val prefs = preferences.value
            val peerId = prefs.activePeerId
            val maxBytes = currentMaxUploadBytes(prefs)
            val items = withContext(Dispatchers.IO) {
                uris.map { uri ->
                    var name = "file_${System.currentTimeMillis()}"
                    var size = 0L
                    val mime = app.contentResolver.getType(uri)
                    app.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                        if (cursor.moveToFirst()) {
                            val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                            val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                            if (nameIdx >= 0) name = cursor.getString(nameIdx) ?: name
                            if (sizeIdx >= 0) size = cursor.getLong(sizeIdx)
                        }
                    }
                    if (!name.contains('.') && !mime.isNullOrBlank()) {
                        val ext = MimeTypeMap.getSingleton().getExtensionFromMimeType(mime)
                        if (!ext.isNullOrBlank()) {
                            name = "$name.$ext"
                        }
                    }
                    val oversized = size > maxBytes
                    val sha = if (oversized) null else HashUtils.sha256Uri(app.contentResolver, uri)
                    val isDup = if (peerId != 0L && sha != null) {
                        repository.findDuplicateBySha256(peerId, sha).isNotEmpty()
                    } else {
                        false
                    }
                    val category = TdLibTelegramGateway.categorizeFile(name, mime)
                    PendingUploadItem(uri, name, size, sha, isDup, oversized, mime, category)
                }
            }
            _pendingUploadItems.value = items
        }
    }

    fun clearPendingUploadItems() {
        _pendingUploadItems.value = emptyList()
    }

    fun startUpload(
        targetFolderId: String?,
        deleteOriginalAfterUpload: Boolean,
        skipDuplicates: Boolean = true,
        selectedCategories: Set<MediaCategory>? = null
    ) {
        val items = _pendingUploadItems.value
        if (items.isEmpty()) return
        viewModelScope.launch {
            val prefs = preferences.value
            val peerId = prefs.activePeerId
            if (peerId == 0L || authState.value !is TelegramAuthState.Connected) {
                _uiMessages.emit("Connect Telegram in Settings to upload")
                return@launch
            }
            val categoryFiltered = if (selectedCategories.isNullOrEmpty()) {
                items
            } else {
                items.filter { it.category in selectedCategories }
            }
            if (categoryFiltered.isEmpty()) {
                _uiMessages.emit("No selected files match the chosen category filter")
                return@launch
            }
            val maxBytes = currentMaxUploadBytes(prefs)
            val validItems = categoryFiltered.filter { !it.exceedsSizeLimit && it.sizeBytes <= maxBytes }
            val skippedOversized = categoryFiltered.size - validItems.size
            if (validItems.isEmpty()) {
                _uiMessages.emit("Selected files exceed max upload size limit")
                _pendingUploadItems.value = emptyList()
                return@launch
            }

            val finalItemsToUpload = if (skipDuplicates) {
                withContext(Dispatchers.IO) {
                    validItems.filterNot { item ->
                        if (item.sha256 != null) {
                            repository.findDuplicateBySha256(peerId, item.sha256).isNotEmpty()
                        } else {
                            false
                        }
                    }
                }
            } else {
                validItems
            }
            val skippedDuplicatesCount = validItems.size - finalItemsToUpload.size
            if (finalItemsToUpload.isEmpty()) {
                _uiMessages.emit("All selected files are already in your Cloud library (skipped duplicates)")
                _pendingUploadItems.value = emptyList()
                return@launch
            }

            settingsStore.setLastUploadFolderId(targetFolderId)
            if (!targetFolderId.isNullOrBlank()) {
                settingsStore.recordRecentFolder(targetFolderId)
            }
            transferManager.enqueueUploadItems(
                peerId = peerId,
                items = finalItemsToUpload.map { item ->
                    TransferManager.UploadItemInput(
                        uri = item.uri,
                        sha256 = item.sha256
                    )
                },
                folderId = targetFolderId,
                deleteOriginalAfterUpload = deleteOriginalAfterUpload,
                skipDuplicates = skipDuplicates,
                maxUploadFileSizeBytes = maxBytes
            )
            if (skippedOversized > 0) {
                _uiMessages.emit("Skipped $skippedOversized oversized file(s)")
            }
            if (skippedDuplicatesCount > 0) {
                _uiMessages.emit("Skipped $skippedDuplicatesCount duplicate file(s)")
            }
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

    fun ensureThumbnail(file: FileEntity) {
        val canHaveThumb = file.category == MediaCategory.PHOTO ||
            file.category == MediaCategory.VIDEO ||
            file.category == MediaCategory.AUDIO ||
            file.fileName.endsWith(".pdf", ignoreCase = true) ||
            file.mimeType?.contains("pdf", ignoreCase = true) == true
        if (!canHaveThumb) return

        val existingThumb = file.thumbnailCachePath?.takeIf { File(it).exists() }
        if (!existingThumb.isNullOrBlank() && File(existingThumb).exists()) return
        if (!thumbnailAttempted.add(file.clientFileId)) return

        viewModelScope.launch(Dispatchers.IO) {
            val localPath = file.localFilePath?.takeIf { File(it).exists() }
            if (localPath != null) {
                val generated = ThumbnailHelper.generateThumbnailJpeg(
                    context = app,
                    sourceFile = File(localPath),
                    mimeType = file.mimeType,
                    fileName = file.fileName,
                    cacheKey = file.clientFileId
                )
                if (generated != null) {
                    app.database.fileDao().updateThumbnailCache(file.clientFileId, generated.path)
                    return@launch
                }
            }

            if (gateway.authState.value is TelegramAuthState.Connected &&
                file.linkStatus == LinkStatus.LINKED &&
                file.telegramPeerId != 0L &&
                file.telegramMessageId != 0L
            ) {
                gateway.retrieveMessageMedia(file.telegramPeerId, file.telegramMessageId)
                    .onSuccess { remote ->
                        val thumbId = remote.thumbnailFileId
                        if (thumbId != null && thumbId != 0) {
                            gateway.downloadTelegramFile(thumbId, priority = 8).onSuccess { path ->
                                app.database.fileDao().updateThumbnailCache(file.clientFileId, path)
                            }
                        } else if (!remote.localPathIfCached.isNullOrBlank()) {
                            ThumbnailHelper.generateThumbnailJpeg(
                                context = app,
                                sourceFile = File(remote.localPathIfCached),
                                mimeType = file.mimeType,
                                fileName = file.fileName,
                                cacheKey = file.clientFileId
                            )?.let { gen ->
                                app.database.fileDao().updateThumbnailCache(file.clientFileId, gen.path)
                            }
                        }
                    }
            }
        }
    }

    suspend fun ensurePreviewLocalPath(
        file: FileEntity,
        forceRefresh: Boolean = false
    ): Result<String> {
        if (!forceRefresh) {
            val existing = file.localFilePath
            if (!existing.isNullOrBlank()) {
                val existingFile = File(existing)
                if (existingFile.exists() && existingFile.length() > 0L) {
                    return Result.success(existing)
                }
            }
        } else {
            val stalePath = file.localFilePath
            if (!stalePath.isNullOrBlank() && stalePath.startsWith(app.cacheDir.absolutePath)) {
                runCatching { File(stalePath).delete() }
            }
            app.database.fileDao().updateLocalFile(file.clientFileId, null, isUserDownloaded = false)
        }
        if (file.linkStatus == LinkStatus.MISSING_ON_CLOUD) {
            return Result.failure(IllegalStateException("Source message deleted from Telegram"))
        }
        val remote = gateway.retrieveMessageMedia(file.telegramPeerId, file.telegramMessageId).getOrElse {
            return Result.failure(it)
        }
        if (!forceRefresh) {
            val cachedRemote = remote.localPathIfCached
                ?.takeIf { !it.contains("upload_staging") }
                ?.let { File(it) }
                ?.takeIf { it.exists() && it.length() > 0L }
            if (cachedRemote != null) {
                app.database.fileDao().updateLocalFile(file.clientFileId, cachedRemote.absolutePath, isUserDownloaded = false)
                return Result.success(cachedRemote.absolutePath)
            }
        }
        val path = gateway.downloadTelegramFile(remote.telegramFileId, priority = 32).getOrElse {
            return Result.failure(it)
        }
        val downloadedFile = File(path)
        if (!downloadedFile.exists() || downloadedFile.length() <= 0L) {
            return Result.failure(IllegalStateException("Downloaded preview file is empty"))
        }
        app.database.fileDao().updateLocalFile(file.clientFileId, path, isUserDownloaded = false)
        return Result.success(path)
    }

    fun pauseTransfer(taskId: String) = transferManager.pauseTask(taskId)
    fun resumeOrRetryTransfer(taskId: String) = transferManager.resumeOrRetryTask(taskId)
    fun pauseAllTransfers() = transferManager.pauseAllActiveTasks()
    fun retryAllFailedTransfers() = transferManager.retryAllFailedTasks()
    fun cancelTransfer(taskId: String) = transferManager.cancelTask(taskId)
    fun clearActiveTransfers() = viewModelScope.launch { transferManager.clearActiveTasks() }
    fun clearCompletedTransfers() = viewModelScope.launch { transferManager.clearCompletedTasks() }
    fun clearFailedTransfers() = viewModelScope.launch { transferManager.clearFailedTasks() }
    fun clearFinishedTransfers() = viewModelScope.launch { transferManager.clearFinishedTasks() }

    fun createFolder(name: String, colorKey: String = "blue", isVault: Boolean = false) {
        createFolderAndSelect(
            name = name,
            parentFolderId = _filesFilter.value.currentFolderId,
            colorKey = colorKey,
            isVault = isVault
        ) {}
    }

    fun createFolderAndSelect(
        name: String,
        parentFolderId: String? = _filesFilter.value.currentFolderId,
        colorKey: String = "blue",
        isVault: Boolean = false,
        onCreated: (String) -> Unit
    ) {
        viewModelScope.launch {
            val peerId = preferences.value.activePeerId
            if (peerId == 0L) {
                _uiMessages.emit("Connect Telegram in Settings first")
                return@launch
            }
            val newId = repository.createFolderAndReturnId(peerId, name, parentFolderId, colorKey, isVault)
            if (isVault) {
                unlockVaultSession()
            }
            if (!newId.isNullOrBlank()) {
                settingsStore.recordRecentFolder(newId)
                onCreated(newId)
            }
        }
    }

    fun renameFolder(folderId: String, newName: String) {
        viewModelScope.launch { repository.renameFolder(folderId, newName) }
    }

    fun toggleFolderVault(folder: FolderEntity) {
        viewModelScope.launch {
            val nextVault = !folder.isVault
            repository.setFolderVault(folder.folderId, nextVault)
            if (nextVault) {
                _uiMessages.emit("Moved folder to Private Vault")
            }
        }
    }

    fun deleteFolder(folderId: String) {
        viewModelScope.launch { repository.deleteFolderOnly(folderId, preferences.value.activePeerId) }
    }

    fun renameFile(clientFileId: String, newName: String) {
        viewModelScope.launch { repository.renameFileClientOnly(clientFileId, newName) }
    }

    fun moveFile(clientFileId: String, folderId: String?) {
        viewModelScope.launch {
            repository.moveFileClientOnly(clientFileId, folderId)
            if (!folderId.isNullOrBlank()) {
                settingsStore.recordRecentFolder(folderId)
            }
        }
    }

    fun moveSelectedFiles(folderId: String?) {
        val ids = _filesFilter.value.selectedFileIds.toList()
        if (ids.isEmpty()) return
        viewModelScope.launch {
            val previousMap = repository.moveFilesClientOnly(ids, folderId)
            if (!folderId.isNullOrBlank()) {
                settingsStore.recordRecentFolder(folderId)
            }
            clearFileSelection()
            if (previousMap.isNotEmpty()) {
                _undoEvents.emit(
                    UndoAction(
                        message = app.getString(R.string.undo_moved_files, previousMap.size),
                        revert = {
                            previousMap.forEach { (id, prevFolder) ->
                                repository.moveFileClientOnly(id, prevFolder)
                            }
                        }
                    )
                )
            }
        }
    }

    fun toggleFavorite(file: FileEntity) {
        viewModelScope.launch { repository.toggleFavorite(file.clientFileId, file.isFavorite) }
    }

    fun updateTags(clientFileId: String, tagsCsv: String) {
        viewModelScope.launch { repository.updateTags(clientFileId, tagsCsv) }
    }

    fun restoreFromTrash(clientFileId: String) {
        viewModelScope.launch { repository.restoreFromTrash(clientFileId) }
    }

    fun restoreSelectedFromTrash() {
        val ids = _filesFilter.value.selectedFileIds.toList()
        if (ids.isEmpty()) return
        viewModelScope.launch {
            repository.restoreFilesFromTrash(ids)
            clearFileSelection()
            _uiMessages.emit(app.getString(R.string.restored_selected_message, ids.size))
        }
    }

    fun emptyTrash() {
        viewModelScope.launch {
            val peerId = preferences.value.activePeerId
            if (peerId != 0L) {
                val count = repository.emptyTrashForPeer(peerId)
                _uiMessages.emit("Removed $count file(s) permanently from Cloud")
            }
        }
    }

    fun deleteFile(clientFileId: String, choice: DeleteChoice) {
        viewModelScope.launch {
            val res = repository.deleteFile(clientFileId, choice)
            if (res.isFailure) {
                _uiMessages.emit(res.exceptionOrNull()?.message ?: "Delete failed")
            } else if (choice == DeleteChoice.MOVE_TO_TRASH) {
                _undoEvents.emit(
                    UndoAction(
                        message = app.getString(R.string.undo_trashed_files, 1),
                        revert = { repository.restoreFromTrash(clientFileId) }
                    )
                )
            }
        }
    }

    fun deleteSelectedFiles(choice: DeleteChoice) {
        val ids = _filesFilter.value.selectedFileIds.toList()
        if (ids.isEmpty() || choice == DeleteChoice.CANCEL) return
        viewModelScope.launch {
            if (choice == DeleteChoice.MOVE_TO_TRASH) {
                val moved = repository.trashFiles(ids)
                clearFileSelection()
                if (moved > 0) {
                    _undoEvents.emit(
                        UndoAction(
                            message = app.getString(R.string.undo_trashed_files, moved),
                            revert = { repository.restoreFilesFromTrash(ids) }
                        )
                    )
                }
            } else {
                ids.forEach { repository.deleteFile(it, choice) }
                clearFileSelection()
            }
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
    fun setPreserveOriginalPhotoQuality(enabled: Boolean) = viewModelScope.launch {
        settingsStore.setPreserveOriginalPhotoQuality(enabled)
    }
    fun setTdlibCacheLimitMb(limitMb: Int) = viewModelScope.launch {
        settingsStore.setTdlibCacheLimitMb(limitMb)
        gateway.optimizeStorage(limitMb.toLong() * 1024L * 1024L)
        refreshCacheSize()
    }
    fun setSecureScreenMode(mode: SecureScreenMode) = viewModelScope.launch {
        settingsStore.setSecureScreenMode(mode)
    }

    fun setAppLockEnabled(enabled: Boolean, rawPin: String? = null) {
        viewModelScope.launch {
            val pinHash = rawPin?.takeIf { it.isNotBlank() }?.let { PinSecurityHelper.hashPin(it) }
            settingsStore.setAppLock(enabled, pinHash)
        }
    }

    fun setAutoMetadataBackup(enabled: Boolean) {
        viewModelScope.launch {
            settingsStore.setAutoMetadataBackup(enabled)
            if (enabled) backupManager.scheduleAutoBackupIfEnabled()
        }
    }

    fun setAutoPhotoBackupFolder(uri: Uri, label: String) {
        viewModelScope.launch {
            settingsStore.setAutoPhotoBackupConfig(
                folderUri = uri.toString(),
                folderLabel = label
            )
            val prefs = preferences.value
            if (prefs.autoPhotoBackupEnabled) {
                AutoBackupWorker.syncSchedule(app, true, prefs.autoPhotoBackupWifiOnly, prefs.autoPhotoBackupRequireCharging)
            }
        }
    }

    fun setAutoPhotoBackupTargetFolderId(folderId: String?) {
        viewModelScope.launch {
            if (folderId.isNullOrBlank()) {
                settingsStore.setAutoPhotoBackupConfig(clearTargetFolderId = true)
            } else {
                settingsStore.setAutoPhotoBackupConfig(targetFolderId = folderId)
                settingsStore.recordRecentFolder(folderId)
            }
        }
    }

    fun setAutoPhotoBackupOrganizeByMonth(enabled: Boolean) {
        viewModelScope.launch {
            settingsStore.setAutoPhotoBackupConfig(organizeByMonth = enabled)
        }
    }

    fun setAutoPhotoBackupRequireCharging(requireCharging: Boolean) {
        viewModelScope.launch {
            settingsStore.setAutoPhotoBackupConfig(requireCharging = requireCharging)
            val prefs = preferences.value
            AutoBackupWorker.syncSchedule(app, prefs.autoPhotoBackupEnabled, prefs.autoPhotoBackupWifiOnly, requireCharging)
        }
    }

    fun setAutoPhotoBackupEnabled(enabled: Boolean) {
        viewModelScope.launch {
            settingsStore.setAutoPhotoBackupConfig(enabled = enabled)
            val prefs = preferences.value
            AutoBackupWorker.syncSchedule(app, enabled, prefs.autoPhotoBackupWifiOnly, prefs.autoPhotoBackupRequireCharging)
        }
    }

    fun setAutoPhotoBackupWifiOnly(wifiOnly: Boolean) {
        viewModelScope.launch {
            settingsStore.setAutoPhotoBackupConfig(wifiOnly = wifiOnly)
            val prefs = preferences.value
            AutoBackupWorker.syncSchedule(app, prefs.autoPhotoBackupEnabled, wifiOnly, prefs.autoPhotoBackupRequireCharging)
        }
    }

    fun setAutoPhotoBackupDeleteOriginal(deleteOriginal: Boolean) {
        viewModelScope.launch {
            settingsStore.setAutoPhotoBackupConfig(deleteOriginal = deleteOriginal)
        }
    }

    fun setAutoPhotoBackupFileTypes(allTypes: Boolean, categories: Set<MediaCategory>) {
        viewModelScope.launch {
            settingsStore.setAutoPhotoBackupFileTypes(allTypes, categories)
        }
    }

    fun triggerAutoPhotoBackupNow() {
        val prefs = preferences.value
        if (prefs.autoPhotoBackupFolderUri.isNullOrBlank()) {
            viewModelScope.launch { _uiMessages.emit("Select a backup folder first") }
            return
        }
        AutoBackupWorker.triggerNow(app, prefs.autoPhotoBackupWifiOnly, prefs.autoPhotoBackupRequireCharging)
        viewModelScope.launch { _uiMessages.emit("Auto photo backup queued") }
    }

    fun setMaxUploadFileSizeBytes(bytes: Long) {
        viewModelScope.launch {
            val isPremium = preferences.value.isTelegramPremium || gateway.isPremiumUser.value
            settingsStore.setMaxUploadFileSizeBytes(bytes, isPremium = isPremium)
        }
    }

    fun setAutoUpdateEnabled(enabled: Boolean) {
        viewModelScope.launch { settingsStore.setAutoUpdateEnabled(enabled) }
    }

    fun setUpdateChannel(channel: String) {
        viewModelScope.launch {
            settingsStore.setUpdateChannel(channel)
            _availableUpdate.value = null
            if (preferences.value.autoUpdateEnabled) {
                checkForUpdates(silent = true)
            }
        }
    }

    fun maybeRunAutoUpdateCheck() {
        viewModelScope.launch {
            val prefs = settingsStore.preferences.first()
            if (!prefs.autoUpdateEnabled) return@launch
            val now = System.currentTimeMillis()
            val cooldownMs = 6L * 60L * 60L * 1000L
            if (now - prefs.lastUpdateCheckAt < cooldownMs) return@launch
            checkForUpdates(silent = true)
        }
    }

    fun openAvailableUpdateDialog() {
        _availableUpdate.value?.let { _updateCheckResult.value = it }
    }

    fun dismissAvailableUpdateBanner() {
        _availableUpdate.value = null
    }

    fun checkForUpdates(silent: Boolean = false) {
        viewModelScope.launch {
            if (_isCheckingUpdates.value) return@launch
            _isCheckingUpdates.value = true
            val prefs = settingsStore.preferences.first()
            val res = updateChecker.checkForUpdates(prefs.updateChannel)
            res.onSuccess { info ->
                settingsStore.setLastUpdateCheckAt(System.currentTimeMillis())
                val hasActionableUpdate = info.isUpdateAvailable || info.isBelowMinimumSupported
                _availableUpdate.value = if (hasActionableUpdate) info else null
                if (!silent) {
                    _updateCheckResult.value = info
                } else if (hasActionableUpdate && info.latestVersionCode > prefs.lastPromptedUpdateCode) {
                    _updateCheckResult.value = info
                    settingsStore.setLastPromptedUpdateCode(info.latestVersionCode)
                }
            }.onFailure { err ->
                if (!silent) {
                    _uiMessages.emit(err.message ?: "Update check failed")
                }
            }
            _isCheckingUpdates.value = false
        }
    }

    fun downloadUpdateApk(info: AppUpdateInfo) {
        val apkUrl = info.apkDownloadUrl ?: return
        updateDownloadJob?.cancel()
        _updateDownloadState.value = UpdateDownloadState.Downloading(0L, -1L)
        updateDownloadJob = viewModelScope.launch {
            val res = updateChecker.downloadApk(
                context = app,
                apkUrl = apkUrl,
                versionName = info.latestVersionName,
                onProgress = { downloaded, total ->
                    _updateDownloadState.value = UpdateDownloadState.Downloading(downloaded, total)
                }
            )
            res.onSuccess { file ->
                _updateDownloadState.value = UpdateDownloadState.ReadyToInstall(file, info.latestVersionName)
                refreshCacheSize()
            }.onFailure { err ->
                if (err !is kotlinx.coroutines.CancellationException) {
                    _updateDownloadState.value = UpdateDownloadState.Error(
                        err.message ?: app.getString(R.string.update_download_failed)
                    )
                }
            }
        }
    }

    fun cancelUpdateDownload() {
        updateDownloadJob?.cancel()
        updateDownloadJob = null
        _updateDownloadState.value = UpdateDownloadState.Idle
        viewModelScope.launch(Dispatchers.IO) {
            AppUpdateChecker.deleteAllUpdateFilesInDir(File(app.cacheDir, AppUpdateChecker.UPDATES_DIR_NAME))
            refreshCacheSize()
        }
    }

    fun dismissUpdateDialog() {
        if (_updateDownloadState.value is UpdateDownloadState.Error) {
            _updateDownloadState.value = UpdateDownloadState.Idle
        }
        _updateCheckResult.value = null
    }

    fun clearCache() {
        viewModelScope.launch {
            thumbnailAttempted.clear()
            if (_updateDownloadState.value !is UpdateDownloadState.Downloading) {
                withContext(Dispatchers.IO) {
                    AppUpdateChecker.deleteAllUpdateFilesInDir(File(app.cacheDir, AppUpdateChecker.UPDATES_DIR_NAME))
                }
                _updateDownloadState.value = UpdateDownloadState.Idle
            }
            repository.clearAppCacheOnly()
            refreshCacheSize()
            refreshDeviceStorage()
            _uiMessages.emit("Cache cleared")
        }
    }

    fun refreshCacheSize() {
        viewModelScope.launch {
            _cacheSizeBytes.value = repository.calculateCacheSizeBytes()
        }
    }

    fun refreshDeviceStorage() {
        viewModelScope.launch {
            _deviceStorage.value = DeviceStorageHelper.readInternalStorageStats()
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

    fun exportBackupJson(uri: Uri, passphrase: String? = null) {
        viewModelScope.launch {
            backupManager.exportToUri(uri, passphrase).onSuccess {
                val msg = if (!passphrase.isNullOrBlank()) {
                    app.getString(R.string.backup_exported_encrypted)
                } else {
                    "Exported JSON backup"
                }
                _uiMessages.emit(msg)
            }.onFailure {
                _uiMessages.emit(it.message ?: "Export failed")
            }
        }
    }

    fun importBackupJson(uri: Uri, passphrase: String? = null, onRequirePassphrase: (String) -> Unit = {}) {
        viewModelScope.launch {
            val raw = backupManager.readUriText(uri).getOrElse {
                _uiMessages.emit(it.message ?: "Import failed")
                return@launch
            }
            if (backupManager.isEncryptedBackupJson(raw) && passphrase.isNullOrBlank()) {
                onRequirePassphrase(raw)
                return@launch
            }
            importBackupRaw(raw, passphrase)
        }
    }

    fun importBackupRaw(raw: String, passphrase: String? = null) {
        viewModelScope.launch {
            backupManager.applyBackupJson(raw, passphrase).onSuccess { count ->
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

    fun markBackgroundPermissionPrompted() {
        viewModelScope.launch { settingsStore.setBackgroundPermissionPrompted(true) }
    }
}

