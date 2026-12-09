package com.nexo.cloud.an.core.util

import android.os.Environment
import android.os.StatFs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class DeviceStorageStats(
    val usedBytes: Long = 0L,
    val totalBytes: Long = 0L,
    val availableBytes: Long = 0L
) {
    val usageRatio: Float
        get() = if (totalBytes <= 0L) 0f else (usedBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
}

object DeviceStorageHelper {
    suspend fun readInternalStorageStats(): DeviceStorageStats = withContext(Dispatchers.IO) {
        runCatching {
            val path = Environment.getDataDirectory().absolutePath
            val stat = StatFs(path)
            val blockSize = stat.blockSizeLong
            val total = stat.blockCountLong * blockSize
            val available = stat.availableBlocksLong * blockSize
            val used = (total - available).coerceAtLeast(0L)
            DeviceStorageStats(
                usedBytes = used,
                totalBytes = total,
                availableBytes = available
            )
        }.getOrDefault(DeviceStorageStats())
    }
}
