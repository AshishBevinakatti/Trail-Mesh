package com.example.mini_project.mesh.peer

import android.util.Log
import com.example.mini_project.ble.advertiser.BeaconPayload
import com.example.mini_project.ble.scanner.DiscoveredBeacon
import com.example.mini_project.domain.model.ConnectionState
import com.example.mini_project.domain.model.Peer
import com.example.mini_project.domain.model.SharedLocation
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap

class PeerManager(
    private val localNodeId: String,
    private val scope: CoroutineScope = CoroutineScope(Dispatchers.Default)
) {
    companion object {
        private const val TAG = "PeerManager"
        const val PEER_ALIVE_TIMEOUT_MS = 30_000L   // 30 seconds considered alive
        const val PEER_DISCONNECT_TIMEOUT_MS = 45_000L // 45 seconds mark disconnected
        const val PEER_PURGE_TIMEOUT_MS = 120_000L   // 2 minutes prune from cache
        const val GOSSIP_FRESHNESS_MS = 5 * 60_000L // gossip-learned entries stay 5 min
        private const val RSSI_SMOOTHING_FACTOR = 0.3f // EWMA alpha
    }

    // Far peers learned via neighbor gossip (never beaconed directly).
    // Kept address-less and DISCONNECTED; refreshed by each gossip round.
    private val gossipSeen = ConcurrentHashMap<String, Long>()

    private val peerMap = ConcurrentHashMap<String, Peer>()

    private val _peersFlow = MutableStateFlow<List<Peer>>(emptyList())
    val peersFlow: StateFlow<List<Peer>> = _peersFlow.asStateFlow()

    // Callbacks for topology changes
    var onPeerDiscovered: ((Peer) -> Unit)? = null
    var onPeerLost: ((String) -> Unit)? = null

    private var heartbeatPrunerJob: Job? = null

    init {
        startPruningJob()
    }

    fun isSelfNode(peerId: String): Boolean {
        if (peerId.isBlank()) return true
        val p = peerId.trim()
        val l = localNodeId.trim()
        return p.equals(l, ignoreCase = true) ||
                p.startsWith(l, ignoreCase = true) ||
                l.startsWith(p, ignoreCase = true)
    }

    fun onBeaconReceived(
        beacon: DiscoveredBeacon,
        activeTrekId: String?,
        now: Long = System.currentTimeMillis()
    ) {
        val payload = beacon.payload
        val peerId = payload.nodeId.trim()

        // Ignore our own broadcasted beacons
        if (isSelfNode(peerId)) {
            return
        }

        val existing = peerMap[peerId]
        val wasStale = existing != null && (now - existing.lastSeen) > PEER_ALIVE_TIMEOUT_MS
        // A peer heard again after a beacon gap must re-fire discovery so the
        // topology edge removed by onPeerLost() is restored and queued traffic
        // retries immediately instead of waiting for a prune/re-add cycle.
        val addressChanged = existing != null &&
            !existing.bluetoothAddress.equals(beacon.deviceAddress, ignoreCase = true)
        val smoothedRssi = if (existing != null && existing.rssi != 0) {
            (RSSI_SMOOTHING_FACTOR * beacon.rssi + (1 - RSSI_SMOOTHING_FACTOR) * existing.rssi).toInt()
        } else {
            beacon.rssi
        }

        val currentTrekHash = BeaconPayload.computeTrekHash(activeTrekId)
        val isTrekMember = activeTrekId != null && (payload.trekIdHash == currentTrekHash)

        val resolvedName = when {
            payload.displayName.isNotBlank() -> payload.displayName
            beacon.deviceName != null && !beacon.deviceName.startsWith("Trekker-") -> beacon.deviceName
            existing != null && existing.displayName.isNotBlank() && !existing.displayName.startsWith("Trekker-") -> existing.displayName
            beacon.deviceName != null -> beacon.deviceName
            else -> existing?.displayName ?: "Trekker-$peerId"
        }

        val nameChanged = existing != null && existing.displayName != resolvedName

        val updatedPeer = existing?.copy(
            displayName = resolvedName,
            lastSeen = now,
            rssi = smoothedRssi,
            batteryLevel = payload.batteryLevel,
            bluetoothAddress = beacon.deviceAddress,
            trekId = if (isTrekMember) activeTrekId else existing.trekId
        ) ?: Peer(
            peerId = peerId,
            displayName = resolvedName,
            trekId = if (isTrekMember) activeTrekId else null,
            connectionState = ConnectionState.DISCONNECTED,
            lastSeen = now,
            rssi = smoothedRssi,
            batteryLevel = payload.batteryLevel,
            bluetoothAddress = beacon.deviceAddress
        )

        val isNew = (existing == null)
        peerMap[peerId] = updatedPeer
        publishPeers()

        if (isNew || nameChanged || wasStale || addressChanged) {
            Log.d(
                TAG,
                "[PEER] Peer ${if (isNew) "discovered" else "refreshed"}: " +
                    "$peerId (${updatedPeer.displayName}) at ${smoothedRssi}dBm " +
                    "(stale=$wasStale, addressChanged=$addressChanged)"
            )
            try {
                onPeerDiscovered?.invoke(updatedPeer)
            } catch (e: Exception) {
                Log.e(TAG, "Error in onPeerDiscovered callback: ${e.message}", e)
            }
        }
    }

    fun updatePeerConnectionState(peerId: String, state: ConnectionState) {
        val peer = peerMap[peerId] ?: return
        val updated = peer.copy(connectionState = state)
        peerMap[peerId] = updated
        publishPeers()
        Log.d(TAG, "[PEER] Connection state updated for $peerId: $state")
    }

    /**
     * Record a far peer reported by a neighbor's gossip. Creates an
     * address-less DISCONNECTED entry so the node stays addressable for
     * relay routing. Deliberately does NOT fire onPeerDiscovered (that would
     * add a false direct edge) and does NOT touch lastSeen-based liveness.
     */
    fun noteGossipedPeer(peerId: String, displayName: String?, trekId: String?) {
        val id = peerId.trim()
        if (id.isBlank() || isSelfNode(id)) return
        gossipSeen[id] = System.currentTimeMillis()
        val existing = peerMap[id]
        if (existing == null) {
            peerMap[id] = Peer(
                peerId = id,
                displayName = displayName?.takeIf { it.isNotBlank() } ?: "Trekker-$id",
                trekId = trekId,
                connectionState = ConnectionState.DISCONNECTED,
                lastSeen = System.currentTimeMillis()
            )
            publishPeers()
            Log.d(TAG, "[PEER] Gossiped far peer noted: $id")
        }
    }

    fun isGossipFresh(peerId: String): Boolean {
        val seen = gossipSeen[peerId.trim()] ?: return false
        return System.currentTimeMillis() - seen < GOSSIP_FRESHNESS_MS
    }

    /**
     * Apply a GPS position received from a peer. Passing null clears it (used
     * when the peer turns location sharing off). Locations are runtime-only;
     * they are never written to the peers table.
     */
    fun updatePeerLocation(peerId: String, location: SharedLocation?) {
        val id = peerId.trim()
        if (id.isBlank() || isSelfNode(id)) return
        val peer = peerMap[id] ?: return
        val safeLocation = location?.takeIf { it.canBeUsedForDistance() }
        if (peer.location == safeLocation) return
        peerMap[id] = peer.copy(location = safeLocation)
        publishPeers()
    }

    fun clearPeerLocations() {
        var changed = false
        peerMap.entries.forEach { entry ->
            if (entry.value.location != null) {
                entry.setValue(entry.value.copy(location = null))
                changed = true
            }
        }
        if (changed) publishPeers()
    }

    fun updatePeerDisplayName(peerId: String, newName: String) {
        val trimmed = newName.trim()
        if (trimmed.isBlank()) return
        val peer = peerMap[peerId]
        if (peer == null) {
            val newPeer = Peer(
                peerId = peerId,
                displayName = trimmed,
                connectionState = ConnectionState.DISCONNECTED,
                lastSeen = System.currentTimeMillis()
            )
            peerMap[peerId] = newPeer
            publishPeers()
            try {
                onPeerDiscovered?.invoke(newPeer)
            } catch (e: Exception) {
                Log.e(TAG, "Error in onPeerDiscovered callback: ${e.message}", e)
            }
            return
        }
        if (peer.displayName == trimmed) return
        val updated = peer.copy(displayName = trimmed)
        peerMap[peerId] = updated
        publishPeers()
        try {
            onPeerDiscovered?.invoke(updated)
        } catch (e: Exception) {
            Log.e(TAG, "Error in onPeerDiscovered callback: ${e.message}", e)
        }
    }

    fun getPeer(peerId: String): Peer? {
        val trimmed = peerId.trim()
        return peerMap[trimmed]
            ?: peerMap.values.find {
                it.peerId.equals(trimmed, ignoreCase = true) ||
                it.peerId.startsWith(trimmed, ignoreCase = true) ||
                trimmed.startsWith(it.peerId, ignoreCase = true) ||
                it.bluetoothAddress?.equals(trimmed, ignoreCase = true) == true
            }
    }

    fun getAllPeers(): List<Peer> {
        return peerMap.values.toList()
    }

    fun getConnectedPeers(): List<Peer> {
        return peerMap.values.filter { it.isDirectlyConnected }
    }

    fun checkAndPruneStalePeers() {
        val now = System.currentTimeMillis()
        var changed = false

        val iterator = peerMap.entries.iterator()
        while (iterator.hasNext()) {
            val entry = iterator.next()
            val peer = entry.value
            val elapsed = now - peer.lastSeen

            if (elapsed > PEER_PURGE_TIMEOUT_MS && !isGossipFresh(peer.peerId)) {
                Log.d(TAG, "[PEER] Pruning dead peer ${peer.peerId} (not seen for ${elapsed / 1000}s)")
                iterator.remove()
                gossipSeen.remove(peer.peerId)
                changed = true
                try {
                    onPeerLost?.invoke(peer.peerId)
                } catch (e: Exception) {
                    Log.e(TAG, "Error in onPeerLost callback: ${e.message}", e)
                }
            } else if (elapsed > PEER_DISCONNECT_TIMEOUT_MS && peer.connectionState == ConnectionState.CONNECTED) {
                Log.d(TAG, "[PEER] Marking peer ${peer.peerId} disconnected (not seen for ${elapsed / 1000}s)")
                entry.setValue(peer.copy(connectionState = ConnectionState.DISCONNECTED))
                changed = true
                try {
                    onPeerLost?.invoke(peer.peerId)
                } catch (e: Exception) {
                    Log.e(TAG, "Error in onPeerLost callback: ${e.message}", e)
                }
            }
        }

        if (changed) {
            publishPeers()
        }
    }

    private fun startPruningJob() {
        heartbeatPrunerJob?.cancel()
        heartbeatPrunerJob = scope.launch {
            while (isActive) {
                delay(10_000L) // Check every 10 seconds
                checkAndPruneStalePeers()
            }
        }
    }

    private fun publishPeers() {
        _peersFlow.value = peerMap.values.toList().sortedByDescending { it.lastSeen }
    }

    fun clear() {
        peerMap.clear()
        gossipSeen.clear()
        publishPeers()
    }

    fun destroy() {
        heartbeatPrunerJob?.cancel()
        clear()
    }
}
