package com.nexo.cloud.an

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.SwapVert
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import android.Manifest
import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.IntentCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.navigation.toRoute
import com.nexo.cloud.an.core.model.SecureScreenMode
import com.nexo.cloud.an.core.model.TelegramAuthState
import com.nexo.cloud.an.core.model.TransferStatus
import com.nexo.cloud.an.core.security.BiometricHelper
import com.nexo.cloud.an.core.transfer.TransferUserNotice
import com.nexo.cloud.an.core.update.AppUpdateChecker
import com.nexo.cloud.an.core.util.BackgroundPermissionHelper
import com.nexo.cloud.an.ui.components.AppLockOverlayScreen
import com.nexo.cloud.an.ui.components.BackgroundPermissionPromptDialog
import com.nexo.cloud.an.ui.components.BackupPassphraseDialog
import com.nexo.cloud.an.ui.components.SharedInviteLinkDialog
import com.nexo.cloud.an.ui.components.UpdateCheckDialog
import com.nexo.cloud.an.ui.components.VaultPinFallbackDialog
import com.nexo.cloud.an.ui.screens.*
import com.nexo.cloud.an.ui.theme.NexoCloudTheme
import com.nexo.cloud.an.ui.viewmodel.MainViewModel
import java.io.File
import kotlinx.coroutines.flow.MutableStateFlow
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

    private val incomingSharedUris = MutableStateFlow<List<Uri>>(emptyList())

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        extractSharedUris(intent)?.let { incomingSharedUris.value = it }
    }

    private fun extractSharedUris(intent: Intent?): List<Uri>? {
        if (intent == null) return null
        val uris = LinkedHashSet<Uri>()
        when (intent.action) {
            Intent.ACTION_SEND -> {
                IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)?.let {
                    uris.add(it)
                }
            }
            Intent.ACTION_SEND_MULTIPLE -> {
                IntentCompat.getParcelableArrayListExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)?.forEach {
                    uris.add(it)
                }
            }
        }
        val clip = intent.clipData
        if (uris.isEmpty() && clip != null) {
            for (i in 0 until clip.itemCount) {
                clip.getItemAt(i)?.uri?.let { uris.add(it) }
            }
        }
        return uris.takeIf { it.isNotEmpty() }?.toList()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        extractSharedUris(intent)?.let { incomingSharedUris.value = it }
        setContent {
            val vm: MainViewModel = viewModel()
            val sharedUris by incomingSharedUris.collectAsStateWithLifecycle()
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
            val isNetworkAvailable by vm.isNetworkAvailable.collectAsStateWithLifecycle()
            val floodWaitUntilMs by vm.floodWaitUntilMs.collectAsStateWithLifecycle()
            val pinLockoutSec by vm.pinLockoutRemainingSec.collectAsStateWithLifecycle()
            val pendingUploads by vm.pendingUploadItems.collectAsStateWithLifecycle()
            val cacheSizeBytes by vm.cacheSizeBytes.collectAsStateWithLifecycle()
            val deviceStorage by vm.deviceStorage.collectAsStateWithLifecycle()
            val isCheckingUpdates by vm.isCheckingUpdates.collectAsStateWithLifecycle()
            val updateCheckResult by vm.updateCheckResult.collectAsStateWithLifecycle()
            val updateDownloadState by vm.updateDownloadState.collectAsStateWithLifecycle()
            val availableUpdate by vm.availableUpdate.collectAsStateWithLifecycle()
            val isRefreshingPeers by vm.isRefreshingPeers.collectAsStateWithLifecycle()
            val isCreatingChannel by vm.isCreatingChannel.collectAsStateWithLifecycle()
            val sharedInviteInfo by vm.sharedInviteInfo.collectAsStateWithLifecycle()

            val lifecycleOwner = LocalLifecycleOwner.current
            var hasNotifPerm by remember {
                mutableStateOf(BackgroundPermissionHelper.hasNotificationPermission(this@MainActivity))
            }
            var hasUnrestrictedBattery by remember {
                mutableStateOf(BackgroundPermissionHelper.isIgnoringBatteryOptimizations(this@MainActivity))
            }
            var showBackgroundPermDialog by remember { mutableStateOf(false) }
            var showVaultPinDialog by remember { mutableStateOf(false) }
            var pendingEncryptedBackupRaw by remember { mutableStateOf<String?>(null) }
            var pendingApkToInstall by remember { mutableStateOf<File?>(null) }

            DisposableEffect(lifecycleOwner) {
                val observer = LifecycleEventObserver { _, event ->
                    if (event == Lifecycle.Event.ON_RESUME) {
                        hasNotifPerm = BackgroundPermissionHelper.hasNotificationPermission(this@MainActivity)
                        hasUnrestrictedBattery = BackgroundPermissionHelper.isIgnoringBatteryOptimizations(this@MainActivity)
                    }
                }
                lifecycleOwner.lifecycle.addObserver(observer)
                onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
            }

            val notificationLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.RequestPermission()
            ) { granted ->
                hasNotifPerm = granted || BackgroundPermissionHelper.hasNotificationPermission(this@MainActivity)
            }

            val installPermissionLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.StartActivityForResult()
            ) {
                val apk = pendingApkToInstall
                pendingApkToInstall = null
                if (apk != null && AppUpdateChecker.canInstallPackages(this@MainActivity)) {
                    AppUpdateChecker.launchApkInstaller(this@MainActivity, apk)
                }
            }

            fun triggerApkInstall(apkFile: File) {
                if (AppUpdateChecker.canInstallPackages(this@MainActivity)) {
                    AppUpdateChecker.launchApkInstaller(this@MainActivity, apkFile)
                } else {
                    pendingApkToInstall = apkFile
                    Toast.makeText(
                        this@MainActivity,
                        getString(R.string.update_install_perm_needed),
                        Toast.LENGTH_LONG
                    ).show()
                    installPermissionLauncher.launch(
                        AppUpdateChecker.buildInstallPermissionIntent(this@MainActivity)
                    )
                }
            }

            val pendingDeleteQueue = remember {
                mutableStateListOf<TransferUserNotice.SourceDeleteRequiresPermission>()
            }
            var activeDeleteRequest by remember {
                mutableStateOf<TransferUserNotice.SourceDeleteRequiresPermission?>(null)
            }

            val sourceDeleteLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.StartIntentSenderForResult()
            ) { result ->
                val current = activeDeleteRequest
                activeDeleteRequest = null
                if (current != null) {
                    if (result.resultCode == Activity.RESULT_OK) {
                        if (current.retryDirectDeleteAfterGrant) {
                            vm.retryDeleteAfterSecurityGrant(current.uri)
                        }
                    } else {
                        vm.notifySourceDeleteBlocked(current.fileName, current.isReadOnlyPhotoPicker)
                    }
                }
            }

            LaunchedEffect(Unit) {
                vm.pendingSourceDeletes.collect { req ->
                    pendingDeleteQueue.add(req)
                }
            }

            LaunchedEffect(pendingDeleteQueue.size, activeDeleteRequest) {
                if (activeDeleteRequest == null && pendingDeleteQueue.isNotEmpty()) {
                    val next = pendingDeleteQueue.removeAt(0)
                    val sender = next.intentSender
                    if (sender != null) {
                        activeDeleteRequest = next
                        runCatching {
                            sourceDeleteLauncher.launch(IntentSenderRequest.Builder(sender).build())
                        }.onFailure {
                            activeDeleteRequest = null
                            vm.notifySourceDeleteBlocked(next.fileName, next.isReadOnlyPhotoPicker)
                        }
                    }
                }
            }

            val snackbarHostState = remember { SnackbarHostState() }
            LaunchedEffect(Unit) {
                vm.uiMessages.collect { msg ->
                    snackbarHostState.showSnackbar(msg)
                }
            }
            LaunchedEffect(Unit) {
                vm.undoEvents.collect { action ->
                    val res = snackbarHostState.showSnackbar(
                        message = action.message,
                        actionLabel = getString(R.string.undo_action),
                        duration = SnackbarDuration.Short
                    )
                    if (res == SnackbarResult.ActionPerformed) {
                        vm.performUndo(action)
                    }
                }
            }

            LaunchedEffect(preferences.onboardingCompleted, appLocked, preferences.autoUpdateEnabled) {
                if (preferences.onboardingCompleted && !appLocked && preferences.autoUpdateEnabled) {
                    vm.maybeRunAutoUpdateCheck()
                }
            }

            LaunchedEffect(
                preferences.onboardingCompleted,
                appLocked,
                preferences.backgroundPermissionPrompted
            ) {
                if (preferences.onboardingCompleted && !appLocked && !preferences.backgroundPermissionPrompted) {
                    val notifOk = BackgroundPermissionHelper.hasNotificationPermission(this@MainActivity)
                    val batteryOk = BackgroundPermissionHelper.isIgnoringBatteryOptimizations(this@MainActivity)
                    if (!notifOk && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    }
                    if (!notifOk || !batteryOk) {
                        showBackgroundPermDialog = true
                    }
                    vm.markBackgroundPermissionPrompted()
                }
            }

            val canBiometric = remember { BiometricHelper.canAuthenticateWithSystem(this@MainActivity) }
            val promptTitle = stringResource(R.string.app_lock_screen_title)
            val promptSubtitle = stringResource(R.string.app_lock_screen_desc)

            var isPreviewScreenState by remember { mutableStateOf(false) }
            val shouldSecureWindow = when (preferences.secureScreenMode) {
                SecureScreenMode.OFF -> false
                SecureScreenMode.VAULT_AND_PREVIEW -> appLocked || vaultUnlocked || isPreviewScreenState
                SecureScreenMode.WHOLE_APP -> true
            }
            LaunchedEffect(shouldSecureWindow) {
                if (shouldSecureWindow) {
                    window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
                } else {
                    window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
                }
            }

            NexoCloudTheme(themeMode = preferences.themeMode) {
                if (appLocked && preferences.appLockEnabled) {
                    AppLockOverlayScreen(
                        hasPinFallback = !preferences.appLockPinHash.isNullOrBlank(),
                        canUseBiometric = canBiometric,
                        lockoutRemainingSeconds = pinLockoutSec,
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
                    SideEffect { isPreviewScreenState = isPreviewScreen }
                    val activeTransferCount = remember(transfers) {
                        transfers.count {
                            it.status in listOf(
                                TransferStatus.QUEUED,
                                TransferStatus.RUNNING,
                                TransferStatus.PAUSED
                            )
                        }
                    }

                    val quickUploadPickerLauncher = rememberLauncherForActivityResult(
                        contract = ActivityResultContracts.PickMultipleVisualMedia()
                    ) { uris ->
                        if (uris.isNotEmpty()) {
                            vm.prepareUploadUris(uris)
                            navController.navigate(NexoRoute.Files) {
                                popUpTo(NexoRoute.Home) { inclusive = false }
                                launchSingleTop = true
                            }
                        }
                    }

                    LaunchedEffect(sharedUris) {
                        if (sharedUris.isNotEmpty()) {
                            val uris = sharedUris
                            incomingSharedUris.value = emptyList()
                            vm.prepareUploadUris(uris)
                            navController.navigate(NexoRoute.Files) {
                                popUpTo(NexoRoute.Home) { inclusive = false }
                                launchSingleTop = true
                            }
                        }
                    }

                    Scaffold(
                        snackbarHost = { SnackbarHost(snackbarHostState) },
                        contentWindowInsets = WindowInsets(0, 0, 0, 0),
                        bottomBar = {
                            if (!isPreviewScreen) {
                                Column {
                                    HorizontalDivider(
                                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)
                                    )
                                    NavigationBar(
                                        containerColor = MaterialTheme.colorScheme.surface,
                                        tonalElevation = 0.dp
                                    ) {
                                        val isHome = currentRoute.endsWith("Home")
                                        val isFiles = currentRoute.endsWith("Files")
                                        val isTransfers = currentRoute.endsWith("Transfers")
                                        val isSettings = currentRoute.endsWith("Settings")

                                        NavigationBarItem(
                                            selected = isHome,
                                            onClick = {
                                                navController.navigate(NexoRoute.Home) {
                                                    popUpTo(NexoRoute.Home) { inclusive = false }
                                                    launchSingleTop = true
                                                }
                                            },
                                            icon = {
                                                Icon(
                                                    if (isHome) Icons.Filled.Home else Icons.Outlined.Home,
                                                    contentDescription = null
                                                )
                                            },
                                            label = {
                                                Text(
                                                    text = stringResource(R.string.nav_home),
                                                    fontWeight = if (isHome) FontWeight.SemiBold else FontWeight.Medium
                                                )
                                            },
                                            modifier = Modifier.testTag("nav_home_tab")
                                        )
                                        NavigationBarItem(
                                            selected = isFiles,
                                            onClick = {
                                                navController.navigate(NexoRoute.Files) {
                                                    popUpTo(NexoRoute.Home) { inclusive = false }
                                                    launchSingleTop = true
                                                }
                                            },
                                            icon = {
                                                Icon(
                                                    if (isFiles) Icons.Filled.Folder else Icons.Outlined.Folder,
                                                    contentDescription = null
                                                )
                                            },
                                            label = {
                                                Text(
                                                    text = stringResource(R.string.nav_files),
                                                    fontWeight = if (isFiles) FontWeight.SemiBold else FontWeight.Medium
                                                )
                                            },
                                            modifier = Modifier.testTag("nav_files_tab")
                                        )
                                        NavigationBarItem(
                                            selected = isTransfers,
                                            onClick = {
                                                navController.navigate(NexoRoute.Transfers) {
                                                    popUpTo(NexoRoute.Home) { inclusive = false }
                                                    launchSingleTop = true
                                                }
                                            },
                                            icon = {
                                                BadgedBox(
                                                    badge = {
                                                        if (activeTransferCount > 0) {
                                                            Badge(
                                                                containerColor = MaterialTheme.colorScheme.primary,
                                                                contentColor = Color.White
                                                            ) {
                                                                Text(activeTransferCount.toString())
                                                            }
                                                        }
                                                    }
                                                ) {
                                                    Icon(
                                                        if (isTransfers) Icons.Filled.SwapVert else Icons.Outlined.SwapVert,
                                                        contentDescription = null
                                                    )
                                                }
                                            },
                                            label = {
                                                Text(
                                                    text = stringResource(R.string.nav_transfers),
                                                    fontWeight = if (isTransfers) FontWeight.SemiBold else FontWeight.Medium
                                                )
                                            },
                                            modifier = Modifier.testTag("nav_transfers_tab")
                                        )
                                        NavigationBarItem(
                                            selected = isSettings,
                                            onClick = {
                                                navController.navigate(NexoRoute.Settings) {
                                                    popUpTo(NexoRoute.Home) { inclusive = false }
                                                    launchSingleTop = true
                                                }
                                            },
                                            icon = {
                                                Icon(
                                                    if (isSettings) Icons.Filled.Settings else Icons.Outlined.Settings,
                                                    contentDescription = null
                                                )
                                            },
                                            label = {
                                                Text(
                                                    text = stringResource(R.string.nav_settings),
                                                    fontWeight = if (isSettings) FontWeight.SemiBold else FontWeight.Medium
                                                )
                                            },
                                            modifier = Modifier.testTag("nav_settings_tab")
                                        )
                                    }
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
                                        allFiles = allFiles,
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
                                        onEnsureThumbnail = { vm.ensureThumbnail(it) },
                                        isRefreshingPeers = isRefreshingPeers,
                                        isCreatingChannel = isCreatingChannel,
                                        onRefreshPeers = { vm.refreshPeers() },
                                        onCreatePrivateChannel = { title -> vm.createPrivateChannel(title) },
                                        onCreateSharedCloud = { title -> vm.createSharedCloudGroup(title) },
                                        onJoinSharedCloud = { link -> vm.joinSharedCloudByInviteLink(link) },
                                        onRequestInviteLink = { peer -> vm.requestInviteLink(peer.peerId, peer.title) },
                                        onInviteActiveSharedPeer = { vm.requestInviteLinkForActivePeer() },
                                        onQuickUploadClick = {
                                            quickUploadPickerLauncher.launch(
                                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)
                                            )
                                        }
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
                                            } else if (preferences.appLockEnabled) {
                                                if (canBiometric) {
                                                    BiometricHelper.authenticate(
                                                        activity = this@MainActivity,
                                                        title = promptTitle,
                                                        subtitle = promptSubtitle,
                                                        onSuccess = { vm.unlockVaultSession() },
                                                        onError = {
                                                            if (!preferences.appLockPinHash.isNullOrBlank()) {
                                                                showVaultPinDialog = true
                                                            }
                                                        }
                                                    )
                                                } else if (!preferences.appLockPinHash.isNullOrBlank()) {
                                                    showVaultPinDialog = true
                                                } else {
                                                    vm.unlockVaultSession()
                                                }
                                            } else {
                                                vm.unlockVaultSession()
                                            }
                                        },
                                        onToggleFileSelect = { vm.toggleFileSelection(it) },
                                        onToggleSelectAll = { vm.toggleSelectAll(it) },
                                        onClearSelection = { vm.clearFileSelection() },
                                        onOpenFilePreview = { fileId ->
                                            navController.navigate(NexoRoute.Preview(fileId))
                                        },
                                        onPrepareUploadUris = { vm.prepareUploadUris(it) },
                                        onClearPendingUploads = { vm.clearPendingUploadItems() },
                                        onStartUpload = { folderId, deleteOrig, skipDups, selectedCategories ->
                                            vm.startUpload(folderId, deleteOrig, skipDups, selectedCategories)
                                        },
                                        onCreateFolder = { name, color, isVault ->
                                            vm.createFolder(name, color, isVault)
                                        },
                                        onCreateFolderAndReturn = { name, parentId, color, isVault, cb ->
                                            vm.createFolderAndSelect(name, parentId, color, isVault, cb)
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
                                        onRestoreSelectedFiles = { vm.restoreSelectedFromTrash() },
                                        onEmptyTrash = { vm.emptyTrash() },
                                        onDeleteFile = { id, choice -> vm.deleteFile(id, choice) },
                                        onDeleteSelectedFiles = { vm.deleteSelectedFiles(it) },
                                        onSyncNow = { vm.syncCurrentPeer() },
                                        onFullRescan = { vm.syncCurrentPeer(fullRescan = true) },
                                        onEnsureThumbnail = { vm.ensureThumbnail(it) },
                                        isConnected = authState is TelegramAuthState.Connected,
                                        isRefreshingPeers = isRefreshingPeers,
                                        isCreatingChannel = isCreatingChannel,
                                        onRefreshPeers = { vm.refreshPeers() },
                                        onCreatePrivateChannel = { title -> vm.createPrivateChannel(title) },
                                        onCreateSharedCloud = { title -> vm.createSharedCloudGroup(title) },
                                        onJoinSharedCloud = { link -> vm.joinSharedCloudByInviteLink(link) },
                                        onRequestInviteLink = { peer -> vm.requestInviteLink(peer.peerId, peer.title) },
                                        onInviteActiveSharedPeer = { vm.requestInviteLinkForActivePeer() },
                                        onPublishSharedFolders = { vm.publishSharedMetadataForActivePeer() }
                                    )
                                }
                                composable<NexoRoute.Transfers> {
                                    TransfersScreen(
                                        transfers = transfers,
                                        isNetworkAvailable = isNetworkAvailable,
                                        floodWaitUntilMs = floodWaitUntilMs,
                                        showDiscoveryBanner = showDiscovery && preferences.featureDiscoveryStep == 2,
                                        onDismissDiscovery = { vm.advanceFeatureDiscovery(2) },
                                        onSkipDiscovery = { vm.dismissFeatureDiscovery() },
                                        onPause = { vm.pauseTransfer(it) },
                                        onResumeOrRetry = { vm.resumeOrRetryTransfer(it) },
                                        onPauseAll = { vm.pauseAllTransfers() },
                                        onRetryAllFailed = { vm.retryAllFailedTransfers() },
                                        onCancel = { vm.cancelTransfer(it) },
                                        onClearActive = { vm.clearActiveTransfers() },
                                        onClearCompleted = { vm.clearCompletedTransfers() },
                                        onClearFailed = { vm.clearFailedTransfers() },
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
                                        allFolders = allFolders,
                                        vaultUnlocked = vaultUnlocked,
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
                                        onExportJson = { uri, passphrase -> vm.exportBackupJson(uri, passphrase) },
                                        onImportJson = { uri ->
                                            vm.importBackupJson(uri) { raw -> pendingEncryptedBackupRaw = raw }
                                        },
                                        onSelectAutoBackupFolder = { uri, label ->
                                            vm.setAutoPhotoBackupFolder(uri, label)
                                        },
                                        onAutoPhotoBackupTargetFolderChange = { vm.setAutoPhotoBackupTargetFolderId(it) },
                                        onAutoPhotoBackupOrganizeByMonthChange = { vm.setAutoPhotoBackupOrganizeByMonth(it) },
                                        onAutoPhotoBackupRequireChargingChange = { vm.setAutoPhotoBackupRequireCharging(it) },
                                        onAutoPhotoBackupChange = { vm.setAutoPhotoBackupEnabled(it) },
                                        onAutoPhotoBackupWifiOnlyChange = { vm.setAutoPhotoBackupWifiOnly(it) },
                                        onAutoPhotoBackupDeleteOrigChange = { vm.setAutoPhotoBackupDeleteOriginal(it) },
                                        onAutoPhotoBackupFileTypesChange = { allTypes, categories ->
                                            vm.setAutoPhotoBackupFileTypes(allTypes, categories)
                                        },
                                        onTriggerAutoPhotoBackupNow = { vm.triggerAutoPhotoBackupNow() },
                                        onAppLockToggle = { enabled, pin -> vm.setAppLockEnabled(enabled, pin) },
                                        onSecureScreenModeChange = { vm.setSecureScreenMode(it) },
                                        onClearCache = { vm.clearCache() },
                                        onMaxUploadLimitChange = { vm.setMaxUploadFileSizeBytes(it) },
                                        onPreserveOriginalPhotoQualityChange = { vm.setPreserveOriginalPhotoQuality(it) },
                                        onTdlibCacheLimitChange = { vm.setTdlibCacheLimitMb(it) },
                                        onCreateFolderAndReturn = { name, parentId, color, isVault, cb ->
                                            vm.createFolderAndSelect(name, parentId, color, isVault, cb)
                                        },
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
                                        onReplayTutorial = { vm.replayTutorial() },
                                        isRefreshingPeers = isRefreshingPeers,
                                        isCreatingChannel = isCreatingChannel,
                                        onRefreshPeers = { vm.refreshPeers() },
                                        onCreatePrivateChannel = { title -> vm.createPrivateChannel(title) },
                                        onCreateSharedCloud = { title -> vm.createSharedCloudGroup(title) },
                                        onJoinSharedCloud = { link -> vm.joinSharedCloudByInviteLink(link) },
                                        onRequestInviteLink = { peer -> vm.requestInviteLink(peer.peerId, peer.title) },
                                        onInviteActiveSharedPeer = { vm.requestInviteLinkForActivePeer() },
                                        onPublishSharedFolders = { vm.publishSharedMetadataForActivePeer() }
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
                                        vaultUnlocked = vaultUnlocked,
                                        recentFolderIds = preferences.recentFolderIds,
                                        ensureLocalPreview = { file, forceRefresh ->
                                            vm.ensurePreviewLocalPath(file, forceRefresh)
                                        },
                                        onCreateFolder = { name, parentId, color, isVault, cb ->
                                            vm.createFolderAndSelect(name, parentId, color, isVault, cb)
                                        },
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

                    if (showVaultPinDialog) {
                        VaultPinFallbackDialog(
                            lockoutRemainingSeconds = pinLockoutSec,
                            onSubmitPin = { pin -> vm.verifyPinAndUnlockVault(pin) },
                            onDismiss = { showVaultPinDialog = false }
                        )
                    }

                    pendingEncryptedBackupRaw?.let { raw ->
                        BackupPassphraseDialog(
                            isExportMode = false,
                            onConfirm = { passphrase ->
                                vm.importBackupRaw(raw, passphrase)
                                pendingEncryptedBackupRaw = null
                            },
                            onDismiss = { pendingEncryptedBackupRaw = null }
                        )
                    }

                    updateCheckResult?.let { info ->
                        UpdateCheckDialog(
                            info = info,
                            downloadState = updateDownloadState,
                            onDownloadApkInApp = { vm.downloadUpdateApk(info) },
                            onCancelDownload = { vm.cancelUpdateDownload() },
                            onInstallApk = { apkFile -> triggerApkInstall(apkFile) },
                            onOpenRelease = { url ->
                                vm.dismissUpdateDialog()
                                runCatching {
                                    startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                                }
                            },
                            onDismiss = { vm.dismissUpdateDialog() }
                        )
                    }

                    if (showBackgroundPermDialog) {
                        BackgroundPermissionPromptDialog(
                            hasNotificationPermission = hasNotifPerm,
                            hasUnrestrictedBattery = hasUnrestrictedBattery,
                            onRequestNotification = {
                                if (!hasNotifPerm && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                    notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                } else {
                                    BackgroundPermissionHelper.openAppNotificationSettings(this@MainActivity)
                                }
                            },
                            onOpenBatterySettings = {
                                BackgroundPermissionHelper.openBatteryOptimizationSettings(this@MainActivity)
                            },
                            onDismiss = { showBackgroundPermDialog = false }
                        )
                    }

                    sharedInviteInfo?.let { invite ->
                        SharedInviteLinkDialog(
                            peerTitle = invite.peerTitle,
                            inviteLink = invite.inviteLink,
                            onCopy = {
                                val clipboard = getSystemService(ClipboardManager::class.java)
                                clipboard?.setPrimaryClip(ClipData.newPlainText("NexoCloud Invite", invite.inviteLink))
                                Toast.makeText(
                                    this@MainActivity,
                                    getString(R.string.shared_invite_copied),
                                    Toast.LENGTH_SHORT
                                ).show()
                                vm.dismissInviteDialog()
                            },
                            onShare = {
                                val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_TEXT, invite.inviteLink)
                                }
                                runCatching {
                                    startActivity(Intent.createChooser(shareIntent, invite.peerTitle))
                                }
                                vm.dismissInviteDialog()
                            },
                            onDismiss = { vm.dismissInviteDialog() }
                        )
                    }
                }
            }
        }
    }
}
