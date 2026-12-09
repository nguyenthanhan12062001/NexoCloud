package com.nexo.cloud.an.core.backup

import android.content.Context
import android.net.Uri
import com.nexo.cloud.an.core.data.local.ActivityDao
import com.nexo.cloud.an.core.data.local.ActivityEntity
import com.nexo.cloud.an.core.data.local.FileDao
import com.nexo.cloud.an.core.data.local.FolderDao
import com.nexo.cloud.an.core.data.local.FolderEntity
import com.nexo.cloud.an.core.data.preferences.SettingsStore
import com.nexo.cloud.an.core.model.BackupFileOverride
import com.nexo.cloud.an.core.model.BackupFolderRecord
import com.nexo.cloud.an.core.model.BackupPayloadV1
import com.nexo.cloud.an.core.model.BackupPeerRef
import com.nexo.cloud.an.core.model.PeerType
import com.nexo.cloud.an.core.model.TelegramAuthState
import com.nexo.cloud.an.core.telegram.TelegramGateway
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.util.UUID

class MetadataBackupManager(
    private val context: Context,
    private val gateway: TelegramGateway,
    private val fileDao: FileDao,
    private val folderDao: FolderDao,
    private val activityDao: ActivityDao,
    private val settingsStore: SettingsStore
) {
    private val json = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
    }

    private val autoScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var scheduledAutoBackupJob: Job? = null

    fun scheduleAutoBackupIfEnabled() {
        scheduledAutoBackupJob?.cancel()
        scheduledAutoBackupJob = autoScope.launch {
            delay(4000L)
            val prefs = settingsStore.preferences.first()
            if (!prefs.autoMetadataBackupEnabled) return@launch
            if (gateway.authState.value !is TelegramAuthState.Connected) return@launch
            backupToSavedMessages().onSuccess {
                settingsStore.setLastAutoMetadataBackupAt(System.currentTimeMillis())
            }
        }
    }

    suspend fun buildBackupJson(): String {
        val peers = gateway.availablePeers.value.map {
            BackupPeerRef(it.peerId, it.title, it.type.name)
        }
        val folders = folderDao.getAllFoldersSnapshot().map {
            BackupFolderRecord(
                folderId = it.folderId,
                telegramPeerId = it.telegramPeerId,
                folderName = it.folderName,
                parentFolderId = it.parentFolderId,
                colorKey = it.colorKey,
                createdAt = it.createdAt,
                isVault = it.isVault
            )
        }
        val overrides = fileDao.getAllSnapshot().map {
            BackupFileOverride(
                clientFileId = it.clientFileId,
                telegramPeerId = it.telegramPeerId,
                telegramMessageId = it.telegramMessageId,
                displayFileName = it.fileName,
                folderId = it.folderId,
                isFavorite = it.isFavorite,
                tagsCsv = it.tagsCsv
            )
        }
        val payload = BackupPayloadV1(
            schemaVersion = 1,
            exportedAt = System.currentTimeMillis(),
            peers = peers,
            folders = folders,
            fileOverrides = overrides
        )
        return json.encodeToString(payload)
    }

    suspend fun backupToSavedMessages(): Result<Unit> {
        val savedPeer = gateway.availablePeers.value.firstOrNull { it.type == PeerType.SAVED_MESSAGES }
            ?: return Result.failure(IllegalStateException("Connect Telegram account first"))
        val payloadJson = buildBackupJson()
        val tempFile = File(context.cacheDir, "nexocloud_metadata_backup_v1.json")
        tempFile.writeText(payloadJson)

        return gateway.uploadMediaToPeer(
            peerId = savedPeer.peerId,
            localPath = tempFile.absolutePath,
            fileName = "nexocloud_metadata_backup_v1.json",
            mimeType = "application/json",
            caption = "#NexoCloudBackup v1"
        ).map {
            runCatching { tempFile.delete() }
            settingsStore.setLastAutoMetadataBackupAt(System.currentTimeMillis())
            activityDao.insert(
                ActivityEntity(
                    activityId = UUID.randomUUID().toString(),
                    telegramPeerId = savedPeer.peerId,
                    title = "Backed up metadata to Saved Messages",
                    type = "BACKUP",
                    timestamp = System.currentTimeMillis()
                )
            )
        }
    }

    suspend fun restoreFromSavedMessages(): Result<Int> {
        val savedPeer = gateway.availablePeers.value.firstOrNull { it.type == PeerType.SAVED_MESSAGES }
            ?: return Result.failure(IllegalStateException("Connect Telegram account first"))
        val remoteDoc = gateway.findLatestBackupDocument(savedPeer.peerId).getOrElse {
            return Result.failure(it)
        } ?: return Result.failure(IllegalStateException("No NexoCloud backup found in Saved Messages"))

        val localPath = gateway.downloadTelegramFile(remoteDoc.telegramFileId, priority = 32).getOrElse {
            return Result.failure(it)
        }
        val raw = File(localPath).readText()
        return applyBackupJson(raw)
    }

    suspend fun exportToUri(uri: Uri): Result<Unit> {
        return runCatching {
            val raw = buildBackupJson()
            context.contentResolver.openOutputStream(uri)?.use { out ->
                out.write(raw.toByteArray(Charsets.UTF_8))
            } ?: error("Cannot open output stream")
        }
    }

    suspend fun importFromUri(uri: Uri): Result<Int> {
        return runCatching {
            val raw = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                ?: error("Cannot read backup file")
            applyBackupJson(raw).getOrThrow()
        }
    }

    suspend fun applyBackupJson(raw: String): Result<Int> {
        return runCatching {
            val payload = json.decodeFromString<BackupPayloadV1>(raw)
            val folders = payload.folders.map {
                FolderEntity(
                    folderId = it.folderId,
                    telegramPeerId = it.telegramPeerId,
                    folderName = it.folderName,
                    parentFolderId = it.parentFolderId,
                    colorKey = it.colorKey,
                    createdAt = it.createdAt,
                    isVault = it.isVault
                )
            }
            if (folders.isNotEmpty()) {
                folderDao.upsertAll(folders)
            }
            var appliedCount = 0
            for (item in payload.fileOverrides) {
                val existing = fileDao.getByTelegramRef(item.telegramPeerId, item.telegramMessageId)
                if (existing != null) {
                    fileDao.upsert(
                        existing.copy(
                            fileName = item.displayFileName,
                            folderId = item.folderId,
                            isFavorite = item.isFavorite,
                            tagsCsv = item.tagsCsv
                        )
                    )
                    appliedCount++
                }
            }
            appliedCount
        }
    }
}
