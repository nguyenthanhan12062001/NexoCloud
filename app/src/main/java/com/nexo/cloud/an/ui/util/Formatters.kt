package com.nexo.cloud.an.ui.util

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import com.nexo.cloud.an.core.data.local.FileEntity
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.log10
import kotlin.math.pow

object Formatters {
    fun formatBytes(bytes: Long): String {
        if (bytes <= 0L) return "0 B"
        val units = arrayOf("B", "KB", "MB", "GB", "TB")
        val digitGroups = (log10(bytes.toDouble()) / log10(1024.0)).toInt().coerceIn(0, units.lastIndex)
        val value = bytes / 1024.0.pow(digitGroups.toDouble())
        return if (digitGroups >= 2) {
            String.format(Locale.US, "%.1f %s", value, units[digitGroups])
        } else {
            String.format(Locale.US, "%.0f %s", value, units[digitGroups])
        }
    }

    fun formatSpeed(bytesPerSec: Long): String {
        if (bytesPerSec <= 0L) return ""
        return "${formatBytes(bytesPerSec)}/s"
    }

    fun formatEta(seconds: Long): String {
        if (seconds <= 0L) return ""
        val hours = seconds / 3600L
        val mins = (seconds % 3600L) / 60L
        val secs = seconds % 60L
        return when {
            hours > 0L -> String.format(Locale.US, "%dh %02dm", hours, mins)
            mins > 0L -> String.format(Locale.US, "%dm %02ds", mins, secs)
            else -> String.format(Locale.US, "%ds", secs)
        }
    }

    fun formatDuration(seconds: Int?): String {
        if (seconds == null || seconds <= 0) return ""
        val mins = seconds / 60
        val secs = seconds % 60
        return String.format(Locale.US, "%02d:%02d", mins, secs)
    }

    fun formatDate(millis: Long): String {
        if (millis <= 0L) return ""
        val sdf = SimpleDateFormat("dd/MM/yyyy, HH:mm", Locale.getDefault())
        return sdf.format(Date(millis))
    }

    fun formatRelativeTime(millis: Long): String {
        val diff = (System.currentTimeMillis() - millis).coerceAtLeast(0L)
        val mins = diff / 60_000L
        val hours = diff / 3_600_000L
        val days = diff / 86_400_000L
        return when {
            mins < 1 -> "1m"
            mins < 60 -> "${mins}m"
            hours < 24 -> "${hours}h"
            days < 30 -> "${days}d"
            else -> SimpleDateFormat("dd/MM/yy", Locale.getDefault()).format(Date(millis))
        }
    }

    fun shareLocalFile(context: Context, file: FileEntity): Boolean {
        val path = file.localFilePath ?: return false
        val target = File(path)
        if (!target.exists()) return false
        return runCatching {
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", target)
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = file.mimeType ?: "*/*"
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(intent, file.fileName))
            true
        }.getOrDefault(false)
    }

    fun openLocalFileExternal(
        context: Context,
        localPath: String,
        mimeType: String?,
        title: String? = null
    ): Boolean {
        val target = File(localPath)
        if (!target.exists() || target.length() <= 0L) return false
        return runCatching {
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", target)
            val effectiveMime = mimeType?.takeIf { it.isNotBlank() && it != "application/octet-stream" }
                ?: "*/*"
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, effectiveMime)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(Intent.createChooser(intent, title ?: target.name))
            true
        }.getOrDefault(false)
    }
}
