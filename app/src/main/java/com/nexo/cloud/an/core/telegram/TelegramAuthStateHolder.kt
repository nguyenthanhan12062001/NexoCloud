package com.nexo.cloud.an.core.telegram

import com.nexo.cloud.an.core.backup.MetadataBackupManager
import com.nexo.cloud.an.core.data.preferences.SettingsStore
import com.nexo.cloud.an.core.model.PeerType
import com.nexo.cloud.an.core.model.TelegramAuthState
import com.nexo.cloud.an.core.sync.SyncEngine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

object TelegramAuthStateHolder {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Volatile
    private var lastAutoSyncedPeerId: Long = 0L

    fun bindAutoPeerSelection(
        gateway: TelegramGateway,
        settingsStore: SettingsStore,
        syncEngine: SyncEngine,
        backupManager: MetadataBackupManager? = null
    ) {
        scope.launch {
            combine(gateway.authState, gateway.availablePeers) { auth, peers -> auth to peers }
                .distinctUntilChanged()
                .collect { (auth, peers) ->
                    if (auth !is TelegramAuthState.Connected) {
                        lastAutoSyncedPeerId = 0L
                        return@collect
                    }
                    if (peers.isNotEmpty()) {
                        val prefs = settingsStore.preferences.first()
                        val validExisting = peers.firstOrNull { it.peerId == prefs.activePeerId }
                        val target = validExisting ?: peers.first()
                        if (prefs.activePeerId != target.peerId) {
                            settingsStore.setActivePeer(target)
                        }
                        if (lastAutoSyncedPeerId != target.peerId) {
                            lastAutoSyncedPeerId = target.peerId
                            val res = syncEngine.syncPeer(target.peerId, fullRescan = false)
                            if (res.isSuccess && target.type == PeerType.SHARED_GROUP) {
                                backupManager?.pullSharedMetadataFromPeer(target.peerId)
                            }
                        }
                    }
                }
        }
    }
}
