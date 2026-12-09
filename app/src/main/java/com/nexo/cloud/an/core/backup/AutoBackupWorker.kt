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
import com.nexo.cloud.an.core.data.local.AutoBackupRecordEntity
import com.nexo.cloud.an.core.model.TelegramAuthState
import com.nexo.cloud.an.core.util.BackgroundPermissionHelper
import com.nexo.cloud.an.core.util.HashUtils
import kotlinx.coroutines.flow.first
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

        val fileDao = app.database.fileDao()
        val backupDao = app.database.autoBackupRecordDao()
        val maxLimit = prefs.maxUploadFileSizeBytes.coerceAtMost(
            com.nexo.cloud.an.core.transfer.TransferManager.TELEGRAM_MAX_FILE_BYTES
        )
        val urisToUpload = mutableListOf<Uri>()
        val backedUpRecords = mutableListOf<AutoBackupRecordEntity>()

        for (doc in treeDoc.listFiles()) {
            if (!doc.isFile) continue
            if (doc.length() > maxLimit) continue
            val mime = doc.type.orEmpty()
            val name = doc.name.orEmpty()
            val isMedia = mime.startsWith("image/") || mime.startsWith("video/") ||
                name.endsWith(".jpg", true) || name.endsWith(".jpeg", true) ||
                name.endsWith(".png", true) || name.endsWith(".webp", true) ||
                name.endsWith(".mp4", true) || name.endsWith(".mov", true)
            if (!isMedia) continue

            val uriStr = doc.uri.toString()
            val sha = HashUtils.sha256Uri(applicationContext.contentResolver, doc.uri) ?: continue
            val alreadyBackedUp = backupDao.countExisting(peerId, uriStr, sha) > 0
            val alreadyInLibrary = fileDao.findBySha256(peerId, sha).isNotEmpty()
            if (alreadyBackedUp || alreadyInLibrary) continue

            urisToUpload.add(doc.uri)
            backedUpRecords.add(
                AutoBackupRecordEntity(
                    docUri = uriStr,
                    sha256 = sha,
                    telegramPeerId = peerId,
                    backedUpAt = System.currentTimeMillis()
                )
            )
            // Cap batch per run to avoid overwhelming memory/queue
            if (urisToUpload.size >= 15) break
        }

        if (urisToUpload.isNotEmpty()) {
            app.transferManager.enqueueUploads(
                peerId = peerId,
                uris = urisToUpload,
                folderId = null,
                deleteOriginalAfterUpload = prefs.autoPhotoBackupDeleteOriginal,
                skipDuplicates = true,
                maxUploadFileSizeBytes = maxLimit
            )
            backedUpRecords.forEach { backupDao.upsert(it) }
        }
        app.settingsStore.setAutoPhotoBackupLastRunAt(System.currentTimeMillis())
        return Result.success()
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
        const val KEY_MANUAL_TRIGGER = "manual_trigger"
        private const val PERIODIC_WORK_NAME = "nexocloud_auto_photo_backup_periodic"
        private const val IMMEDIATE_WORK_NAME = "nexocloud_auto_photo_backup_now"

        fun syncSchedule(context: Context, enabled: Boolean, wifiOnly: Boolean) {
            val wm = WorkManager.getInstance(context)
            if (!enabled) {
                wm.cancelUniqueWork(PERIODIC_WORK_NAME)
                return
            }
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(if (wifiOnly) NetworkType.UNMETERED else NetworkType.CONNECTED)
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

        fun triggerNow(context: Context, wifiOnly: Boolean) {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(if (wifiOnly) NetworkType.UNMETERED else NetworkType.CONNECTED)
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
