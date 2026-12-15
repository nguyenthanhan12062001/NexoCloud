package com.nexo.cloud.an

import com.nexo.cloud.an.core.model.BackupFileOverride
import com.nexo.cloud.an.core.model.BackupFolderRecord
import com.nexo.cloud.an.core.model.BackupPayloadV1
import com.nexo.cloud.an.core.model.DeleteChoice
import com.nexo.cloud.an.core.model.GitHubReleaseSummary
import com.nexo.cloud.an.core.model.MediaCategory
import com.nexo.cloud.an.core.model.PeerType
import com.nexo.cloud.an.core.model.RemoteVersionManifest
import com.nexo.cloud.an.core.model.SmartFilter
import com.nexo.cloud.an.core.telegram.TdLibTelegramGateway
import com.nexo.cloud.an.core.util.HashUtils
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class VersioningAndModelTest {

    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun categorizeFile_detectsAllCoreTypes() {
        assertEquals(MediaCategory.PHOTO, TdLibTelegramGateway.categorizeFile("trip.jpg", "image/jpeg"))
        assertEquals(MediaCategory.VIDEO, TdLibTelegramGateway.categorizeFile("clip.mp4", "video/mp4"))
        assertEquals(MediaCategory.DOCUMENT, TdLibTelegramGateway.categorizeFile("report.pdf", "application/pdf"))
        assertEquals(MediaCategory.AUDIO, TdLibTelegramGateway.categorizeFile("song.mp3", "audio/mpeg"))
        assertEquals(MediaCategory.ARCHIVE, TdLibTelegramGateway.categorizeFile("bundle.zip", "application/zip"))
    }

    @Test
    fun backupPayload_roundTripPreservesClientIdsAndVaultFlag() {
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
                    createdAt = 1733740000000L,
                    isVault = true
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
        assertTrue(decoded.folders.first().isVault)
    }

    @Test
    fun backupPayload_legacyJsonWithoutIsVaultDefaultsToFalse() {
        val legacyJson = """
            {
              "schemaVersion": 1,
              "exportedAt": 1733740000000,
              "folders": [
                {
                  "folderId": "f-legacy",
                  "telegramPeerId": 1001,
                  "folderName": "Archive",
                  "createdAt": 1733740000000
                }
              ]
            }
        """.trimIndent()
        val decoded = json.decodeFromString<BackupPayloadV1>(legacyJson)
        assertEquals(1, decoded.folders.size)
        assertFalse(decoded.folders.first().isVault)
    }

    @Test
    fun hashUtils_sha256StringAndFileAreDeterministic() = runBlocking {
        val stringHash = HashUtils.sha256String("1234")
        assertEquals(
            "03ac674216f3e15c761ee1a5e255f067953623c8b388b4459e13f978d7c846f4",
            stringHash
        )

        val tempFile = File.createTempFile("nexo_hash_test", ".txt")
        try {
            tempFile.writeText("NexoCloud-SHA256-Payload")
            val first = HashUtils.sha256File(tempFile)
            val second = HashUtils.sha256File(tempFile)
            assertEquals(first, second)
            assertEquals(64, first?.length)
        } finally {
            tempFile.delete()
        }
    }

    @Test
    fun remoteVersionManifestAndGitHubRelease_parseCleanly() {
        val versionJsonText = File("version.json").takeIf { it.exists() }
            ?: File("../version.json")
        val manifest = json.decodeFromString<RemoteVersionManifest>(versionJsonText.readText())
        assertEquals("stable", manifest.activeChannel)
        assertEquals("1.6.2", manifest.stable?.versionName)
        assertEquals(11, manifest.stable?.versionCode)
        assertEquals("1.0.0-beta.1", manifest.beta?.versionName)
        assertEquals(1, manifest.beta?.versionCode)

        val releasesPayload = """
            [
              {
                "tag_name": "v1.3.0",
                "html_url": "https://github.com/nguyenthanhan12062001/NexoCloud/releases/tag/v1.3.0",
                "prerelease": false,
                "body": "Release 1.3.0",
                "assets": [
                  {
                    "name": "NexoCloud-1.3.0-stable-release.apk",
                    "browser_download_url": "https://github.com/nguyenthanhan12062001/NexoCloud/releases/download/v1.3.0/NexoCloud-1.3.0-stable-release.apk"
                  }
                ]
              }
            ]
        """.trimIndent()
        val releases = json.decodeFromString<List<GitHubReleaseSummary>>(releasesPayload)
        assertEquals("v1.3.0", releases.first().tag_name)
        assertFalse(releases.first().prerelease)
        assertEquals(
            "NexoCloud-1.3.0-stable-release.apk",
            releases.first().assets.firstOrNull()?.name
        )
    }

    @Test
    fun creatorOwnedPrivateChannelFilter_excludesOthersAndPublicChannels() {
        assertTrue(TdLibTelegramGateway.isCreatorOwnedPrivateChannel(true, true, null))
        assertTrue(TdLibTelegramGateway.isCreatorOwnedPrivateChannel(true, true, emptyList()))
        assertFalse(TdLibTelegramGateway.isCreatorOwnedPrivateChannel(true, false, emptyList()))
        assertFalse(TdLibTelegramGateway.isCreatorOwnedPrivateChannel(true, true, listOf("public_channel")))
        assertFalse(TdLibTelegramGateway.isCreatorOwnedPrivateChannel(false, true, emptyList()))
    }

    @Test
    fun sharedCloudSupergroupFilter_excludesRegularChatsAndPublicGroups() {
        assertTrue(PeerType.entries.contains(PeerType.SHARED_GROUP))
        // Tagged [NexoCloud:Shared] private supergroup is included
        assertTrue(
            TdLibTelegramGateway.isSharedCloudSupergroup(
                isChannel = false,
                isActiveMember = true,
                activeUsernames = null,
                description = "Family backup [NexoCloud:Shared]",
                chatId = -100123L,
                pinnedSharedPeerIds = emptySet()
            )
        )
        // Pinned invite-joined group is included even without description tag
        assertTrue(
            TdLibTelegramGateway.isSharedCloudSupergroup(
                isChannel = false,
                isActiveMember = true,
                activeUsernames = emptyList(),
                description = null,
                chatId = -100456L,
                pinnedSharedPeerIds = setOf(-100456L)
            )
        )
        // Normal Telegram group chat (no tag, not pinned) MUST be excluded
        assertFalse(
            TdLibTelegramGateway.isSharedCloudSupergroup(
                isChannel = false,
                isActiveMember = true,
                activeUsernames = null,
                description = "Weekend hangout chat",
                chatId = -100789L,
                pinnedSharedPeerIds = emptySet()
            )
        )
        // Public group with username is excluded even if tagged
        assertFalse(
            TdLibTelegramGateway.isSharedCloudSupergroup(
                isChannel = false,
                isActiveMember = true,
                activeUsernames = listOf("public_group"),
                description = "[NexoCloud:Shared]",
                chatId = -100999L,
                pinnedSharedPeerIds = setOf(-100999L)
            )
        )
        // Broadcast channel or non-member is excluded
        assertFalse(
            TdLibTelegramGateway.isSharedCloudSupergroup(
                isChannel = true,
                isActiveMember = true,
                activeUsernames = null,
                description = "[NexoCloud:Shared]",
                chatId = -100111L,
                pinnedSharedPeerIds = setOf(-100111L)
            )
        )
        assertFalse(
            TdLibTelegramGateway.isSharedCloudSupergroup(
                isChannel = false,
                isActiveMember = false,
                activeUsernames = null,
                description = "[NexoCloud:Shared]",
                chatId = -100222L,
                pinnedSharedPeerIds = setOf(-100222L)
            )
        )
    }

    @Test
    fun smartFiltersAndStorageConstraints_areValid() {
        assertTrue(SmartFilter.entries.contains(SmartFilter.DUPLICATES))
        assertTrue(SmartFilter.entries.contains(SmartFilter.TRASH))
        assertTrue(DeleteChoice.entries.contains(DeleteChoice.MOVE_TO_TRASH))
        assertEquals(
            2000L * 1024L * 1024L,
            com.nexo.cloud.an.core.data.preferences.AppPreferences.TELEGRAM_MAX_UPLOAD_BYTES
        )
        val stats = com.nexo.cloud.an.core.util.DeviceStorageStats(
            usedBytes = 50L * 1024L * 1024L * 1024L,
            totalBytes = 100L * 1024L * 1024L * 1024L,
            availableBytes = 50L * 1024L * 1024L * 1024L
        )
        assertEquals(0.5f, stats.usageRatio, 0.001f)
    }
}
