package com.nexo.cloud.an.core.transfer

import android.app.RecoverableSecurityException
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.IntentSender
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.DocumentsContract
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.webkit.MimeTypeMap
import androidx.documentfile.provider.DocumentFile
import com.nexo.cloud.an.R
import com.nexo.cloud.an.core.data.local.ActivityDao
import com.nexo.cloud.an.core.data.local.ActivityEntity
import com.nexo.cloud.an.core.data.local.AutoBackupRecordDao
import com.nexo.cloud.an.core.data.local.AutoBackupRecordEntity
import com.nexo.cloud.an.core.data.local.FileDao
import com.nexo.cloud.an.core.data.local.FileEntity
import com.nexo.cloud.an.core.data.local.FolderDao
import com.nexo.cloud.an.core.data.local.TransferDao
import com.nexo.cloud.an.core.data.local.TransferTaskEntity
import com.nexo.cloud.an.core.data.preferences.AppPreferences
import com.nexo.cloud.an.core.data.preferences.SettingsStore
import com.nexo.cloud.an.core.model.LinkStatus
import com.nexo.cloud.an.core.model.TransferStatus
import com.nexo.cloud.an.core.model.TransferType
import com.nexo.cloud.an.core.telegram.TdLibTelegramGateway
import com.nexo.cloud.an.core.telegram.TelegramFloodWaitException
import com.nexo.cloud.an.core.telegram.TelegramGateway
import com.nexo.cloud.an.core.util.HashUtils
import com.nexo.cloud.an.core.util.ThumbnailHelper
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger

sealed interface TransferUserNotice {
    data class SourceDeleteRequiresPermission(
        val uri: Uri,
        val fileName: String,
        val intentSender: IntentSender? = null,
        val retryDirectDeleteAfterGrant: Boolean = false,
        val isReadOnlyPhotoPicker: Boolean = false
    ) : TransferUserNotice
    data class Info(val message: String) : TransferUserNotice
}

