package com.nexo.cloud.an

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.SwapVert
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import android.content.Intent
import android.net.Uri
import androidx.navigation.toRoute
import com.nexo.cloud.an.core.security.BiometricHelper
import com.nexo.cloud.an.ui.components.AppLockOverlayScreen
import com.nexo.cloud.an.ui.components.UpdateCheckDialog
import com.nexo.cloud.an.ui.screens.*
import com.nexo.cloud.an.ui.theme.NexoCloudTheme
import com.nexo.cloud.an.ui.viewmodel.MainViewModel
import kotlinx.serialization.Serializable

@Serializable
sealed interface NexoRoute {
    @Serializable data object Home : NexoRoute
    @Serializable data object Files : NexoRoute
    @Serializable data object Transfers : NexoRoute
    @Serializable data object Settings : NexoRoute
    @Serializable data class Preview(val clientFileId: String) : NexoRoute
}

class MainActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val vm: MainViewModel = viewModel()
            val preferences by vm.preferences.collectAsStateWithLifecycle()
            val appLocked by vm.appLocked.collectAsStateWithLifecycle()
            val vaultUnlocked by vm.vaultUnlocked.collectAsStateWithLifecycle()
            val authState by vm.authState.collectAsStateWithLifecycle()
            val authError by vm.authError.collectAsStateWithLifecycle()
            val isAuthLoading by vm.isAuthLoading.collectAsStateWithLifecycle()
            val availablePeers by vm.availablePeers.collectAsStateWithLifecycle()
            val isSyncing by vm.isSyncing.collectAsStateWithLifecycle()
            val allFiles by vm.allFiles.collectAsStateWithLifecycle()
            val trashedFiles by vm.trashedFiles.collectAsStateWithLifecycle()
            val recentFiles by vm.recentFiles.collectAsStateWithLifecycle()
            val allFolders by vm.folders.collectAsStateWithLifecycle()
            val filteredFolders by vm.filteredFolders.collectAsStateWithLifecycle()
            val filteredFiles by vm.filteredFiles.collectAsStateWithLifecycle()
            val filesFilter by vm.filesFilter.collectAsStateWithLifecycle()
            val availableTags by vm.availableTags.collectAsStateWithLifecycle()
            val totalBytes by vm.totalBytes.collectAsStateWithLifecycle()
            val totalCount by vm.totalCount.collectAsStateWithLifecycle()
            val recentActivities by vm.recentActivities.collectAsStateWithLifecycle()
            val transfers by vm.transfers.collectAsStateWithLifecycle()
            val pendingUploads by vm.pendingUploadItems.collectAsStateWithLifecycle()
            val cacheSizeBytes by vm.cacheSizeBytes.collectAsStateWithLifecycle()
            val deviceStorage by vm.deviceStorage.collectAsStateWithLifecycle()
            val isCheckingUpdates by vm.isCheckingUpdates.collectAsStateWithLifecycle()
            val updateCheckResult by vm.updateCheckResult.collectAsStateWithLifecycle()
            val availableUpdate by vm.availableUpdate.collectAsStateWithLifecycle()

            val snackbarHostState = remember { SnackbarHostState() }
            LaunchedEffect(Unit) {
                vm.uiMessages.collect { msg ->
                    snackbarHostState.showSnackbar(msg)
                }
            }

            LaunchedEffect(preferences.onboardingCompleted, appLocked, preferences.autoUpdateEnabled) {
                if (preferences.onboardingCompleted && !appLocked && preferences.autoUpdateEnabled) {
                    vm.maybeRunAutoUpdateCheck()
                }
            }

            val canBiometric = remember { BiometricHelper.canAuthenticateWithSystem(this@MainActivity) }
            val promptTitle = stringResource(R.string.app_lock_screen_title)
            val promptSubtitle = stringResource(R.string.app_lock_screen_desc)

            NexoCloudTheme(themeMode = preferences.themeMode) {
                if (appLocked && preferences.appLockEnabled) {
                    AppLockOverlayScreen(
                        hasPinFallback = !preferences.appLockPinHash.isNullOrBlank(),
                        canUseBiometric = canBiometric,
                        onRequestBiometric = {
                            BiometricHelper.authenticate(
                                activity = this@MainActivity,
                                title = promptTitle,
                                subtitle = promptSubtitle,
                                onSuccess = { vm.markAppUnlocked() },
                                onError = {}
                            )
                        },
                        onSubmitPin = { pin -> vm.verifyPinAndUnlock(pin) }
                    )
                } else if (!preferences.onboardingCompleted) {
                    OnboardingScreen(onFinish = { vm.completeOnboarding() })
                } else {
                    val navController = rememberNavController()
                    val backStackEntry by navController.currentBackStackEntryAsState()
                    val currentRoute = backStackEntry?.destination?.route.orEmpty()
                    val isPreviewScreen = currentRoute.contains("Preview")

                    Scaffold(
                        snackbarHost = { SnackbarHost(snackbarHostState) },
                        contentWindowInsets = WindowInsets(0, 0, 0, 0),
                        bottomBar = {
                            if (!isPreviewScreen) {
                                NavigationBar(
                                    containerColor = MaterialTheme.colorScheme.surface,
                                    tonalElevation = 0.dp
                                ) {
                                    NavigationBarItem(
                                        selected = currentRoute.endsWith("Home"),
                                        onClick = {
                                            navController.navigate(NexoRoute.Home) {
                                                popUpTo(NexoRoute.Home) { inclusive = false }
                                                launchSingleTop = true
                                            }
                                        },
                                        icon = { Icon(Icons.Outlined.Home, contentDescription = null) },
                                        label = { Text(stringResource(R.string.nav_home)) },
                                        modifier = Modifier.testTag("nav_home_tab")
                                    )
                                    NavigationBarItem(
                                        selected = currentRoute.endsWith("Files"),
                                        onClick = {
                                            navController.navigate(NexoRoute.Files) {
                                                popUpTo(NexoRoute.Home) { inclusive = false }
                                                launchSingleTop = true
                                            }
                                        },
                                        icon = { Icon(Icons.Outlined.Folder, contentDescription = null) },
                                        label = { Text(stringResource(R.string.nav_files)) },
                                        modifier = Modifier.testTag("nav_files_tab")
                                    )
                                    NavigationBarItem(
                                        selected = currentRoute.endsWith("Transfers"),
                                        onClick = {
                                            navController.navigate(NexoRoute.Transfers) {
                                                popUpTo(NexoRoute.Home) { inclusive = false }
                                                launchSingleTop = true
                                            }
                                        },
                                        icon = { Icon(Icons.Outlined.SwapVert, contentDescription = null) },
                                        label = { Text(stringResource(R.string.nav_transfers)) },
                                        modifier = Modifier.testTag("nav_transfers_tab")
                                    )
                                    NavigationBarItem(
                                        selected = currentRoute.endsWith("Settings"),
                                        onClick = {
                                            navController.navigate(NexoRoute.Settings) {
                                                popUpTo(NexoRoute.Home) { inclusive = false }
                                                launchSingleTop = true
                                            }
                                        },
                                        icon = { Icon(Icons.Outlined.Settings, contentDescription = null) },
                                        label = { Text(stringResource(R.string.nav_settings)) },
                                        modifier = Modifier.testTag("nav_settings_tab")
                                    )
                                }
                            }
                        }
                    ) { innerPadding ->
                        val showDiscovery = !preferences.featureDiscoveryCompleted
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(innerPadding)
                        ) {
                            NavHost(
                                navController = navController,
                                startDestination = NexoRoute.Home
                            ) {
                                composable<NexoRoute.Home> {
                                    HomeScreen(
                                        preferences = preferences,
                                        authState = authState,
                                        availablePeers = availablePeers,
                                        totalBytes = totalBytes,
                                        totalCount = totalCount,
                                        deviceStorage = deviceStorage,
                                        availableUpdate = availableUpdate,
                                        recentFiles = recentFiles,
                                        recentActivities = recentActivities,
                                        showDiscoveryBanner = showDiscovery && preferences.featureDiscoveryStep == 0,
                                        onDismissDiscovery = { vm.advanceFeatureDiscovery(0) },
                                        onSkipDiscovery = { vm.dismissFeatureDiscovery() },
                                        onSwitchPeer = { vm.switchPeer(it) },
                                        onOpenSearchInFiles = {
                                            navController.navigate(NexoRoute.Files) {
                                                launchSingleTop = true
                                            }
                                        },
                                        onOpenCategoryInFiles = { category ->
                                            vm.setCategoryFilter(category)
                                            navController.navigate(NexoRoute.Files) {
                                                launchSingleTop = true
                                            }
                                        },
                                        onOpenFilePreview = { fileId ->
                                            navController.navigate(NexoRoute.Preview(fileId))
                                        },
                                        onOpenSettings = {
                                            navController.navigate(NexoRoute.Settings) {
                                                launchSingleTop = true
                                            }
                                        },
                                        onOpenUpdateDialog = { vm.openAvailableUpdateDialog() },
                                        onDismissUpdateBanner = { vm.dismissAvailableUpdateBanner() },
                                        onEnsureThumbnail = { vm.ensureThumbnail(it) }
                                    )
                                }
                                composable<NexoRoute.Files> {
                                    FilesScreen(
                                        preferences = preferences,
                                        availablePeers = availablePeers,
                                        filterState = filesFilter,
                                        folders = filteredFolders,
                                        allFolders = allFolders,
                                        files = filteredFiles,
                                        allFilesForPeer = allFiles,
                                        trashedCount = trashedFiles.size,
                                        availableTags = availableTags,
                                        vaultUnlocked = vaultUnlocked,
                                        pendingUploadItems = pendingUploads,
                                        isSyncing = isSyncing,
                                        showDiscoveryBanner = showDiscovery && preferences.featureDiscoveryStep == 1,
                                        onDismissDiscovery = { vm.advanceFeatureDiscovery(1) },
                                        onSkipDiscovery = { vm.dismissFeatureDiscovery() },
                                        onSwitchPeer = { vm.switchPeer(it) },
                                        onSearchChange = { vm.setSearchQuery(it) },
                                        onCategoryChange = { vm.setCategoryFilter(it) },
                                        onSmartFilterChange = { vm.setSmartFilter(it) },
                                        onTagFilterChange = { vm.setTagFilter(it) },
                                        onSortChange = { vm.setSortOption(it) },
                                        onToggleGridMode = { vm.toggleGridMode() },
                                        onOpenFolder = { vm.openFolder(it) },
                                        onToggleVaultAccess = {
                                            if (vaultUnlocked) {
                                                vm.lockVaultSession()
                                            } else if (canBiometric && preferences.appLockEnabled) {
                                                BiometricHelper.authenticate(
                                                    activity = this@MainActivity,
                                                    title = promptTitle,
                                                    subtitle = promptSubtitle,
                                                    onSuccess = { vm.unlockVaultSession() },
                                                    onError = {}
                                                )
                                            } else {
                                                vm.unlockVaultSession()
                                            }
                                        },
                                        onToggleFileSelect = { vm.toggleFileSelection(it) },
                                        onClearSelection = { vm.clearFileSelection() },
                                        onOpenFilePreview = { fileId ->
                                            navController.navigate(NexoRoute.Preview(fileId))
                                        },
                                        onPrepareUploadUris = { vm.prepareUploadUris(it) },
                                        onClearPendingUploads = { vm.clearPendingUploadItems() },
                                        onStartUpload = { folderId, deleteOrig, skipDups ->
                                            vm.startUpload(folderId, deleteOrig, skipDups)
                                        },
                                        onCreateFolder = { name, color, isVault ->
                                            vm.createFolder(name, color, isVault)
                                        },
                                        onRenameFolder = { id, name -> vm.renameFolder(id, name) },
                                        onToggleFolderVault = { folder -> vm.toggleFolderVault(folder) },
                                        onDeleteFolder = { vm.deleteFolder(it) },
                                        onRenameFile = { id, name -> vm.renameFile(id, name) },
                                        onUpdateTags = { id, tags -> vm.updateTags(id, tags) },
                                        onMoveFile = { id, folderId -> vm.moveFile(id, folderId) },
                                        onMoveSelectedFiles = { vm.moveSelectedFiles(it) },
                                        onToggleFavorite = { vm.toggleFavorite(it) },
                                        onDownloadFile = { vm.downloadFile(it) },
                                        onRestoreFile = { vm.restoreFromTrash(it) },
                                        onEmptyTrash = { vm.emptyTrash() },
                                        onDeleteFile = { id, choice -> vm.deleteFile(id, choice) },
                                        onDeleteSelectedFiles = { vm.deleteSelectedFiles(it) },
                                        onSyncNow = { vm.syncCurrentPeer() },
                                        onEnsureThumbnail = { vm.ensureThumbnail(it) }
                                    )
                                }
                                composable<NexoRoute.Transfers> {
                                    TransfersScreen(
                                        transfers = transfers,
                                        showDiscoveryBanner = showDiscovery && preferences.featureDiscoveryStep == 2,
                                        onDismissDiscovery = { vm.advanceFeatureDiscovery(2) },
                                        onSkipDiscovery = { vm.dismissFeatureDiscovery() },
                                        onPause = { vm.pauseTransfer(it) },
                                        onResumeOrRetry = { vm.resumeOrRetryTransfer(it) },
                                        onCancel = { vm.cancelTransfer(it) },
                                        onClearFinished = { vm.clearFinishedTransfers() }
                                    )
                                }
                                composable<NexoRoute.Settings> {
                                    SettingsScreen(
                                        preferences = preferences,
                                        authState = authState,
                                        authError = authError,
                                        isAuthLoading = isAuthLoading,
                                        availablePeers = availablePeers,
                                        cacheSizeBytes = cacheSizeBytes,
                                        isCheckingUpdates = isCheckingUpdates,
                                        availableUpdate = availableUpdate,
                                        showDiscoveryBanner = showDiscovery && preferences.featureDiscoveryStep == 3,
                                        onDismissDiscovery = { vm.advanceFeatureDiscovery(3) },
                                        onSkipDiscovery = { vm.dismissFeatureDiscovery() },
                                        onSubmitPhone = { vm.submitPhone(it) },
                                        onSubmitCode = { vm.submitCode(it) },
                                        onSubmitPassword = { vm.submitPassword(it) },
                                        onLogout = { vm.logoutTelegram() },
                                        onSwitchPeer = { vm.switchPeer(it) },
                                        onSyncNow = { vm.syncCurrentPeer() },
                                        onBackupToSaved = { vm.backupToSavedMessages() },
                                        onRestoreFromSaved = { vm.restoreFromSavedMessages() },
                                        onAutoMetadataBackupChange = { vm.setAutoMetadataBackup(it) },
                                        onExportJson = { vm.exportBackupJson(it) },
                                        onImportJson = { vm.importBackupJson(it) },
                                        onSelectAutoBackupFolder = { uri, label ->
                                            vm.setAutoPhotoBackupFolder(uri, label)
                                        },
                                        onAutoPhotoBackupChange = { vm.setAutoPhotoBackupEnabled(it) },
                                        onAutoPhotoBackupWifiOnlyChange = { vm.setAutoPhotoBackupWifiOnly(it) },
                                        onAutoPhotoBackupDeleteOrigChange = { vm.setAutoPhotoBackupDeleteOriginal(it) },
                                        onTriggerAutoPhotoBackupNow = { vm.triggerAutoPhotoBackupNow() },
                                        onAppLockToggle = { enabled, pin -> vm.setAppLockEnabled(enabled, pin) },
                                        onClearCache = { vm.clearCache() },
                                        onMaxUploadLimitChange = { vm.setMaxUploadFileSizeBytes(it) },
                                        onThemeChange = { vm.setThemeMode(it) },
                                        onGridSizeChange = { vm.setGridSize(it) },
                                        onLanguageChange = { vm.setLanguage(it) },
                                        onAutoUpdateChange = { vm.setAutoUpdateEnabled(it) },
                                        onUpdateChannelChange = { vm.setUpdateChannel(it) },
                                        onCheckForUpdates = { vm.checkForUpdates(silent = false) },
                                        onBackgroundTransferChange = { vm.setBackgroundTransfer(it) },
                                        onNotificationsChange = { vm.setNotifications(it) },
                                        onAutoDownloadChange = { vm.setAutoDownload(it) },
                                        onConfirmDeleteChange = { vm.setConfirmBeforeDelete(it) },
                                        onReplayTutorial = { vm.replayTutorial() }
                                    )
                                }
                                composable<NexoRoute.Preview> { entry ->
                                    val route: NexoRoute.Preview = entry.toRoute()
                                    val previewPool = if (filteredFiles.any { it.clientFileId == route.clientFileId }) {
                                        filteredFiles
                                    } else {
                                        allFiles
                                    }
                                    FilePreviewScreen(
                                        files = previewPool,
                                        initialFileId = route.clientFileId,
                                        folders = allFolders,
                                        confirmBeforeDelete = preferences.confirmBeforeDelete,
                                        ensureLocalPreview = { vm.ensurePreviewLocalPath(it) },
                                        onBack = { navController.popBackStack() },
                                        onDownload = { vm.downloadFile(it) },
                                        onToggleFavorite = { vm.toggleFavorite(it) },
                                        onRename = { id, name -> vm.renameFile(id, name) },
                                        onUpdateTags = { id, tags -> vm.updateTags(id, tags) },
                                        onMove = { id, folderId -> vm.moveFile(id, folderId) },
                                        onDelete = { id, choice -> vm.deleteFile(id, choice) }
                                    )
                                }
                            }
                        }
                    }

                    updateCheckResult?.let { info ->
                        UpdateCheckDialog(
                            info = info,
                            onOpenRelease = { url ->
                                vm.dismissUpdateDialog()
                                runCatching {
                                    startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                                }
                            },
                            onDismiss = { vm.dismissUpdateDialog() }
                        )
                    }
                }
            }
        }
    }
}
