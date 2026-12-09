package com.nexo.cloud.an.core.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.media.MediaMetadataRetriever
import android.os.ParcelFileDescriptor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import kotlin.math.max
import kotlin.math.roundToInt

data class GeneratedThumbnail(
    val path: String,
    val width: Int? = null,
    val height: Int? = null,
    val durationSec: Int? = null
)

object ThumbnailHelper {
    private const val MAX_THUMB_DIM_PX = 360

    suspend fun generateThumbnailJpeg(
        context: Context,
        sourceFile: File,
        mimeType: String?,
        fileName: String,
        cacheKey: String
    ): GeneratedThumbnail? = withContext(Dispatchers.IO) {
        if (!sourceFile.exists() || !sourceFile.isFile) return@withContext null
        val thumbDir = File(context.cacheDir, "thumbnails").apply { mkdirs() }
        val outFile = File(thumbDir, "$cacheKey.jpg")
        val ext = fileName.substringAfterLast('.', "").lowercase()
        val lowerMime = mimeType.orEmpty().lowercase()

        when {
            lowerMime.startsWith("image/") || ext in listOf("jpg", "jpeg", "png", "webp", "heic") -> {
                generatePhotoThumbnail(sourceFile, outFile)
            }
            lowerMime.startsWith("video/") || ext in listOf("mp4", "mkv", "mov", "avi", "webm") -> {
                generateVideoThumbnail(sourceFile, outFile)
            }
            lowerMime.startsWith("audio/") || ext in listOf("mp3", "m4a", "flac", "ogg", "wav") -> {
                generateAudioArtThumbnail(sourceFile, outFile)
            }
            lowerMime.contains("pdf") || ext == "pdf" -> {
                generatePdfThumbnail(sourceFile, outFile)
            }
            else -> null
        }
    }

    private fun generatePhotoThumbnail(sourceFile: File, outFile: File): GeneratedThumbnail? {
        return runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(sourceFile.absolutePath, bounds)
            val origW = bounds.outWidth
            val origH = bounds.outHeight
            if (origW <= 0 || origH <= 0) return null

            var sample = 1
            while (max(origW / sample, origH / sample) > MAX_THUMB_DIM_PX * 2) {
                sample *= 2
            }
            val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sample }
            val bmp = BitmapFactory.decodeFile(sourceFile.absolutePath, decodeOpts) ?: return null
            try {
                saveBitmapAsJpeg(bmp, outFile, MAX_THUMB_DIM_PX)
            } finally {
                bmp.recycle()
            }
            if (outFile.exists() && outFile.length() > 0L) {
                GeneratedThumbnail(path = outFile.absolutePath, width = origW, height = origH)
            } else null
        }.getOrNull()
    }

    private fun generateVideoThumbnail(sourceFile: File, outFile: File): GeneratedThumbnail? {
        val retriever = MediaMetadataRetriever()
        return runCatching {
            retriever.setDataSource(sourceFile.absolutePath)
            val durMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()
            val width = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull()
            val height = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull()
            val frame = retriever.getFrameAtTime(1_000_000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                ?: retriever.getFrameAtTime(0L)
            if (frame != null) {
                try {
                    saveBitmapAsJpeg(frame, outFile, MAX_THUMB_DIM_PX)
                } finally {
                    frame.recycle()
                }
            }
            if (outFile.exists() && outFile.length() > 0L) {
                GeneratedThumbnail(
                    path = outFile.absolutePath,
                    width = width,
                    height = height,
                    durationSec = durMs?.let { (it / 1000L).toInt().coerceAtLeast(0) }
                )
            } else null
        }.getOrNull().also {
            runCatching { retriever.release() }
        }
    }

    private fun generateAudioArtThumbnail(sourceFile: File, outFile: File): GeneratedThumbnail? {
        val retriever = MediaMetadataRetriever()
        return runCatching {
            retriever.setDataSource(sourceFile.absolutePath)
            val durMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()
            val picBytes = retriever.embeddedPicture
            if (picBytes != null) {
                val bmp = BitmapFactory.decodeByteArray(picBytes, 0, picBytes.size)
                if (bmp != null) {
                    try {
                        saveBitmapAsJpeg(bmp, outFile, MAX_THUMB_DIM_PX)
                    } finally {
                        bmp.recycle()
                    }
                }
            }
            if (outFile.exists() && outFile.length() > 0L) {
                GeneratedThumbnail(
                    path = outFile.absolutePath,
                    durationSec = durMs?.let { (it / 1000L).toInt().coerceAtLeast(0) }
                )
            } else null
        }.getOrNull().also {
            runCatching { retriever.release() }
        }
    }

    private fun generatePdfThumbnail(sourceFile: File, outFile: File): GeneratedThumbnail? {
        return runCatching {
            ParcelFileDescriptor.open(sourceFile, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                PdfRenderer(pfd).use { renderer ->
                    if (renderer.pageCount <= 0) return null
                    renderer.openPage(0).use { page ->
                        val scale = MAX_THUMB_DIM_PX.toFloat() / max(page.width, page.height).coerceAtLeast(1)
                        val w = (page.width * scale).roundToInt().coerceIn(64, MAX_THUMB_DIM_PX)
                        val h = (page.height * scale).roundToInt().coerceIn(64, MAX_THUMB_DIM_PX)
                        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                        try {
                            Canvas(bmp).drawColor(Color.WHITE)
                            page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                            FileOutputStream(outFile).use { fos ->
                                bmp.compress(Bitmap.CompressFormat.JPEG, 82, fos)
                            }
                        } finally {
                            bmp.recycle()
                        }
                        if (outFile.exists() && outFile.length() > 0L) {
                            GeneratedThumbnail(path = outFile.absolutePath, width = page.width, height = page.height)
                        } else null
                    }
                }
            }
        }.getOrNull()
    }

    private fun saveBitmapAsJpeg(bitmap: Bitmap, outFile: File, maxDim: Int) {
        val w = bitmap.width
        val h = bitmap.height
        val maxSide = max(w, h)
        val target = if (maxSide > maxDim && maxSide > 0) {
            val scale = maxDim.toFloat() / maxSide.toFloat()
            val nw = (w * scale).roundToInt().coerceAtLeast(1)
            val nh = (h * scale).roundToInt().coerceAtLeast(1)
            Bitmap.createScaledBitmap(bitmap, nw, nh, true)
        } else {
            bitmap
        }
        try {
            FileOutputStream(outFile).use { fos ->
                target.compress(Bitmap.CompressFormat.JPEG, 82, fos)
            }
        } finally {
            if (target !== bitmap) {
                target.recycle()
            }
        }
    }
}
