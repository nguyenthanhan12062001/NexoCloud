package com.nexo.cloud.an.core.backup

import android.content.Context
import android.content.pm.ServiceInfo
import android.net.Uri
import android.os.Build
import androidx.documentfile.provider.DocumentFile
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.ForegroundInfo
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.nexo.cloud.an.NexoCloudApp
import com.nexo.cloud.an.R
import com.nexo.cloud.an.core.data.local.FolderDao
import com.nexo.cloud.an.core.data.local.FolderEntity
import com.nexo.cloud.an.core.data.preferences.AppPreferences
import com.nexo.cloud.an.core.model.MediaCategory
import com.nexo.cloud.an.core.model.TelegramAuthState
import com.nexo.cloud.an.core.model.TransferStatus
import com.nexo.cloud.an.core.telegram.TdLibTelegramGateway
import com.nexo.cloud.an.core.util.BackgroundPermissionHelper
import com.nexo.cloud.an.core.util.HashUtils
import kotlinx.coroutines.flow.first
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import java.util.concurrent.TimeUnit

class AutoBackupWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext as? NexoCloudApp ?: return Result.failure()
        val prefs = app.settingsStore.preferences.first()
        if (!prefs.autoPhotoBackupEnabled && inputData.getBoolean(KEY_MANUAL_TRIGGER, false).not()) {
            return Result.success()
        }
        val treeUriStr = prefs.autoPhotoBackupFolderUri ?: return Result.success()
        val peerId = prefs.activePeerId
        if (peerId == 0L || app.telegramGateway.authState.value !is TelegramAuthState.Connected) {
            return Result.retry()
        }

        if (prefs.backgroundTransferEnabled && BackgroundPermissionHelper.hasNotificationPermission(applicationContext)) {
            runCatching { setForeground(createForegroundInfo()) }
        }

        val treeDoc = DocumentFile.fromTreeUri(applicationContext, Uri.parse(treeUriStr))
            ?: return Result.failure()
        if (!treeDoc.canRead()) {
            return Result.failure()
        }

        val folderDao = app.database.folderDao()
        val backupDao = app.database.autoBackupRecordDao()
        val transferDao = app.database.transferDao()

        val maxCeiling = if (prefs.isTelegramPremium) {
            AppPreferences.TELEGRAM_PREMIUM_MAX_UPLOAD_BYTES
        } else {
            AppPreferences.TELEGRAM_MAX_UPLOAD_BYTES
        }
        val maxLimit = prefs.maxUploadFileSizeBytes.coerceAtMost(maxCeiling)

        // Validate base target virtual folder still exists for this peer
        val baseTargetFolderId = prefs.autoPhotoBackupTargetFolderId
            ?.let { id -> folderDao.getById(id)?.takeIf { it.telegramPeerId == peerId }?.folderId }

        val activeUris = transferDao.getByStatuses(
            listOf(TransferStatus.QUEUED, TransferStatus.RUNNING, TransferStatus.PAUSED)
        ).mapNotNull { it.sourceUriString }.toHashSet()

        val groupedUploads = LinkedHashMap<String?, MutableList<Uri>>()
        val visitedDirs = HashSet<String>()
        val dirQueue = ArrayDeque<Pair<DocumentFile, Int>>()
        dirQueue.add(treeDoc to 0)

        while (dirQueue.isNotEmpty()) {
            val (dir, depth) = dirQueue.removeFirst()
            val dirUriKey = dir.uri.toString()
            if (!visitedDirs.add(dirUriKey)) continue

            for (doc in dir.listFiles()) {
                val name = doc.name.orEmpty()
                if (doc.isDirectory) {
                    if (depth < MAX_BACKUP_SUBFOLDER_DEPTH && !name.startsWith(".")) {
                        dirQueue.add(doc to (depth + 1))
                    }
                    continue
                }
                if (!doc.isFile) continue

                val docSize = doc.length()
                if (docSize <= 0L || docSize > maxLimit) continue
                val mime = doc.type
                if (!matchesBackupCategories(
                        fileName = name,
                        mimeType = mime,
                        allTypes = prefs.autoPhotoBackupAllTypes,
                        selectedCategories = prefs.autoPhotoBackupCategories
                    )
                ) {
                    continue
                }

                val uriStr = doc.uri.toString()
                if (activeUris.contains(uriStr)) continue
                val docModified = doc.lastModified()

                // Fast skip already-backed-up items when metadata matches; TransferManager performs
                // lazy SHA-256 deduplication per file right before uploading.
                val cachedRecord = backupDao.getByDocUri(uriStr)
                if (cachedRecord != null &&
                    cachedRecord.telegramPeerId == peerId &&
                    docSize > 0L &&
                    docModified > 0L &&
                    cachedRecord.fileSize == docSize &&
                    cachedRecord.lastModified == docModified
                ) {
                    continue
                }

                val destFolderId = if (prefs.autoPhotoBackupOrganizeByMonth) {
                    resolveOrCreateMonthlyFolderId(
                        folderDao = folderDao,
                        peerId = peerId,
                        parentFolderId = baseTargetFolderId,
                        timestampMs = if (docModified > 0L) docModified else System.currentTimeMillis()
                    )
                } else {
                    baseTargetFolderId
                }

                groupedUploads.getOrPut(destFolderId) { mutableListOf() }.add(doc.uri)
                activeUris.add(uriStr)
            }
        }

        for ((targetFolderId, uris) in groupedUploads) {
            if (uris.isNotEmpty()) {
                // AutoBackupRecordEntity is recorded in TransferManager ONLY after upload reaches COMPLETED
                app.transferManager.enqueueUploads(
                    peerId = peerId,
                    uris = uris,
                    folderId = targetFolderId,
                    deleteOriginalAfterUpload = prefs.autoPhotoBackupDeleteOriginal,
                    skipDuplicates = true,
                    maxUploadFileSizeBytes = maxLimit,
                    isAutoBackup = true
                )
            }
        }
        app.settingsStore.setAutoPhotoBackupLastRunAt(System.currentTimeMillis())
        return Result.success()
    }

    private suspend fun resolveOrCreateMonthlyFolderId(
        folderDao: FolderDao,
        peerId: Long,
        parentFolderId: String?,
        timestampMs: Long
    ): String {
        val date = Date(timestampMs)
        val yearName = SimpleDateFormat("yyyy", Locale.US).format(date)
        val monthName = SimpleDateFormat("yyyy-MM", Locale.US).format(date)
        val existingFolders = folderDao.getFoldersForPeerSnapshot(peerId)

        val yearFolder = existingFolders.firstOrNull {
            it.parentFolderId == parentFolderId && it.folderName == yearName && !it.isVault
        } ?: FolderEntity(
            folderId = UUID.randomUUID().toString(),
            telegramPeerId = peerId,
            folderName = yearName,
            parentFolderId = parentFolderId,
            colorKey = "blue",
            createdAt = System.currentTimeMillis(),
            isVault = false
        ).also { folderDao.upsert(it) }

        val monthFolder = existingFolders.firstOrNull {
            it.parentFolderId == yearFolder.folderId && it.folderName == monthName && !it.isVault
        } ?: FolderEntity(
            folderId = UUID.randomUUID().toString(),
            telegramPeerId = peerId,
            folderName = monthName,
            parentFolderId = yearFolder.folderId,
            colorKey = "blue",
            createdAt = System.currentTimeMillis(),
            isVault = false
        ).also { folderDao.upsert(it) }

        return monthFolder.folderId
    }

    private fun createForegroundInfo(): ForegroundInfo {
        val notification = BackgroundPermissionHelper.buildBackgroundTransferNotification(
            context = applicationContext,
            title = applicationContext.getString(R.string.auto_backup_notif_title),
            text = applicationContext.getString(R.string.auto_backup_notif_text)
        )
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ForegroundInfo(
                FOREGROUND_NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
            )
        } else {
            ForegroundInfo(FOREGROUND_NOTIFICATION_ID, notification)
        }
    }

    companion object {
        private const val FOREGROUND_NOTIFICATION_ID = 4201
        private const val MAX_BACKUP_SUBFOLDER_DEPTH = 4
        const val KEY_MANUAL_TRIGGER = "manual_trigger"
        private const val PERIODIC_WORK_NAME = "nexocloud_auto_photo_backup_periodic"
        private const val IMMEDIATE_WORK_NAME = "nexocloud_auto_photo_backup_now"

        fun matchesBackupCategories(
            fileName: String,
            mimeType: String?,
            allTypes: Boolean,
            selectedCategories: Set<MediaCategory>
        ): Boolean {
            if (allTypes) return true
            val effectiveSet = selectedCategories.ifEmpty { setOf(MediaCategory.PHOTO, MediaCategory.VIDEO) }
            val category = TdLibTelegramGateway.categorizeFile(fileName, mimeType)
            return effectiveSet.contains(category)
        }

        fun syncSchedule(
            context: Context,
            enabled: Boolean,
            wifiOnly: Boolean,
            requireCharging: Boolean = false
        ) {
            val wm = WorkManager.getInstance(context)
            if (!enabled) {
                wm.cancelUniqueWork(PERIODIC_WORK_NAME)
                return
            }
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(if (wifiOnly) NetworkType.UNMETERED else NetworkType.CONNECTED)
                .setRequiresCharging(requireCharging)
                .build()
            val request = PeriodicWorkRequestBuilder<AutoBackupWorker>(15, TimeUnit.MINUTES)
                .setConstraints(constraints)
                .build()
            wm.enqueueUniquePeriodicWork(
                PERIODIC_WORK_NAME,
                ExistingPeriodicWorkPolicy.UPDATE,
                request
            )
        }

        fun triggerNow(
            context: Context,
            wifiOnly: Boolean,
            requireCharging: Boolean = false
        ) {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(if (wifiOnly) NetworkType.UNMETERED else NetworkType.CONNECTED)
                .setRequiresCharging(requireCharging)
                .build()
            val data = androidx.work.workDataOf(KEY_MANUAL_TRIGGER to true)
            val request = OneTimeWorkRequestBuilder<AutoBackupWorker>()
                .setConstraints(constraints)
                .setInputData(data)
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork(
                IMMEDIATE_WORK_NAME,
                ExistingWorkPolicy.REPLACE,
                request
            )
        }
    }
}
