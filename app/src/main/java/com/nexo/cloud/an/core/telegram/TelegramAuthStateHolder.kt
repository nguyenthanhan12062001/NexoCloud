package com.nexo.cloud.an.core.telegram

import com.nexo.cloud.an.core.data.preferences.SettingsStore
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

    fun bindAutoPeerSelection(
        gateway: TelegramGateway,
        settingsStore: SettingsStore,
        syncEngine: SyncEngine
    ) {
        scope.launch {
            combine(gateway.authState, gateway.availablePeers) { auth, peers -> auth to peers }
                .distinctUntilChanged()
                .collect { (auth, peers) ->
                    if (auth is TelegramAuthState.Connected && peers.isNotEmpty()) {
                        val prefs = settingsStore.preferences.first()
                        val validExisting = peers.firstOrNull { it.peerId == prefs.activePeerId }
                        val target = validExisting ?: peers.first()
                        if (prefs.activePeerId != target.peerId) {
                            settingsStore.setActivePeer(target)
                        }
                        syncEngine.syncPeer(target.peerId, fullRescan = false)
                    }
                }
        }
    }
}
