package com.example.mini_project.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.mini_project.ble.BleManager
import com.example.mini_project.ble.advertiser.BeaconPayload
import com.example.mini_project.ble.protocol.MeshPacket
import com.example.mini_project.data.preferences.UserPreferences
import com.example.mini_project.domain.model.Acknowledgement
import com.example.mini_project.domain.model.ConnectionState
import com.example.mini_project.domain.model.ImageTransfer
import com.example.mini_project.domain.model.Message
import com.example.mini_project.domain.model.MessageStatus
import com.example.mini_project.domain.model.MessageType
import com.example.mini_project.domain.model.PacketPriority
import com.example.mini_project.domain.model.Peer
import com.example.mini_project.domain.model.Route
import com.example.mini_project.domain.model.Trek
import com.example.mini_project.mesh.peer.PeerManager
import com.example.mini_project.ui.screens.permissions.PermissionUtils
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import com.example.mini_project.data.database.TrailMeshDatabase
import com.example.mini_project.data.repository.MessageRepository
import com.example.mini_project.data.repository.PeerRepository
import com.example.mini_project.data.repository.RouteRepository
import com.example.mini_project.data.repository.TrekRepository
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.UUID

class MainViewModel(application: Application) : AndroidViewModel(application) {

    val userPreferences = UserPreferences(application)
    val localNodeId: String = userPreferences.getNodeId()

    val database = TrailMeshDatabase.getInstance(application)
    val messageRepository = MessageRepository(database)
    val peerRepository = PeerRepository(database)
    val trekRepository = TrekRepository(database)
    val routeRepository = RouteRepository(database)

    val peerManager = PeerManager(localNodeId = localNodeId, scope = viewModelScope)

    lateinit var bleManager: BleManager


    init {
        bleManager = BleManager(
            context = application,
            onBeaconDiscovered = { beacon ->
                peerManager.onBeaconReceived(beacon, userPreferences.getActiveTrekId())
            },
            onPacketReceived = { packet, device ->
                handleIncomingMeshPacket(packet, device.address)
            },
            onPeerConnectionChanged = { address, connected ->
                val peer = peerManager.getAllPeers().find { it.bluetoothAddress == address }
                if (peer != null) {
                    peerManager.updatePeerConnectionState(
                        peer.peerId,
                        if (connected) ConnectionState.CONNECTED else ConnectionState.DISCONNECTED
                    )
                }
                _activeConnectionsCount.value = peerManager.getConnectedPeers().size
            }
        )
    }


    private val _permissionsGranted = MutableStateFlow(
        PermissionUtils.hasAllRequiredPermissions(application)
    )
    val permissionsGranted: StateFlow<Boolean> = _permissionsGranted.asStateFlow()

    // Live discovered peers from PeerManager
    val peers: StateFlow<List<Peer>> = peerManager.peersFlow

    private val _messages = MutableStateFlow<List<Message>>(emptyList())
    val messages: StateFlow<List<Message>> = _messages.asStateFlow()

    private val _transfers = MutableStateFlow<List<ImageTransfer>>(emptyList())
    val transfers: StateFlow<List<ImageTransfer>> = _transfers.asStateFlow()

    private val _routes = MutableStateFlow<List<Route>>(emptyList())
    val routes: StateFlow<List<Route>> = _routes.asStateFlow()

    // Dynamic network graph adjacency list: NodeId -> Set of direct neighbor NodeIds
    private val _adjacencyList = MutableStateFlow<Map<String, Set<String>>>(emptyMap())
    val adjacencyList: StateFlow<Map<String, Set<String>>> = _adjacencyList.asStateFlow()

    // Radio status wired directly to BLE subsystem
    val isAdvertising: StateFlow<Boolean> = bleManager.isAdvertising
    val isScanning: StateFlow<Boolean> = bleManager.isScanning

    private val _activeConnectionsCount = MutableStateFlow(0)
    val activeConnectionsCount: StateFlow<Int> = _activeConnectionsCount.asStateFlow()

    // Emergency SOS active state
    val activeSosList: StateFlow<List<Message>> = _messages.combine(peers) { msgList, _ ->
        msgList.filter { it.isSos }
    }.stateIn(viewModelScope, SharingStarted.Lazily, emptyList())

    init {
        // Load persisted messages and routes from local Room database
        _messages.value = messageRepository.getAllMessages()
        _routes.value = routeRepository.getAllValidRoutes()

        refreshPermissions()

        // Sync topology and persist peers
        peerManager.onPeerDiscovered = { peer ->
            peerRepository.savePeer(peer)
            updatePeerAdjacency()
        }
        peerManager.onPeerLost = { lostPeerId ->
            peerRepository.updateConnectionState(lostPeerId, ConnectionState.DISCONNECTED)
            updatePeerAdjacency()
        }

        // Auto-start mesh beacon if permissions are granted
        if (_permissionsGranted.value && bleManager.isBluetoothEnabled.value) {
            startMeshRadio()
        }
    }


    fun refreshPermissions() {
        val granted = PermissionUtils.hasAllRequiredPermissions(getApplication())
        _permissionsGranted.value = granted
        if (granted && bleManager.isBluetoothEnabled.value && !isAdvertising.value) {
            startMeshRadio()
        }
    }

