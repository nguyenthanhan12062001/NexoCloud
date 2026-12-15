package com.nexo.cloud.an.core.transfer

import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.nexo.cloud.an.MainActivity
import com.nexo.cloud.an.NexoCloudApp
import com.nexo.cloud.an.R
import com.nexo.cloud.an.core.data.local.TransferTaskEntity
import com.nexo.cloud.an.core.model.TransferStatus
import com.nexo.cloud.an.core.util.BackgroundPermissionHelper
import com.nexo.cloud.an.ui.util.Formatters
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

class TransferForegroundService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var observerJob: Job? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val app = applicationContext as? NexoCloudApp
        if (intent?.action == ACTION_PAUSE_ALL) {
            app?.transferManager?.pauseAllActiveTasks()
            stopSelfSafely()
            return START_NOT_STICKY
        }

        val initialNotification = buildNotification(
            activeCount = 1,
            currentFile = null,
            percent = 0,
            indeterminate = true,
            speedBytesPerSec = 0L
        )
        startForegroundSafely(initialNotification)

        if (observerJob == null && app != null) {
            observerJob = serviceScope.launch {
                app.database.transferDao().observeAll().collectLatest { tasks ->
                    val running = tasks.filter { it.status == TransferStatus.RUNNING }
                    val queued = tasks.filter { it.status == TransferStatus.QUEUED }
                    val active = running + queued
                    if (active.isEmpty()) {
                        stopSelfSafely()
                        return@collectLatest
                    }
                    val totalBytes = active.sumOf { it.totalBytes.coerceAtLeast(0L) }
                    val doneBytes = active.sumOf { it.bytesTransferred.coerceAtLeast(0L) }
                    val percent = if (totalBytes > 0L) {
                        ((doneBytes * 100L) / totalBytes).toInt().coerceIn(0, 100)
                    } else {
                        0
                    }
                    val speed = running.sumOf { it.speedBytesPerSec.coerceAtLeast(0L) }
                    val etaSeconds = if (speed > 0L && totalBytes > doneBytes) {
                        (totalBytes - doneBytes) / speed
                    } else {
                        0L
                    }
                    val leadTask = running.firstOrNull() ?: queued.firstOrNull()
                    val updated = buildNotification(
                        activeCount = active.size,
                        currentFile = leadTask,
                        percent = percent,
                        indeterminate = totalBytes <= 0L,
                        speedBytesPerSec = speed,
                        etaSeconds = etaSeconds
                    )
                    val manager = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                    manager?.notify(NOTIFICATION_ID, updated)
                }
            }
        }

        return START_NOT_STICKY
    }

    override fun onTimeout(startId: Int, fgsType: Int) {
        val app = applicationContext as? NexoCloudApp
        app?.transferManager?.pauseAllActiveTasks()
        stopSelfSafely()
    }

    private fun startForegroundSafely(notification: Notification) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun stopSelfSafely() {
        observerJob?.cancel()
        observerJob = null
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun buildNotification(
        activeCount: Int,
        currentFile: TransferTaskEntity?,
        percent: Int,
        indeterminate: Boolean,
        speedBytesPerSec: Long,
        etaSeconds: Long = 0L
    ): Notification {
        BackgroundPermissionHelper.ensureTransferNotificationChannel(this)

        val openAppIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val contentPendingIntent = PendingIntent.getActivity(
            this,
            100,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val pauseIntent = Intent(this, TransferForegroundService::class.java).apply {
            action = ACTION_PAUSE_ALL
        }
        val pausePendingIntent = PendingIntent.getService(
            this,
            101,
            pauseIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val title = getString(R.string.transfer_notif_title, activeCount)
        val contentText = when {
            currentFile == null -> getString(R.string.transfer_notif_preparing)
            currentFile.status == TransferStatus.RUNNING -> {
                val speed = Formatters.formatSpeed(speedBytesPerSec)
                val eta = Formatters.formatEta(etaSeconds)
                buildList {
                    add(currentFile.fileName)
                    add("$percent%")
                    if (speed.isNotEmpty()) add(speed)
                    if (eta.isNotEmpty()) add("~$eta")
                }.joinToString(" • ")
            }
            else -> "${currentFile.fileName} • ${getString(R.string.transfer_queued)}"
        }

        return NotificationCompat.Builder(this, BackgroundPermissionHelper.CHANNEL_ID_TRANSFERS)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(contentText)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setProgress(100, percent, indeterminate)
            .setContentIntent(contentPendingIntent)
            .addAction(0, getString(R.string.transfer_pause_all), pausePendingIntent)
            .build()
    }

    override fun onDestroy() {
        serviceScope.cancel()
        super.onDestroy()
    }

    companion object {
        private const val NOTIFICATION_ID = 4301
        private const val ACTION_START = "com.nexo.cloud.an.action.START_TRANSFER_SERVICE"
        private const val ACTION_PAUSE_ALL = "com.nexo.cloud.an.action.PAUSE_ALL_TRANSFERS"

        fun start(context: Context) {
            val intent = Intent(context, TransferForegroundService::class.java).apply {
                action = ACTION_START
            }
            runCatching {
                ContextCompat.startForegroundService(context, intent)
            }
        }
    }
}
