package com.nexo.cloud.an

import com.nexo.cloud.an.core.backup.AutoBackupWorker
import com.nexo.cloud.an.core.data.local.TransferTaskEntity
import com.nexo.cloud.an.core.data.preferences.AppPreferences
import com.nexo.cloud.an.core.model.BackupEnvelopeV2
import com.nexo.cloud.an.core.model.MediaCategory
import com.nexo.cloud.an.core.model.SecureScreenMode
import com.nexo.cloud.an.core.model.TransferStatus
import com.nexo.cloud.an.core.model.TransferType
import com.nexo.cloud.an.core.security.PinSecurityHelper
import com.nexo.cloud.an.core.telegram.TdLibTelegramGateway
import com.nexo.cloud.an.core.update.AppUpdateChecker
import com.nexo.cloud.an.core.update.UpdateDownloadState
import com.nexo.cloud.an.core.util.HashUtils
import com.nexo.cloud.an.ui.screens.sortActiveTransfers
import com.nexo.cloud.an.ui.util.Formatters
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.nio.file.Files
import javax.crypto.AEADBadTagException

class TransferAndSyncUpgradeTest {

    private val json = Json { ignoreUnknownKeys = true }

    @Before
    fun setUp() {
        PinSecurityHelper.resetLockoutForTesting()
    }

    @After
    fun tearDown() {
        PinSecurityHelper.resetLockoutForTesting()
    }

    @Test
    fun pinSecurityHelper_pbkdf2HashesUniqueAndVerifiesCorrectPin() {
        val hashA = PinSecurityHelper.hashPin("2468")
        val hashB = PinSecurityHelper.hashPin("2468")
        assertTrue(hashA.startsWith("pbkdf2_v1:"))
        assertNotEquals(hashA, hashB)
        assertFalse(PinSecurityHelper.isLegacyHash(hashA))

        val ok = PinSecurityHelper.verifyPin("2468", hashA, nowMs = 1_000L)
        assertTrue(ok.matched)
        assertFalse(ok.needsRehash)
        assertEquals(0, ok.lockoutRemainingSeconds)

        val bad = PinSecurityHelper.verifyPin("0000", hashA, nowMs = 2_000L)
        assertFalse(bad.matched)
    }

    @Test
    fun pinSecurityHelper_legacySha256VerifiesWithRehashAndTriggersLockoutOnFailures() {
        val legacyHash = HashUtils.sha256String("1357")
        assertTrue(PinSecurityHelper.isLegacyHash(legacyHash))

        val legacyOk = PinSecurityHelper.verifyPin("1357", legacyHash, nowMs = 10_000L)
        assertTrue(legacyOk.matched)
        assertTrue(legacyOk.needsRehash)

        val f1 = PinSecurityHelper.verifyPin("0000", legacyHash, nowMs = 20_000L)
        val f2 = PinSecurityHelper.verifyPin("0000", legacyHash, nowMs = 20_500L)
        val f3 = PinSecurityHelper.verifyPin("0000", legacyHash, nowMs = 21_000L)
        assertFalse(f1.matched)
        assertFalse(f2.matched)
        assertFalse(f3.matched)
        assertEquals(10, f3.lockoutRemainingSeconds)

        // While locked out, even the correct PIN must fail until lockout expires
        val blockedAttempt = PinSecurityHelper.verifyPin("1357", legacyHash, nowMs = 25_000L)
        assertFalse(blockedAttempt.matched)
        assertTrue(blockedAttempt.lockoutRemainingSeconds in 1..10)

        // After 10s lockout window passes, correct PIN unlocks cleanly
        val unlockedAfterCooldown = PinSecurityHelper.verifyPin("1357", legacyHash, nowMs = 32_000L)
        assertTrue(unlockedAfterCooldown.matched)
        assertEquals(0, unlockedAfterCooldown.lockoutRemainingSeconds)
    }

    @Test
    fun backupEnvelopeEncryption_roundTripsAndRejectsWrongPassphrase() {
        val plain = """{"schemaVersion":1,"exportedAt":1765770000000,"folders":[]}"""
        val envelope = PinSecurityHelper.encryptMetadataPayload(plain, "strong-pass-2026")
        assertTrue(envelope.encrypted)
        assertEquals(2, envelope.schemaVersion)

        val encoded = json.encodeToString(envelope)
        val decodedEnvelope = json.decodeFromString<BackupEnvelopeV2>(encoded)
        val decrypted = PinSecurityHelper.decryptMetadataPayload(decodedEnvelope, "strong-pass-2026")
        assertEquals(plain, decrypted)

        var threwAuthError = false
        try {
            PinSecurityHelper.decryptMetadataPayload(decodedEnvelope, "wrong-pass")
        } catch (_: AEADBadTagException) {
            threwAuthError = true
        }
        assertTrue(threwAuthError)
    }

