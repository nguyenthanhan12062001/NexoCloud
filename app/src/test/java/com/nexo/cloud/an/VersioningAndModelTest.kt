package com.nexo.cloud.an

import com.nexo.cloud.an.core.model.BackupFileOverride
import com.nexo.cloud.an.core.model.BackupFolderRecord
import com.nexo.cloud.an.core.model.BackupPayloadV1
import com.nexo.cloud.an.core.model.MediaCategory
import com.nexo.cloud.an.core.telegram.TdLibTelegramGateway
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Test

class VersioningAndModelTest {

    @Test
    fun categorizeFile_detectsAllCoreTypes() {
        assertEquals(MediaCategory.PHOTO, TdLibTelegramGateway.categorizeFile("trip.jpg", "image/jpeg"))
        assertEquals(MediaCategory.VIDEO, TdLibTelegramGateway.categorizeFile("clip.mp4", "video/mp4"))
        assertEquals(MediaCategory.DOCUMENT, TdLibTelegramGateway.categorizeFile("report.pdf", "application/pdf"))
        assertEquals(MediaCategory.AUDIO, TdLibTelegramGateway.categorizeFile("song.mp3", "audio/mpeg"))
        assertEquals(MediaCategory.ARCHIVE, TdLibTelegramGateway.categorizeFile("bundle.zip", "application/zip"))
    }

    @Test
    fun backupPayload_roundTripPreservesClientIdsAndTelegramRefs() {
        val json = Json { ignoreUnknownKeys = true }
        val original = BackupPayloadV1(
            schemaVersion = 1,
            exportedAt = 1733740000000L,
            folders = listOf(
                BackupFolderRecord(
                    folderId = "f-1",
                    telegramPeerId = 1001L,
                    folderName = "Work",
                    parentFolderId = null,
                    colorKey = "blue",
                    createdAt = 1733740000000L
                )
            ),
            fileOverrides = listOf(
                BackupFileOverride(
                    clientFileId = "uuid-123",
                    telegramPeerId = 1001L,
                    telegramMessageId = 55L,
                    displayFileName = "Renamed.pdf",
                    folderId = "f-1",
                    isFavorite = true,
                    tagsCsv = "tax,2026"
                )
            )
        )
        val encoded = json.encodeToString(original)
        val decoded = json.decodeFromString<BackupPayloadV1>(encoded)
        assertEquals(original, decoded)
    }
}