class TransferManager(
    private val context: Context,
    private val gateway: TelegramGateway,
    private val fileDao: FileDao,
    private val folderDao: FolderDao,
    private val transferDao: TransferDao,
    private val activityDao: ActivityDao,
    private val autoBackupRecordDao: AutoBackupRecordDao,
    private val settingsStore: SettingsStore
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val concurrencyLimit = Semaphore(2)
    private val activeJobs = ConcurrentHashMap<String, Job>()
    private val lastProgressTick = ConcurrentHashMap<Int, Pair<Long, Long>>() // tdFileId -> (timeMs, bytes)
    private val networkInterruptedTaskIds = ConcurrentHashMap.newKeySet<String>()
    private val floodResumeJobs = ConcurrentHashMap<String, Job>()
    private val completedSinceOptimize = AtomicInteger(0)

    private val _notices = MutableSharedFlow<TransferUserNotice>(extraBufferCapacity = 16)
    val notices: SharedFlow<TransferUserNotice> = _notices.asSharedFlow()

    private val _floodWaitUntilMs = MutableStateFlow(0L)
    val floodWaitUntilMs: StateFlow<Long> = _floodWaitUntilMs.asStateFlow()

    private val connectivityManager =
        context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
    private val _isNetworkAvailable = MutableStateFlow(checkCurrentNetworkAvailable())
    val isNetworkAvailable: StateFlow<Boolean> = _isNetworkAvailable.asStateFlow()

    init {
        registerNetworkObserver()

        // Track real-time TDLib upload/download bytes & speed per tdFileId
        scope.launch {
            gateway.fileProgressEvents.collect { event ->
                val activeTasks = transferDao.getByStatuses(listOf(TransferStatus.RUNNING))
                val matching = activeTasks.filter { it.telegramFileId == event.telegramFileId && event.telegramFileId != 0 }
                if (matching.isEmpty()) return@collect

                val now = System.currentTimeMillis()
                val prev = lastProgressTick[event.telegramFileId]
                val speed = if (prev != null && now - prev.first > 200L) {
                    val dtSec = (now - prev.first) / 1000.0
                    val dBytes = (event.transferredBytes - prev.second).coerceAtLeast(0L)
                    (dBytes / dtSec).toLong()
                } else {
                    0L
                }
                if (prev == null || now - prev.first > 200L) {
                    lastProgressTick[event.telegramFileId] = now to event.transferredBytes
                }

                for (task in matching) {
                    val total = if (event.totalBytes > 0L) event.totalBytes else task.totalBytes
                    transferDao.updateProgress(
                        taskId = task.taskId,
                        status = task.status,
                        bytes = event.transferredBytes.coerceAtMost(maxOf(total, event.transferredBytes)),
                        total = total,
                        speed = if (speed > 0L) speed else task.speedBytesPerSec,
                        error = null,
                        updatedAt = now
                    )
                }
            }
        }
    }

    data class UploadItemInput(
        val uri: Uri,
        val sha256: String? = null
    )

    suspend fun enqueueUploads(
        peerId: Long,
        uris: List<Uri>,
        folderId: String?,
        deleteOriginalAfterUpload: Boolean,
        skipDuplicates: Boolean = false,
        maxUploadFileSizeBytes: Long = AppPreferences.TELEGRAM_MAX_UPLOAD_BYTES,
        isAutoBackup: Boolean = false
    ) {
        enqueueUploadItems(
            peerId = peerId,
            items = uris.map { UploadItemInput(it, null) },
            folderId = folderId,
            deleteOriginalAfterUpload = deleteOriginalAfterUpload,
            skipDuplicates = skipDuplicates,
            maxUploadFileSizeBytes = maxUploadFileSizeBytes,
            isAutoBackup = isAutoBackup
        )
    }

    suspend fun enqueueUploadItems(
        peerId: Long,
        items: List<UploadItemInput>,
        folderId: String?,
        deleteOriginalAfterUpload: Boolean,
        skipDuplicates: Boolean = false,
        maxUploadFileSizeBytes: Long = AppPreferences.TELEGRAM_MAX_UPLOAD_BYTES,
        isAutoBackup: Boolean = false
    ) {
        val prefs = settingsStore.preferences.first()
        val maxCeiling = if (prefs.isTelegramPremium || gateway.isPremiumUser.value) {
            AppPreferences.TELEGRAM_PREMIUM_MAX_UPLOAD_BYTES
        } else {
            AppPreferences.TELEGRAM_MAX_UPLOAD_BYTES
        }
        val effectiveLimit = maxUploadFileSizeBytes.coerceIn(10L * 1024L * 1024L, maxCeiling)
        var rejectedOversize = 0
        var queuedAny = false

        withContext(Dispatchers.IO) {
            for (item in items) {
                val uri = item.uri
                val meta = resolveUriMetadata(uri)
                if (meta.sizeBytes > effectiveLimit) {
                    rejectedOversize++
                    continue
                }
                val taskId = UUID.randomUUID().toString()
                val now = System.currentTimeMillis()
                val task = TransferTaskEntity(
                    taskId = taskId,
                    type = TransferType.UPLOAD,
                    clientFileId = null,
                    telegramPeerId = peerId,
                    telegramMessageId = 0L,
                    telegramFileId = 0,
                    fileName = meta.fileName,
                    mimeType = meta.mimeType,
                    folderId = folderId,
                    sourceUriString = uri.toString(),
                    stagingFilePath = null,
                    deleteOriginalAfterUpload = deleteOriginalAfterUpload,
                    status = TransferStatus.QUEUED,
                    bytesTransferred = 0L,
                    totalBytes = meta.sizeBytes.coerceAtLeast(0L),
                    speedBytesPerSec = 0L,
                    errorMessage = null,
                    createdAt = now,
                    updatedAt = now,
                    sha256 = item.sha256,
                    isAutoBackup = isAutoBackup,
                    skipDuplicates = skipDuplicates
                )
                transferDao.upsert(task)
                launchUploadJob(taskId)
                queuedAny = true
            }
        }
        if (queuedAny) {
            TransferForegroundService.start(context)
        }

        if (rejectedOversize > 0) {
            _notices.emit(TransferUserNotice.Info("Skipped $rejectedOversize file(s) exceeding upload size limit"))
        }
    }

    suspend fun enqueueDownload(
        clientFileId: String,
        saveToUserDownloads: Boolean = true
    ): Result<String> {
        val record = fileDao.getById(clientFileId)
            ?: return Result.failure(IllegalStateException("File record not found"))
        if (record.linkStatus == LinkStatus.MISSING_ON_CLOUD) {
            return Result.failure(IllegalStateException("Original message is no longer available on Telegram"))
        }

        val taskId = UUID.randomUUID().toString()
        val now = System.currentTimeMillis()
        val task = TransferTaskEntity(
            taskId = taskId,
            type = TransferType.DOWNLOAD,
            clientFileId = record.clientFileId,
            telegramPeerId = record.telegramPeerId,
            telegramMessageId = record.telegramMessageId,
            telegramFileId = record.telegramFileId,
            fileName = record.fileName,
            mimeType = record.mimeType,
            status = TransferStatus.QUEUED,
            bytesTransferred = 0L,
            totalBytes = record.fileSize,
            createdAt = now,
            updatedAt = now
        )
        transferDao.upsert(task)
        launchDownloadJob(taskId, saveToUserDownloads)
        TransferForegroundService.start(context)
        return Result.success(taskId)
    }

    fun pauseTask(taskId: String) {
        scope.launch {
            val task = transferDao.getById(taskId) ?: return@launch
            floodResumeJobs.remove(taskId)?.cancel()
            activeJobs.remove(taskId)?.cancel()
            if (task.telegramFileId != 0) {
                if (task.type == TransferType.DOWNLOAD) {
                    gateway.cancelTelegramDownload(task.telegramFileId)
                } else {
                    gateway.cancelTelegramUpload(task.telegramFileId, task.telegramPeerId, task.telegramMessageId)
                }
            }
            transferDao.updateProgress(
                taskId = taskId,
                status = TransferStatus.PAUSED,
                bytes = task.bytesTransferred,
                total = task.totalBytes,
                speed = 0L,
                error = null,
                updatedAt = System.currentTimeMillis()
            )
        }
    }

    fun resumeOrRetryTask(taskId: String) {
        scope.launch {
            val task = transferDao.getById(taskId) ?: return@launch
            networkInterruptedTaskIds.remove(taskId)
            floodResumeJobs.remove(taskId)?.cancel()
            transferDao.updateProgress(
                taskId = taskId,
                status = TransferStatus.QUEUED,
                bytes = task.bytesTransferred,
                total = task.totalBytes,
                speed = 0L,
                error = null,
                updatedAt = System.currentTimeMillis()
            )
            if (task.type == TransferType.UPLOAD) {
                launchUploadJob(taskId)
            } else {
                launchDownloadJob(taskId, saveToUserDownloads = true)
            }
            TransferForegroundService.start(context)
        }
    }

    fun pauseAllActiveTasks() {
        scope.launch {
            val active = transferDao.getByStatuses(listOf(TransferStatus.RUNNING, TransferStatus.QUEUED))
            for (task in active) {
                floodResumeJobs.remove(task.taskId)?.cancel()
                activeJobs.remove(task.taskId)?.cancel()
                if (task.telegramFileId != 0) {
                    if (task.type == TransferType.DOWNLOAD) {
                        gateway.cancelTelegramDownload(task.telegramFileId)
                    } else {
                        gateway.cancelTelegramUpload(task.telegramFileId, task.telegramPeerId, task.telegramMessageId)
                    }
                }
                transferDao.updateProgress(
                    taskId = task.taskId,
                    status = TransferStatus.PAUSED,
                    bytes = task.bytesTransferred,
                    total = task.totalBytes,
                    speed = 0L,
                    error = null,
                    updatedAt = System.currentTimeMillis()
                )
            }
        }
    }

    fun retryAllFailedTasks() {
        scope.launch {
            val failed = transferDao.getByStatuses(listOf(TransferStatus.FAILED, TransferStatus.CANCELLED))
            if (failed.isEmpty()) return@launch
            for (task in failed) {
                networkInterruptedTaskIds.remove(task.taskId)
                floodResumeJobs.remove(task.taskId)?.cancel()
                transferDao.updateProgress(
                    taskId = task.taskId,
                    status = TransferStatus.QUEUED,
                    bytes = task.bytesTransferred,
                    total = task.totalBytes,
                    speed = 0L,
                    error = null,
                    updatedAt = System.currentTimeMillis()
                )
                if (task.type == TransferType.UPLOAD) {
                    launchUploadJob(task.taskId)
                } else {
                    launchDownloadJob(task.taskId, saveToUserDownloads = true)
                }
            }
            TransferForegroundService.start(context)
        }
    }

    fun cancelTask(taskId: String) {
        scope.launch {
            val task = transferDao.getById(taskId) ?: return@launch
            networkInterruptedTaskIds.remove(taskId)
            floodResumeJobs.remove(taskId)?.cancel()
            activeJobs.remove(taskId)?.cancel()
            if (task.telegramFileId != 0) {
                if (task.type == TransferType.DOWNLOAD) {
                    gateway.cancelTelegramDownload(task.telegramFileId)
                } else {
                    gateway.cancelTelegramUpload(task.telegramFileId, task.telegramPeerId, task.telegramMessageId)
                }
            }
            task.stagingFilePath?.let { runCatching { File(it).delete() } }
            transferDao.updateProgress(
                taskId = taskId,
                status = TransferStatus.CANCELLED,
                bytes = task.bytesTransferred,
                total = task.totalBytes,
                speed = 0L,
                error = null,
                updatedAt = System.currentTimeMillis()
            )
        }
    }

    suspend fun clearActiveTasks() {
        transferDao.clearActive()
    }

    suspend fun clearCompletedTasks() {
        transferDao.clearCompleted()
    }

    suspend fun clearFailedTasks() {
        networkInterruptedTaskIds.clear()
        transferDao.clearFailed()
    }

    suspend fun clearFinishedTasks() {
        transferDao.clearFinished()
    }

    private fun checkCurrentNetworkAvailable(): Boolean {
        val cm = connectivityManager ?: return true
        val active = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(active) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    private fun registerNetworkObserver() {
        val cm = connectivityManager ?: return
        runCatching {
            cm.registerDefaultNetworkCallback(object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) {
                    val wasOffline = !_isNetworkAvailable.value
                    _isNetworkAvailable.value = true
                    if (wasOffline) {
                        autoRetryNetworkInterruptedTasks()
                    }
                }

                override fun onLost(network: Network) {
                    _isNetworkAvailable.value = checkCurrentNetworkAvailable()
                }
            })
        }
    }

    private fun autoRetryNetworkInterruptedTasks() {
        scope.launch {
            val toRetry = networkInterruptedTaskIds.toList()
            if (toRetry.isEmpty()) return@launch
            var retriedAny = false
            for (taskId in toRetry) {
                val task = transferDao.getById(taskId)
                if (task != null && task.status == TransferStatus.FAILED) {
                    networkInterruptedTaskIds.remove(taskId)
                    transferDao.updateProgress(
                        taskId = taskId,
                        status = TransferStatus.QUEUED,
                        bytes = task.bytesTransferred,
                        total = task.totalBytes,
                        speed = 0L,
                        error = null,
                        updatedAt = System.currentTimeMillis()
                    )
                    if (task.type == TransferType.UPLOAD) {
                        launchUploadJob(taskId)
                    } else {
                        launchDownloadJob(taskId, saveToUserDownloads = true)
                    }
                    retriedAny = true
                } else {
                    networkInterruptedTaskIds.remove(taskId)
                }
            }
            if (retriedAny) {
                TransferForegroundService.start(context)
            }
        }
    }

    private suspend fun waitForFloodWaitIfActive() {
        while (true) {
            val now = System.currentTimeMillis()
            val until = _floodWaitUntilMs.value
            if (until <= now) {
                if (until != 0L) _floodWaitUntilMs.value = 0L
                break
            }
            delay(minOf(1000L, until - now))
        }
    }

    private suspend fun handleFloodWaitException(task: TransferTaskEntity, ex: TelegramFloodWaitException) {
        val waitSec = ex.waitSeconds.coerceIn(5, 3600)
        val untilMs = System.currentTimeMillis() + waitSec * 1000L
        _floodWaitUntilMs.value = maxOf(_floodWaitUntilMs.value, untilMs)
        val msg = context.getString(R.string.flood_wait_paused, waitSec)
        _notices.emit(TransferUserNotice.Info(msg))
        transferDao.updateRetryMetadata(task.taskId, untilMs, task.retryCount + 1, System.currentTimeMillis())
        transferDao.updateProgress(
            taskId = task.taskId,
            status = TransferStatus.PAUSED,
            bytes = task.bytesTransferred,
            total = task.totalBytes,
            speed = 0L,
            error = msg,
            updatedAt = System.currentTimeMillis()
        )
        // Schedule automatic resume right after FloodWait expires
        floodResumeJobs[task.taskId]?.cancel()
        floodResumeJobs[task.taskId] = scope.launch {
            delay(waitSec * 1000L + 500L)
            if (_floodWaitUntilMs.value <= System.currentTimeMillis()) {
                _floodWaitUntilMs.value = 0L
            }
            val latest = transferDao.getById(task.taskId)
            if (latest != null && latest.status == TransferStatus.PAUSED) {
                resumeOrRetryTask(task.taskId)
            }
        }
    }

    private fun isNetworkError(err: Throwable?, message: String?): Boolean {
        if (!_isNetworkAvailable.value) return true
        if (err is java.net.UnknownHostException ||
            err is java.io.InterruptedIOException ||
            err is java.net.SocketTimeoutException ||
            err is java.net.ConnectException
        ) {
            return true
        }
        val msg = (message ?: err?.message).orEmpty().lowercase()
        return msg.contains("network") ||
            msg.contains("timeout") ||
            msg.contains("timed out") ||
            msg.contains("connection") ||
            msg.contains("unreachable") ||
            msg.contains("host")
    }

    private fun launchUploadJob(taskId: String) {
        val job = scope.launch {
            waitForFloodWaitIfActive()
            concurrencyLimit.withPermit {
                try {
                    var task = transferDao.getById(taskId) ?: return@withPermit
                    if (task.status == TransferStatus.CANCELLED || task.status == TransferStatus.PAUSED) {
                        return@withPermit
                    }

                    val prefs = settingsStore.preferences.first()
                    val maxCeiling = if (prefs.isTelegramPremium || gateway.isPremiumUser.value) {
                        AppPreferences.TELEGRAM_PREMIUM_MAX_UPLOAD_BYTES
                    } else {
                        AppPreferences.TELEGRAM_MAX_UPLOAD_BYTES
                    }
                    val effectiveLimit = prefs.maxUploadFileSizeBytes.coerceIn(10L * 1024L * 1024L, maxCeiling)

                    // Lazy staging: keep only active concurrent uploads (<= 2) in cacheDir/upload_staging
                    val existingStaging = task.stagingFilePath?.let { File(it) }?.takeIf { it.exists() && it.length() > 0L }
                    val stagingFile = existingStaging ?: run {
                        val srcStr = task.sourceUriString
                        if (srcStr.isNullOrBlank()) null else copyUriToStaging(Uri.parse(srcStr), taskId, task.fileName)
                    }
                    if (stagingFile == null || !stagingFile.exists()) {
                        transferDao.updateProgress(
                            taskId, TransferStatus.FAILED, 0L, task.totalBytes, 0L,
                            "Unable to read source file", System.currentTimeMillis()
                        )
                        return@withPermit
                    }

                    val actualSize = stagingFile.length()
                    if (actualSize > effectiveLimit) {
                        runCatching { stagingFile.delete() }
                        transferDao.updateProgress(
                            taskId, TransferStatus.FAILED, 0L, actualSize, 0L,
                            "File exceeds upload size limit", System.currentTimeMillis()
                        )
                        return@withPermit
                    }

                    val computedSha = task.sha256 ?: HashUtils.sha256File(stagingFile)
                    if (task.skipDuplicates && computedSha != null) {
                        val dupInLibrary = fileDao.findBySha256(task.telegramPeerId, computedSha).isNotEmpty()
                        val dupInAutoBackup = task.isAutoBackup &&
                            !task.sourceUriString.isNullOrBlank() &&
                            autoBackupRecordDao.countExisting(task.telegramPeerId, task.sourceUriString!!, computedSha) > 0
                        if (dupInLibrary || dupInAutoBackup) {
                            runCatching { stagingFile.delete() }
                            if (task.isAutoBackup && !task.sourceUriString.isNullOrBlank()) {
                                val docLastMod = runCatching {
                                    DocumentFile.fromSingleUri(context, Uri.parse(task.sourceUriString))?.lastModified() ?: 0L
                                }.getOrDefault(0L)
                                autoBackupRecordDao.upsert(
                                    AutoBackupRecordEntity(
                                        docUri = task.sourceUriString!!,
                                        sha256 = computedSha,
                                        telegramPeerId = task.telegramPeerId,
                                        backedUpAt = System.currentTimeMillis(),
                                        fileSize = actualSize,
                                        lastModified = docLastMod
                                    )
                                )
                            } else {
                                _notices.emit(TransferUserNotice.Info("Skipped duplicate: ${task.fileName}"))
                            }
                            transferDao.deleteById(taskId)
                            return@withPermit
                        }
                    }

                    val totalBytesForTask = if (actualSize > 0L) actualSize else task.totalBytes
                    task = task.copy(
                        stagingFilePath = stagingFile.absolutePath,
                        totalBytes = totalBytesForTask,
                        sha256 = computedSha,
                        status = TransferStatus.RUNNING,
                        errorMessage = null,
                        updatedAt = System.currentTimeMillis()
                    )
                    transferDao.upsert(task)

                    val stagingPath = stagingFile.absolutePath
                    val newClientFileId = UUID.randomUUID().toString()
                    val localThumb = ThumbnailHelper.generateThumbnailJpeg(
                        context = context,
                        sourceFile = stagingFile,
                        mimeType = task.mimeType,
                        fileName = task.fileName,
                        cacheKey = newClientFileId
                    )

                    val uploadResult = gateway.uploadMediaToPeer(
                        peerId = task.telegramPeerId,
                        localPath = stagingPath,
                        fileName = task.fileName,
                        mimeType = task.mimeType,
                        thumbPath = localThumb?.path,
                        thumbWidth = localThumb?.width,
                        thumbHeight = localThumb?.height,
                        durationSec = localThumb?.durationSec,
                        sendPhotosAsDocument = prefs.preserveOriginalPhotoQuality,
                        onTdFileAssigned = { tdFileId ->
                            scope.launch {
                                transferDao.updateTelegramFileId(taskId, tdFileId, System.currentTimeMillis())
                            }
                        }
                    )

                    if (uploadResult.isFailure) {
                        val ex = uploadResult.exceptionOrNull()
                        if (ex is TelegramFloodWaitException) {
                            val current = transferDao.getById(taskId) ?: task
                            handleFloodWaitException(current, ex)
                            return@withPermit
                        }
                        val rawErr = ex?.message ?: "Upload failed"
                        val netErr = isNetworkError(ex, rawErr)
                        if (netErr) networkInterruptedTaskIds.add(taskId)
                        val err = if (netErr) context.getString(R.string.transfer_error_network) else rawErr
                        transferDao.updateProgress(
                            taskId, TransferStatus.FAILED, task.bytesTransferred, task.totalBytes, 0L,
                            err, System.currentTimeMillis()
                        )
                        return@withPermit
                    }

                    // Mandatory: commit Room FileEntity ONLY after Telegram confirms permanent message
                    val uploaded = uploadResult.getOrThrow()
                    val finalSize = if (uploaded.finalFileSize > 0L) uploaded.finalFileSize else task.totalBytes

                    // Validate target folder wasn't deleted during a long upload
                    var resolvedFolderId = task.folderId
                    if (!resolvedFolderId.isNullOrBlank()) {
                        val folder = folderDao.getById(resolvedFolderId)
                        if (folder == null || folder.telegramPeerId != uploaded.telegramPeerId) {
                            resolvedFolderId = null
                            _notices.emit(TransferUserNotice.Info(context.getString(R.string.transfer_folder_missing_fallback)))
                        }
                    }

                    val existingByRef = fileDao.getByTelegramRef(uploaded.telegramPeerId, uploaded.telegramMessageId)
                    val targetClientFileId = existingByRef?.clientFileId ?: newClientFileId
                    val safeThumbPath = localThumb?.path
                        ?: uploaded.localPathIfCached?.takeIf { !it.contains("upload_staging") && File(it).exists() }
                        ?: existingByRef?.thumbnailCachePath

                    val entity = FileEntity(
                        clientFileId = targetClientFileId,
                        telegramPeerId = uploaded.telegramPeerId,
                        telegramMessageId = uploaded.telegramMessageId,
                        telegramFileId = uploaded.telegramFileId,
                        fileName = task.fileName,
                        originalFileName = task.fileName,
                        mimeType = task.mimeType,
                        fileSize = finalSize,
                        category = TdLibTelegramGateway.categorizeFile(task.fileName, task.mimeType),
                        folderId = resolvedFolderId,
                        isFavorite = existingByRef?.isFavorite ?: false,
                        tagsCsv = existingByRef?.tagsCsv ?: "",
                        uploadedAt = uploaded.uploadedAtMillis,
                        durationSec = uploaded.durationSec ?: localThumb?.durationSec,
                        width = uploaded.width ?: localThumb?.width,
                        height = uploaded.height ?: localThumb?.height,
                        thumbnailCachePath = safeThumbPath,
                        localFilePath = existingByRef?.localFilePath,
                        isUserDownloaded = existingByRef?.isUserDownloaded ?: false,
                        linkStatus = LinkStatus.LINKED,
                        sha256 = task.sha256
                    )
                    fileDao.upsert(entity)

                    // Record Auto-Backup completion ONLY AFTER Telegram + Room both succeeded
                    if (task.isAutoBackup && !task.sourceUriString.isNullOrBlank() && !task.sha256.isNullOrBlank()) {
                        val docLastMod = runCatching {
                            DocumentFile.fromSingleUri(context, Uri.parse(task.sourceUriString))?.lastModified() ?: 0L
                        }.getOrDefault(0L)
                        autoBackupRecordDao.upsert(
                            AutoBackupRecordEntity(
                                docUri = task.sourceUriString!!,
                                sha256 = task.sha256!!,
                                telegramPeerId = uploaded.telegramPeerId,
                                backedUpAt = System.currentTimeMillis(),
                                fileSize = finalSize,
                                lastModified = docLastMod
                            )
                        )
                    }

                    if (entity.thumbnailCachePath == null && uploaded.thumbnailFileId != null && uploaded.thumbnailFileId != 0) {
                        scope.launch {
                            gateway.downloadTelegramFile(uploaded.thumbnailFileId, priority = 8).onSuccess { path ->
                                fileDao.updateThumbnailCache(targetClientFileId, path)
                            }
                        }
                    }

                    // Clean up staging copy
                    runCatching { stagingFile.delete() }

                    // Optional safe original deletion ONLY AFTER Telegram + Room both succeeded
                    if (task.deleteOriginalAfterUpload && !task.sourceUriString.isNullOrBlank()) {
                        tryDeleteSourceUri(Uri.parse(task.sourceUriString!!), task.fileName)
                    }

                    transferDao.upsert(
                        task.copy(
                            clientFileId = targetClientFileId,
                            telegramMessageId = uploaded.telegramMessageId,
                            telegramFileId = uploaded.telegramFileId,
                            folderId = resolvedFolderId,
                            stagingFilePath = null,
                            status = TransferStatus.COMPLETED,
                            bytesTransferred = finalSize,
                            totalBytes = finalSize,
                            speedBytesPerSec = 0L,
                            errorMessage = null,
                            updatedAt = System.currentTimeMillis()
                        )
                    )

                    activityDao.insert(
                        ActivityEntity(
                            activityId = UUID.randomUUID().toString(),
                            telegramPeerId = uploaded.telegramPeerId,
                            title = "Uploaded: ${task.fileName}",
                            type = "UPLOAD",
                            timestamp = System.currentTimeMillis()
                        )
                    )
                    maybeOptimizeTdLibCache(prefs)
                } catch (e: Throwable) {
                    if (e is CancellationException) throw e
                    val currentTask = transferDao.getById(taskId)
                    if (e is TelegramFloodWaitException && currentTask != null) {
                        handleFloodWaitException(currentTask, e)
                        return@withPermit
                    }
                    val bytes = currentTask?.bytesTransferred ?: 0L
                    val total = currentTask?.totalBytes ?: 1L
                    val netErr = isNetworkError(e, e.message)
                    if (netErr) networkInterruptedTaskIds.add(taskId)
                    val err = if (netErr) {
                        context.getString(R.string.transfer_error_network)
                    } else {
                        e.message ?: "Upload failed"
                    }
                    transferDao.updateProgress(
                        taskId, TransferStatus.FAILED, bytes, total, 0L,
                        err, System.currentTimeMillis()
                    )
                }
            }
        }
        activeJobs[taskId] = job
    }

    private fun launchDownloadJob(taskId: String, saveToUserDownloads: Boolean) {
        val job = scope.launch {
            waitForFloodWaitIfActive()
            concurrencyLimit.withPermit {
                try {
                    val task = transferDao.getById(taskId) ?: return@withPermit
                    if (task.status == TransferStatus.CANCELLED || task.status == TransferStatus.PAUSED) {
                        return@withPermit
                    }
                    val clientFileId = task.clientFileId
                    val record = clientFileId?.let { fileDao.getById(it) }
                    if (record == null) {
                        transferDao.updateProgress(
                            taskId, TransferStatus.FAILED, 0L, task.totalBytes, 0L,
                            "File metadata missing", System.currentTimeMillis()
                        )
                        return@withPermit
                    }

                    val prefs = settingsStore.preferences.first()
                    transferDao.updateProgress(
                        taskId, TransferStatus.RUNNING, task.bytesTransferred, record.fileSize, 0L, null, System.currentTimeMillis()
                    )

                    // Mandatory: verify exact message (telegramPeerId + telegramMessageId) and extract media
                    val remoteRes = gateway.retrieveMessageMedia(record.telegramPeerId, record.telegramMessageId)
                    if (remoteRes.isFailure) {
                        val ex = remoteRes.exceptionOrNull()
                        if (ex is TelegramFloodWaitException) {
                            handleFloodWaitException(task, ex)
                            return@withPermit
                        }
                        val netErr = isNetworkError(ex, ex?.message)
                        if (netErr) {
                            networkInterruptedTaskIds.add(taskId)
                            transferDao.updateProgress(
                                taskId, TransferStatus.FAILED, task.bytesTransferred, record.fileSize, 0L,
                                context.getString(R.string.transfer_error_network), System.currentTimeMillis()
                            )
                        } else {
                            fileDao.updateLinkStatus(record.clientFileId, LinkStatus.MISSING_ON_CLOUD)
                            transferDao.updateProgress(
                                taskId, TransferStatus.FAILED, 0L, record.fileSize, 0L,
                                "Source message unavailable on Telegram", System.currentTimeMillis()
                            )
                        }
                        return@withPermit
                    }

                    val remote = remoteRes.getOrThrow()
                    transferDao.updateTelegramFileId(taskId, remote.telegramFileId, System.currentTimeMillis())

                    val dlRes = gateway.downloadTelegramFile(remote.telegramFileId, priority = 32)
                    if (dlRes.isFailure) {
                        val ex = dlRes.exceptionOrNull()
                        if (ex is TelegramFloodWaitException) {
                            handleFloodWaitException(task, ex)
                            return@withPermit
                        }
                        val rawErr = ex?.message ?: "Download failed"
                        val netErr = isNetworkError(ex, rawErr)
                        if (netErr) networkInterruptedTaskIds.add(taskId)
                        val err = if (netErr) context.getString(R.string.transfer_error_network) else rawErr
                        transferDao.updateProgress(
                            taskId, TransferStatus.FAILED, task.bytesTransferred, record.fileSize, 0L,
                            err, System.currentTimeMillis()
                        )
                        return@withPermit
                    }

                    val tdCachedPath = dlRes.getOrThrow()
                    val finalLocalPath = if (saveToUserDownloads) {
                        exportToDownloadsAndCache(File(tdCachedPath), record.fileName, record.mimeType)
                    } else {
                        tdCachedPath
                    }

                    fileDao.updateLocalFile(
                        clientFileId = record.clientFileId,
                        localPath = finalLocalPath,
                        isUserDownloaded = saveToUserDownloads
                    )
                    if (record.thumbnailCachePath.isNullOrBlank() || !File(record.thumbnailCachePath).exists()) {
                        ThumbnailHelper.generateThumbnailJpeg(
                            context = context,
                            sourceFile = File(finalLocalPath),
                            mimeType = record.mimeType,
                            fileName = record.fileName,
                            cacheKey = record.clientFileId
                        )?.let { thumb ->
                            fileDao.updateThumbnailCache(record.clientFileId, thumb.path)
                        }
                    }
                    if (record.sha256 == null) {
                        HashUtils.sha256File(File(finalLocalPath))?.let { computed ->
                            fileDao.updateSha256(record.clientFileId, computed)
                        }
                    }
                    fileDao.updateLinkStatus(record.clientFileId, LinkStatus.LINKED)

                    val doneSize = maxOf(record.fileSize, File(finalLocalPath).length())
                    transferDao.updateProgress(
                        taskId, TransferStatus.COMPLETED, doneSize, doneSize, 0L, null, System.currentTimeMillis()
                    )

                    if (saveToUserDownloads) {
                        activityDao.insert(
                            ActivityEntity(
                                activityId = UUID.randomUUID().toString(),
                                telegramPeerId = record.telegramPeerId,
                                title = "Downloaded: ${record.fileName}",
                                type = "DOWNLOAD",
                                timestamp = System.currentTimeMillis()
                            )
                        )
                    }
                    maybeOptimizeTdLibCache(prefs)
                } catch (e: Throwable) {
                    if (e is CancellationException) throw e
                    val currentTask = transferDao.getById(taskId)
                    if (e is TelegramFloodWaitException && currentTask != null) {
                        handleFloodWaitException(currentTask, e)
                        return@withPermit
                    }
                    val bytes = currentTask?.bytesTransferred ?: 0L
                    val total = currentTask?.totalBytes ?: 1L
                    val netErr = isNetworkError(e, e.message)
                    if (netErr) networkInterruptedTaskIds.add(taskId)
                    val err = if (netErr) {
                        context.getString(R.string.transfer_error_network)
                    } else {
                        e.message ?: "Download failed"
                    }
                    transferDao.updateProgress(
                        taskId, TransferStatus.FAILED, bytes, total, 0L,
                        err, System.currentTimeMillis()
                    )
                }
            }
        }
        activeJobs[taskId] = job
    }

    private fun maybeOptimizeTdLibCache(prefs: AppPreferences) {
        if (completedSinceOptimize.incrementAndGet() % 5 == 0) {
            scope.launch {
                val limitBytes = prefs.tdlibCacheLimitMb.toLong() * 1024L * 1024L
                gateway.optimizeStorage(limitBytes)
            }
        }
    }

    private data class UriMeta(val fileName: String, val mimeType: String?, val sizeBytes: Long)

    private fun resolveUriMetadata(uri: Uri): UriMeta {
        var name = "file_${System.currentTimeMillis()}"
        var size = 0L
        val mime = context.contentResolver.getType(uri)
        context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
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
        return UriMeta(name, mime, size)
    }

    private fun copyUriToStaging(uri: Uri, taskId: String, fileName: String): File? {
        return runCatching {
            val dir = File(context.cacheDir, "upload_staging").apply { mkdirs() }
            val safeName = fileName.replace(Regex("[^a-zA-Z0-9._-]"), "_")
            val target = File(dir, "${taskId}_$safeName")
            context.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(target).use { output ->
                    input.copyTo(output)
                }
            } ?: return null
            target
        }.getOrNull()
    }

    private fun exportToDownloadsAndCache(
        sourceFile: File,
        displayFileName: String,
        mimeType: String?
    ): String {
        val safeName = displayFileName.replace(Regex("[/\\\\]"), "_")
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            runCatching {
                val values = ContentValues().apply {
                    put(MediaStore.Downloads.DISPLAY_NAME, safeName)
                    put(MediaStore.Downloads.MIME_TYPE, mimeType ?: "application/octet-stream")
                    put(MediaStore.Downloads.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/NexoCloud")
                    put(MediaStore.Downloads.IS_PENDING, 1)
                }
                val resolver = context.contentResolver
                val itemUri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                if (itemUri != null) {
                    resolver.openOutputStream(itemUri)?.use { out ->
                        FileInputStream(sourceFile).use { input ->
                            input.copyTo(out)
                        }
                    }
                    values.clear()
                    values.put(MediaStore.Downloads.IS_PENDING, 0)
                    resolver.update(itemUri, values, null, null)
                }
            }
            // Keep app-accessible cached path so preview, FileProvider share, and delete-local stay functional
            if (sourceFile.exists()) return sourceFile.absolutePath
        }

        val baseDir = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)
            ?: File(context.filesDir, "downloads")
        val nexoDir = File(baseDir, "NexoCloud").apply { mkdirs() }
        var target = File(nexoDir, safeName)
        if (target.exists()) {
            val stem = safeName.substringBeforeLast('.')
            val ext = safeName.substringAfterLast('.', "")
            val suffix = System.currentTimeMillis().toString().takeLast(4)
            target = if (ext.isNotEmpty()) File(nexoDir, "${stem}_$suffix.$ext") else File(nexoDir, "${stem}_$suffix")
        }
        sourceFile.copyTo(target, overwrite = true)
        return target.absolutePath
    }

    private suspend fun tryDeleteSourceUri(uri: Uri, fileName: String) {
        val deletedByDocs = runCatching {
            if (DocumentsContract.isDocumentUri(context, uri)) {
                DocumentsContract.deleteDocument(context.contentResolver, uri)
            } else {
                false
            }
        }.getOrDefault(false)
        if (deletedByDocs) return

        val mediaUri = resolveMediaStoreUri(context, uri)
        val deleteTarget = mediaUri ?: uri

        var recoverableSender: IntentSender? = null
        val deletedDirectly = try {
            context.contentResolver.delete(deleteTarget, null, null) > 0
        } catch (sec: SecurityException) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && sec is RecoverableSecurityException) {
                recoverableSender = sec.userAction.actionIntent.intentSender
            }
            false
        } catch (_: Throwable) {
            false
        }
        if (deletedDirectly) return

        if (recoverableSender != null) {
            _notices.emit(
                TransferUserNotice.SourceDeleteRequiresPermission(
                    uri = deleteTarget,
                    fileName = fileName,
                    intentSender = recoverableSender,
                    retryDirectDeleteAfterGrant = true,
                    isReadOnlyPhotoPicker = false
                )
            )
            return
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && mediaUri != null) {
            val deleteIntentSender = runCatching {
                MediaStore.createDeleteRequest(context.contentResolver, listOf(mediaUri)).intentSender
            }.getOrNull()
            if (deleteIntentSender != null) {
                _notices.emit(
                    TransferUserNotice.SourceDeleteRequiresPermission(
                        uri = mediaUri,
                        fileName = fileName,
                        intentSender = deleteIntentSender,
                        retryDirectDeleteAfterGrant = false,
                        isReadOnlyPhotoPicker = false
                    )
                )
                return
            }
        }

        _notices.emit(
            TransferUserNotice.SourceDeleteRequiresPermission(
                uri = uri,
                fileName = fileName,
                intentSender = null,
                retryDirectDeleteAfterGrant = false,
                isReadOnlyPhotoPicker = isReadOnlyPhotoPickerUri(uri)
            )
        )
    }

    companion object {
        const val TELEGRAM_MAX_FILE_BYTES = AppPreferences.TELEGRAM_MAX_UPLOAD_BYTES
        const val TELEGRAM_PREMIUM_MAX_FILE_BYTES = AppPreferences.TELEGRAM_PREMIUM_MAX_UPLOAD_BYTES

        fun isReadOnlyPhotoPickerUri(uri: Uri): Boolean {
            return uri.authority == MediaStore.AUTHORITY &&
                uri.pathSegments.firstOrNull()?.startsWith("picker") == true
        }

        fun resolveMediaStoreUri(context: Context, uri: Uri): Uri? {
            if (uri.authority == MediaStore.AUTHORITY) {
                return if (isReadOnlyPhotoPickerUri(uri)) null else uri
            }
            if (uri.authority == "com.android.providers.media.documents" && DocumentsContract.isDocumentUri(context, uri)) {
                val docId = runCatching { DocumentsContract.getDocumentId(uri) }.getOrNull() ?: return null
                val parts = docId.split(":")
                if (parts.size == 2) {
                    val id = parts[1].toLongOrNull() ?: return null
                    return when (parts[0]) {
                        "image" -> ContentUris.withAppendedId(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, id)
                        "video" -> ContentUris.withAppendedId(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, id)
                        "audio" -> ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, id)
                        else -> null
                    }
                }
            }
            return null
        }
    }
}
