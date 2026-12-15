package com.nexo.cloud.an.core.backup

import android.content.Context
import android.net.Uri
import com.nexo.cloud.an.core.data.local.ActivityDao
import com.nexo.cloud.an.core.data.local.ActivityEntity
import com.nexo.cloud.an.core.data.local.FileDao
import com.nexo.cloud.an.core.data.local.FolderDao
import com.nexo.cloud.an.core.data.local.FolderEntity
import com.nexo.cloud.an.core.data.preferences.SettingsStore
import com.nexo.cloud.an.core.model.BackupEnvelopeV2
import com.nexo.cloud.an.core.model.BackupFileOverride
import com.nexo.cloud.an.core.model.BackupFolderRecord
import com.nexo.cloud.an.core.model.BackupPayloadV1
import com.nexo.cloud.an.core.model.BackupPeerRef
import com.nexo.cloud.an.core.model.PeerType
import com.nexo.cloud.an.core.model.TelegramAuthState
import com.nexo.cloud.an.core.security.PinSecurityHelper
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
    private var scheduledSharedSyncJob: Job? = null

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

    fun isSharedGroupPeer(peerId: Long): Boolean {
        return gateway.availablePeers.value.any { it.peerId == peerId && it.type == PeerType.SHARED_GROUP }
    }

    fun scheduleSharedMetadataPublishIfSharedPeer(peerId: Long) {
        if (peerId == 0L || !isSharedGroupPeer(peerId)) return
        scheduledSharedSyncJob?.cancel()
        scheduledSharedSyncJob = autoScope.launch {
            delay(3500L)
            if (gateway.authState.value !is TelegramAuthState.Connected) return@launch
            publishSharedMetadataToPeer(peerId)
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

    suspend fun exportToUri(uri: Uri, passphrase: String? = null): Result<Unit> {
        return runCatching {
            val plain = buildBackupJson()
            val output = if (!passphrase.isNullOrBlank()) {
                val envelope = PinSecurityHelper.encryptMetadataPayload(plain, passphrase)
                json.encodeToString(envelope)
            } else {
                plain
            }
            context.contentResolver.openOutputStream(uri)?.use { out ->
                out.write(output.toByteArray(Charsets.UTF_8))
            } ?: error("Cannot open output stream")
        }
    }

    suspend fun readUriText(uri: Uri): Result<String> {
        return runCatching {
            context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                ?: error("Cannot read backup file")
        }
    }

    fun isEncryptedBackupJson(raw: String): Boolean {
        return runCatching {
            json.decodeFromString<BackupEnvelopeV2>(raw).encrypted
        }.getOrDefault(false)
    }

    suspend fun importFromUri(uri: Uri, passphrase: String? = null): Result<Int> {
        return runCatching {
            val raw = readUriText(uri).getOrThrow()
            applyBackupJson(raw, passphrase).getOrThrow()
        }
    }

    suspend fun applyBackupJson(raw: String, passphrase: String? = null): Result<Int> {
        return runCatching {
            val resolvedJson = if (isEncryptedBackupJson(raw)) {
                val pass = passphrase?.takeIf { it.isNotBlank() }
                    ?: error("Encrypted backup requires passphrase")
                val envelope = json.decodeFromString<BackupEnvelopeV2>(raw)
                PinSecurityHelper.decryptMetadataPayload(envelope, pass)
            } else {
                raw
            }
            val payload = json.decodeFromString<BackupPayloadV1>(resolvedJson)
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

    suspend fun buildPeerMetadataJson(peerId: Long): String {
        val peerRef = gateway.availablePeers.value
            .filter { it.peerId == peerId }
            .map { BackupPeerRef(it.peerId, it.title, it.type.name) }
        val peerFolders = folderDao.getFoldersForPeerSnapshot(peerId)
            .filter { !it.isVault }
            .map {
                BackupFolderRecord(
                    folderId = it.folderId,
                    telegramPeerId = it.telegramPeerId,
                    folderName = it.folderName,
                    parentFolderId = it.parentFolderId,
                    colorKey = it.colorKey,
                    createdAt = it.createdAt,
                    isVault = false
                )
            }
        val validFolderIds = peerFolders.map { it.folderId }.toSet()
        val peerFiles = fileDao.getAllForPeerSnapshot(peerId)
            .filter { it.folderId == null || validFolderIds.contains(it.folderId) }
            .map {
                BackupFileOverride(
                    clientFileId = it.clientFileId,
                    telegramPeerId = it.telegramPeerId,
                    telegramMessageId = it.telegramMessageId,
                    displayFileName = it.fileName,
                    folderId = it.folderId,
                    isFavorite = false,
                    tagsCsv = it.tagsCsv
                )
            }
        val payload = BackupPayloadV1(
            schemaVersion = 1,
            exportedAt = System.currentTimeMillis(),
            peers = peerRef,
            folders = peerFolders,
            fileOverrides = peerFiles
        )
        return json.encodeToString(payload)
    }

    suspend fun publishSharedMetadataToPeer(peerId: Long): Result<Unit> {
        if (peerId == 0L) return Result.failure(IllegalArgumentException("Invalid peer"))
        val raw = buildPeerMetadataJson(peerId)
        val tempFile = File(context.cacheDir, "nexocloud_shared_meta_${peerId}.json")
        tempFile.writeText(raw)
        val uploaded = gateway.uploadMediaToPeer(
            peerId = peerId,
            localPath = tempFile.absolutePath,
            fileName = "nexocloud_shared_meta.json",
            mimeType = "application/json",
            caption = "#NexoCloudSharedMeta v1"
        )
        runCatching { tempFile.delete() }
        val msg = uploaded.getOrElse { return Result.failure(it) }
        gateway.pinMessage(peerId, msg.telegramMessageId, disableNotification = true)
        activityDao.insert(
            ActivityEntity(
                activityId = UUID.randomUUID().toString(),
                telegramPeerId = peerId,
                title = "Published shared folder tree",
                type = "SYNC",
                timestamp = System.currentTimeMillis()
            )
        )
        return Result.success(Unit)
    }

    suspend fun pullSharedMetadataFromPeer(peerId: Long): Result<Int> {
        if (peerId == 0L) return Result.success(0)
        val remote = gateway.getPinnedMessageMedia(peerId).getOrElse { return Result.failure(it) }
            ?: return Result.success(0)
        val localPath = gateway.downloadTelegramFile(remote.telegramFileId, priority = 32)
            .getOrElse { return Result.failure(it) }
        val raw = File(localPath).readText()
        return applyBackupJsonForPeer(peerId, raw)
    }

    suspend fun applyBackupJsonForPeer(peerId: Long, raw: String): Result<Int> {
        return runCatching {
            val payload = json.decodeFromString<BackupPayloadV1>(raw)
            val folders = payload.folders
                .filter { it.telegramPeerId == peerId && !it.isVault }
                .map {
                    FolderEntity(
                        folderId = it.folderId,
                        telegramPeerId = peerId,
                        folderName = it.folderName,
                        parentFolderId = it.parentFolderId,
                        colorKey = it.colorKey,
                        createdAt = it.createdAt,
                        isVault = false
                    )
                }
            if (folders.isNotEmpty()) {
                folderDao.upsertAll(folders)
            }
            var appliedCount = 0
            for (item in payload.fileOverrides.filter { it.telegramPeerId == peerId }) {
                val existing = fileDao.getByTelegramRef(peerId, item.telegramMessageId)
                if (existing != null) {
                    fileDao.upsert(
                        existing.copy(
                            fileName = item.displayFileName,
                            folderId = item.folderId,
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