    @Test
    fun floodWaitParser_extractsSecondsFromTdLibErrors() {
        assertEquals(42, TdLibTelegramGateway.parseFloodWaitSeconds(420, "FLOOD_WAIT_42"))
        assertEquals(15, TdLibTelegramGateway.parseFloodWaitSeconds(420, "Too Many Requests: retry after 15"))
        assertEquals(30, TdLibTelegramGateway.parseFloodWaitSeconds(429, "Rate limit hit"))
        assertNull(TdLibTelegramGateway.parseFloodWaitSeconds(400, "CHAT_NOT_FOUND"))
    }

    @Test
    fun formattersAndPremiumPreferences_behaveAsExpected() {
        assertEquals("45s", Formatters.formatEta(45))
        assertEquals("2m 05s", Formatters.formatEta(125))
        assertEquals("1h 05m", Formatters.formatEta(3900))
        assertEquals("", Formatters.formatEta(0))

        assertEquals(4000L * 1024L * 1024L, AppPreferences.TELEGRAM_PREMIUM_MAX_UPLOAD_BYTES)
        assertEquals(SecureScreenMode.OFF, AppPreferences().secureScreenMode)
    }

    @Test
    fun updateDownloader_progressAndStaleApkCleanupWorkAsExpected() {
        assertEquals(0f, UpdateDownloadState.Downloading(512L, -1L).progress, 0.0001f)
        assertEquals(0.5f, UpdateDownloadState.Downloading(500L, 1000L).progress, 0.0001f)
        assertEquals(1f, UpdateDownloadState.Downloading(1500L, 1000L).progress, 0.0001f)

        val tempDir = Files.createTempDirectory("nexo_update_cleanup_test").toFile()
        try {
            val partFile = tempDir.resolve("NexoCloud-1.6.0.apk.part").apply { writeText("partial") }
            val tmpFile = tempDir.resolve("download.tmp").apply { writeText("tmp") }
            val installedApk = tempDir.resolve("NexoCloud-1.5.0.apk").apply { writeText("old") }
            val corruptApk = tempDir.resolve("NexoCloud-corrupt.apk").apply { writeText("bad") }
            val newerApk = tempDir.resolve("NexoCloud-1.6.0.apk").apply { writeText("new") }
            val unrelatedNote = tempDir.resolve("keep.txt").apply { writeText("keep") }

            AppUpdateChecker.cleanupDirApks(
                dir = tempDir,
                currentVersionCode = 8L,
                apkVersionResolver = { file ->
                    when (file.name) {
                        "NexoCloud-1.5.0.apk" -> 8L
                        "NexoCloud-1.6.0.apk" -> 9L
                        else -> null
                    }
                }
            )

            assertFalse(partFile.exists())
            assertFalse(tmpFile.exists())
            assertFalse(installedApk.exists())
            assertFalse(corruptApk.exists())
            assertTrue(newerApk.exists())
            assertTrue(unrelatedNote.exists())
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun autoBackupCategoryFilter_andExpandedMediaCategorizationWorkAsExpected() {
        val defaults = AppPreferences()
        assertFalse(defaults.autoPhotoBackupAllTypes)
        assertEquals(setOf(MediaCategory.PHOTO, MediaCategory.VIDEO), defaults.autoPhotoBackupCategories)

        // Expanded MIME & category classification
        assertEquals(MediaCategory.PHOTO, TdLibTelegramGateway.categorizeFile("IMG_01.heic", null))
        assertEquals(MediaCategory.PHOTO, TdLibTelegramGateway.categorizeFile("RAW_01.dng", "application/octet-stream"))
        assertEquals(MediaCategory.VIDEO, TdLibTelegramGateway.categorizeFile("CLIP_01.mkv", null))
        assertEquals(MediaCategory.VIDEO, TdLibTelegramGateway.categorizeFile("CLIP_02.3gp", null))
        assertEquals(MediaCategory.AUDIO, TdLibTelegramGateway.categorizeFile("VOICE_01.opus", null))
        assertEquals(MediaCategory.DOCUMENT, TdLibTelegramGateway.categorizeFile("notes.md", null))
        assertEquals(MediaCategory.ARCHIVE, TdLibTelegramGateway.categorizeFile("backup.tar", null))
        assertEquals(MediaCategory.OTHER, TdLibTelegramGateway.categorizeFile("installer.apk", null))
        assertEquals("video/x-matroska", TdLibTelegramGateway.guessMimeFromName("movie.mkv"))
        assertEquals("image/heic", TdLibTelegramGateway.guessMimeFromName("shot.heic"))

        // Video-only backup filter accepts .mkv/.mp4 and rejects .jpg/.pdf
        assertTrue(AutoBackupWorker.matchesBackupCategories("clip.mkv", null, false, setOf(MediaCategory.VIDEO)))
        assertTrue(AutoBackupWorker.matchesBackupCategories("clip.mp4", "video/mp4", false, setOf(MediaCategory.VIDEO)))
        assertFalse(AutoBackupWorker.matchesBackupCategories("photo.jpg", "image/jpeg", false, setOf(MediaCategory.VIDEO)))
        assertFalse(AutoBackupWorker.matchesBackupCategories("doc.pdf", "application/pdf", false, setOf(MediaCategory.VIDEO)))

        // Photos + Videos filter
        val mediaSet = setOf(MediaCategory.PHOTO, MediaCategory.VIDEO)
        assertTrue(AutoBackupWorker.matchesBackupCategories("photo.heic", null, false, mediaSet))
        assertTrue(AutoBackupWorker.matchesBackupCategories("video.3gp", null, false, mediaSet))
        assertFalse(AutoBackupWorker.matchesBackupCategories("archive.zip", "application/zip", false, mediaSet))

        // All types enabled accepts every category
        assertTrue(AutoBackupWorker.matchesBackupCategories("photo.jpg", null, true, setOf(MediaCategory.PHOTO)))
        assertTrue(AutoBackupWorker.matchesBackupCategories("report.pdf", null, true, setOf(MediaCategory.PHOTO)))
        assertTrue(AutoBackupWorker.matchesBackupCategories("archive.zip", null, true, setOf(MediaCategory.PHOTO)))
        assertTrue(AutoBackupWorker.matchesBackupCategories("app.apk", null, true, setOf(MediaCategory.PHOTO)))
        assertTrue(AutoBackupWorker.matchesBackupCategories("track.opus", null, true, setOf(MediaCategory.PHOTO)))
    }

    @Test
    fun transfersTabSorting_placesRunningUploadsFirstBeforeQueuedAndPaused() {
        fun fakeTask(
            id: String,
            type: TransferType,
            status: TransferStatus,
            createdAt: Long,
            updatedAt: Long = createdAt
        ) = TransferTaskEntity(
            taskId = id,
            type = type,
            clientFileId = null,
            telegramPeerId = 1L,
            fileName = "$id.bin",
            mimeType = "application/octet-stream",
            status = status,
            createdAt = createdAt,
            updatedAt = updatedAt
        )

        val unsorted = listOf(
            fakeTask("queued-up-2", TransferType.UPLOAD, TransferStatus.QUEUED, createdAt = 400L),
            fakeTask("paused-old", TransferType.UPLOAD, TransferStatus.PAUSED, createdAt = 50L, updatedAt = 100L),
            fakeTask("queued-down-1", TransferType.DOWNLOAD, TransferStatus.QUEUED, createdAt = 200L),
            fakeTask("running-down", TransferType.DOWNLOAD, TransferStatus.RUNNING, createdAt = 150L),
            fakeTask("queued-up-1", TransferType.UPLOAD, TransferStatus.QUEUED, createdAt = 300L),
            fakeTask("running-up-2", TransferType.UPLOAD, TransferStatus.RUNNING, createdAt = 250L),
            fakeTask("running-up-1", TransferType.UPLOAD, TransferStatus.RUNNING, createdAt = 100L),
            fakeTask("paused-new", TransferType.UPLOAD, TransferStatus.PAUSED, createdAt = 80L, updatedAt = 500L)
        )

        val sortedIds = sortActiveTransfers(unsorted).map { it.taskId }
        assertEquals(
            listOf(
                "running-up-1",
                "running-up-2",
                "running-down",
                "queued-up-1",
                "queued-up-2",
                "queued-down-1",
                "paused-new",
                "paused-old"
            ),
            sortedIds
        )
    }
}