    fun startMeshRadio() {
        val payload = BeaconPayload(
            version = 1,
            nodeId = localNodeId,
            trekIdHash = BeaconPayload.computeTrekHash(userPreferences.getActiveTrekId()),
            isSosActive = userPreferences.isSosActive(),
            batteryLevel = 100
        )
        bleManager.startMeshServices(payload)
    }

    private fun updateMeshBeacon() {
        val payload = BeaconPayload(
            version = 1,
            nodeId = localNodeId,
            trekIdHash = BeaconPayload.computeTrekHash(userPreferences.getActiveTrekId()),
            isSosActive = userPreferences.isSosActive(),
            batteryLevel = 100
        )
        bleManager.updateBeaconPayload(payload)
    }

    private fun updatePeerAdjacency() {
        val currentPeers = peerManager.getAllPeers()
        val directConnected = currentPeers.filter { it.isDirectlyConnected }.map { it.peerId }.toSet()
        val currentGraph = _adjacencyList.value.toMutableMap()
        currentGraph[localNodeId] = directConnected
        _adjacencyList.value = currentGraph
    }

    fun setDisplayName(name: String) {
        userPreferences.setDisplayName(name)
    }

    fun createTrek(name: String, passkey: String?) {
        val trekId = "TRK-${UUID.randomUUID().toString().replace("-", "").take(6).uppercase()}"
        userPreferences.setActiveTrek(trekId, name)
        updateMeshBeacon()
    }

    fun joinTrek(trekId: String, trekName: String, passkey: String?) {
        userPreferences.setActiveTrek(trekId, trekName)
        updateMeshBeacon()
    }

    fun leaveTrek() {
        userPreferences.clearActiveTrek()
        peerManager.clear()
        _routes.value = emptyList()
        _adjacencyList.value = emptyMap()
        updateMeshBeacon()
    }

    fun triggerSos(alertText: String) {
        val activeTrekId = userPreferences.getActiveTrekId() ?: "DEFAULT_TREK"
        val displayName = userPreferences.getDisplayName()

        val sos = Message(
            messageId = UUID.randomUUID().toString(),
            senderId = localNodeId,
            senderName = displayName,
            destinationId = Message.BROADCAST_DESTINATION,
            trekId = activeTrekId,
            type = MessageType.SOS,
            payload = alertText.ifBlank { "EMERGENCY: Trekker in distress! Needs immediate assistance." },
            priority = PacketPriority.HIGH,
            ttl = Message.DEFAULT_TTL,
            status = MessageStatus.SENDING,
            isOutgoing = true
        )

        userPreferences.setSosActive(true)
        updateMeshBeacon()
        messageRepository.saveMessage(sos)
        _messages.value = _messages.value + sos
    }

    fun cancelSos() {
        userPreferences.setSosActive(false)
        updateMeshBeacon()
    }

    fun sendTextMessage(destinationId: String, content: String) {
        if (content.isBlank()) return
        val activeTrekId = userPreferences.getActiveTrekId() ?: return
        val displayName = userPreferences.getDisplayName()

        val msg = Message(
            messageId = UUID.randomUUID().toString(),
            senderId = localNodeId,
            senderName = displayName,
            destinationId = destinationId,
            trekId = activeTrekId,
            type = MessageType.TEXT,
            payload = content.trim(),
            priority = PacketPriority.MEDIUM,
            ttl = Message.DEFAULT_TTL,
            status = MessageStatus.QUEUED,
            isOutgoing = true
        )
        messageRepository.saveMessage(msg)
        _messages.value = _messages.value + msg
    }

    fun updateAdjacency(graph: Map<String, Set<String>>) {
        _adjacencyList.value = graph
    }

    fun updateRoutes(newRoutes: List<Route>) {
        _routes.value = newRoutes
        newRoutes.forEach { routeRepository.saveRoute(it) }
    }

    private fun handleIncomingMeshPacket(packet: MeshPacket, senderAddress: String) {
        val payloadStr = String(packet.payload, java.nio.charset.StandardCharsets.UTF_8)
        val senderPeer = peerManager.getAllPeers().find { it.peerId == packet.header.sourceId }
        val senderName = senderPeer?.displayName ?: "Node-${packet.header.sourceId}"

        when (packet.header.type) {
            MessageType.TEXT, MessageType.SOS -> {
                val incomingMsg = Message(
                    messageId = packet.header.messageId.toString(),
                    senderId = packet.header.sourceId,
                    senderName = senderName,
                    destinationId = packet.header.destinationId,
                    trekId = packet.header.trekId,
                    type = packet.header.type,
                    payload = payloadStr,
                    priority = packet.header.priority,
                    ttl = packet.header.ttl.toInt(),
                    status = MessageStatus.DELIVERED,
                    hopCount = (Message.DEFAULT_TTL - packet.header.ttl.toInt()).coerceAtLeast(0),
                    isOutgoing = false
                )
                messageRepository.saveMessage(incomingMsg)
                if (_messages.value.none { it.messageId == incomingMsg.messageId }) {
                    _messages.value = _messages.value + incomingMsg
                }
            }

            else -> {
                // Control packets
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        bleManager.cleanup()
        peerManager.destroy()
    }
}

