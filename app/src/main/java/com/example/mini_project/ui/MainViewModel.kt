package com.example.mini_project.ui

import android.app.Application
import android.bluetooth.BluetoothAdapter
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.mini_project.ble.BleManager
import com.example.mini_project.ble.advertiser.BeaconPayload
import com.example.mini_project.ble.protocol.MeshPacket
import com.example.mini_project.data.database.TrailMeshDatabase
import com.example.mini_project.data.preferences.UserPreferences
import com.example.mini_project.data.repository.MessageRepository
import com.example.mini_project.data.repository.PeerRepository
import com.example.mini_project.data.repository.RouteRepository
import com.example.mini_project.data.repository.TrekRepository
import com.example.mini_project.domain.model.ConnectionState
import com.example.mini_project.domain.model.ImageTransfer
import com.example.mini_project.domain.model.Message
import com.example.mini_project.domain.model.MessageStatus
import com.example.mini_project.domain.model.MessageType
import com.example.mini_project.domain.model.PacketPriority
import com.example.mini_project.domain.model.Peer
import com.example.mini_project.domain.model.Route
import com.example.mini_project.mesh.forwarding.DuplicatePacketFilter
import com.example.mini_project.mesh.forwarding.ForwardingResult
import com.example.mini_project.mesh.forwarding.MessageForwarder
import com.example.mini_project.mesh.forwarding.StoreAndForwardEngine
import com.example.mini_project.mesh.peer.PeerManager
import com.example.mini_project.mesh.recovery.RouteRecoveryEngine
import com.example.mini_project.mesh.routing.BfsRouter
import com.example.mini_project.mesh.topology.TopologyGraph
import com.example.mini_project.resource.battery.BatteryOptimizer
import com.example.mini_project.resource.battery.PowerMode
import com.example.mini_project.security.CryptoManager
import com.example.mini_project.sos.SosManager
import com.example.mini_project.transfer.image.ImageChunker
import com.example.mini_project.transfer.image.ImageReassembler
import com.example.mini_project.transfer.scheduler.PriorityPacketScheduler
import com.example.mini_project.ui.screens.permissions.PermissionUtils
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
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
    val topologyGraph = TopologyGraph()
    val duplicateFilter = DuplicatePacketFilter()
    val batteryOptimizer = BatteryOptimizer(application)
    var cryptoManager = CryptoManager(userPreferences.getTrekPasskey())
    val imageReassembler = ImageReassembler()
    val packetScheduler = PriorityPacketScheduler(packetPacingMs = 35L)

    lateinit var bleManager: BleManager
    lateinit var messageForwarder: MessageForwarder
    lateinit var routeRecoveryEngine: RouteRecoveryEngine
    lateinit var storeAndForwardEngine: StoreAndForwardEngine
    lateinit var sosManager: SosManager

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

    private val _activeConnectionsCount = MutableStateFlow(0)
    val activeConnectionsCount: StateFlow<Int> = _activeConnectionsCount.asStateFlow()

    // Radio status wired directly to BLE subsystem
    lateinit var isAdvertising: StateFlow<Boolean>
    lateinit var isScanning: StateFlow<Boolean>
    lateinit var isBluetoothEnabled: StateFlow<Boolean>

    // Emergency SOS active state
    val activeSosList: StateFlow<List<Message>> = _messages.combine(peers) { msgList, _ ->
        msgList.filter { it.isSos }
    }.stateIn(viewModelScope, SharingStarted.Lazily, emptyList())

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

        isAdvertising = bleManager.isAdvertising
        isScanning = bleManager.isScanning
        isBluetoothEnabled = bleManager.isBluetoothEnabled

        messageForwarder = MessageForwarder(
            localNodeId = localNodeId,
            graph = topologyGraph,
            duplicateFilter = duplicateFilter,
            messageRepository = messageRepository,
            peerManager = peerManager,
            bleManager = bleManager
        )
        messageForwarder.onMessageDeliveredLocally = { _ ->
            _messages.value = messageRepository.getAllMessages()
        }
        messageForwarder.onMessageStatusUpdated = { _, _ ->
            _messages.value = messageRepository.getAllMessages()
        }
        // Live crypto reference: re-read on every send so trek changes
        // (create/join/leave rotate the passkey) take effect immediately.
        messageForwarder.cryptoProvider = { cryptoManager }

        routeRecoveryEngine = RouteRecoveryEngine(
            localNodeId = localNodeId,
            graph = topologyGraph,
            routeRepository = routeRepository,
            messageRepository = messageRepository,
            messageForwarder = messageForwarder
        )

        storeAndForwardEngine = StoreAndForwardEngine(
            localNodeId = localNodeId,
            graph = topologyGraph,
            messageRepository = messageRepository,
            messageForwarder = messageForwarder,
            scope = viewModelScope
        )

        sosManager = SosManager(
            localNodeId = localNodeId,
            scope = viewModelScope,
            sendBroadcastPacket = { packet ->
                broadcastPacket(packet)
            }
        )
        // E2E protection for SOS payloads; relays forward opaque bytes.
        sosManager.payloadEncrypt = { raw ->
            cryptoManager.takeIf { it.isEncryptionEnabled }?.encrypt(raw) ?: raw
        }
        sosManager.payloadDecrypt = { raw -> cryptoManager.decrypt(raw) }
        // Audible + haptic + system-notification alarm for incoming distress.
        // Previously this callback was never assigned, so a delivered SOS was a
        // silent DB row nobody noticed unless staring at the SOS screen.
        sosManager.onEmergencyAlertReceived = { alert ->
            triggerSosAlarm(alert)
        }

        // Load persisted messages and routes from local Room database
        _messages.value = messageRepository.getAllMessages()
        _routes.value = routeRepository.getAllValidRoutes()

        // Clean up any legacy self-peer records from database
        peerRepository.deletePeer(localNodeId)
        if (localNodeId.length >= 6) {
            peerRepository.deletePeer(localNodeId.take(6))
        }

        refreshPermissions()

        // Sync topology, route recovery, and persist peers
        peerManager.onPeerDiscovered = { peer ->
            if (!peerManager.isSelfNode(peer.peerId)) {
                peerRepository.savePeer(peer)
                topologyGraph.addEdge(localNodeId, peer.peerId)
                _adjacencyList.value = topologyGraph.getSnapshot()
                val directRoute = Route.direct(localNodeId, peer.peerId)
                routeRepository.saveRoute(directRoute)
                _routes.value = routeRepository.getAllValidRoutes()
                storeAndForwardEngine.processPendingRetries()
                broadcastTopologyGossip()
            }
        }

        peerManager.onPeerLost = { lostPeerId ->
            peerRepository.updateConnectionState(lostPeerId, ConnectionState.DISCONNECTED)
            // Beacon/GATT loss of a peer others still gossip about = my link
            // died, not the node: drop only my edge so relay paths survive.
            if (peerManager.isGossipFresh(lostPeerId)) {
                routeRecoveryEngine.onDirectLinkLost(lostPeerId)
            } else {
                routeRecoveryEngine.onNodeLost(lostPeerId)
            }
            _adjacencyList.value = topologyGraph.getSnapshot()
            _routes.value = routeRepository.getAllValidRoutes()
            broadcastTopologyGossip()
        }

        // Start priority packet scheduler worker loop
        packetScheduler.start(viewModelScope) { scheduledItem ->
            val target = scheduledItem.destinationAddress
            if (target != null) {
                var ok = false
                bleManager.sendPacket(target, scheduledItem.packet) { success ->
                    ok = success
                }
                true
            } else {
                broadcastPacket(scheduledItem.packet)
                true
            }
        }

        // Start background store-and-forward retry loop
        storeAndForwardEngine.start()

        // Periodic neighbor gossip so far peers stay routable (A->B->C)
        startTopologyGossip()

        // Auto-start mesh beacon if permissions are granted
        if (_permissionsGranted.value && bleManager.isBluetoothEnabled.value) {
            startMeshRadio()
        }
    }

    private var gossipJob: kotlinx.coroutines.Job? = null

    private fun startTopologyGossip() {
        gossipJob?.cancel()
        gossipJob = viewModelScope.launch {
            while (isActive) {
                delay(TOPOLOGY_GOSSIP_INTERVAL_MS)
                broadcastTopologyGossip()
            }
        }
    }

    /**
     * Advertise my known same-trek neighbors (PEER_INFO v2). Receivers merge
     * the reported edges, so nodes two hops away become routable without ever
     * hearing each other's beacons. Repeats + TTL flood carry it multi-hop.
     */
    fun broadcastTopologyGossip() {
        val trekId = userPreferences.getActiveTrekId() ?: "DEFAULT_TREK"
        val neighbors = peerManager.getAllPeers()
            .filter { !peerManager.isSelfNode(it.peerId) && it.trekId == trekId }
            .map { it.peerId.trim() }
            .filter { it.isNotBlank() }
            .distinct()
        val payload = com.example.mini_project.mesh.peer.TopologyGossip.build(
            userPreferences.getDisplayName(), neighbors
        )
        val packet = MeshPacket.create(
            type = MessageType.PEER_INFO,
            messageId = UUID.randomUUID(),
            sourceId = localNodeId,
            destinationId = Message.BROADCAST_DESTINATION,
            trekId = trekId,
            ttl = TOPOLOGY_GOSSIP_TTL,
            priority = PacketPriority.MEDIUM,
            payload = payload
        )
        broadcastPacket(packet)
    }

    /**
     * Merge a received gossip round: refresh display name, absorb reported
     * edges, and note previously unknown far peers (address-less, relayable).
     *
     * Flooded rounds can arrive from nodes that are NOT direct neighbors, so
     * unknown senders are only noted as gossiped — never given a direct edge
     * (that would route straight at an unreachable peer).
     */
    private fun handleTopologyGossip(packet: MeshPacket) {
        val gossip = com.example.mini_project.mesh.peer.TopologyGossip.parse(packet.payload)
            ?: return
        val senderId = packet.header.sourceId.trim()
        if (senderId.isBlank() || peerManager.isSelfNode(senderId)) return
        val trekId = userPreferences.getActiveTrekId() ?: "DEFAULT_TREK"
        if (peerManager.getPeer(senderId) != null) {
            if (gossip.displayName.isNotBlank()) {
                peerManager.updatePeerDisplayName(senderId, gossip.displayName)
                peerManager.getPeer(senderId)?.let { peerRepository.savePeer(it) }
            }
        } else {
            peerManager.noteGossipedPeer(senderId, gossip.displayName, trekId)
        }
        val known = gossip.neighbors.filter { !peerManager.isSelfNode(it) }
        if (known.isEmpty()) return
        topologyGraph.mergeExternalAdjacency(senderId, known)
        _adjacencyList.value = topologyGraph.getSnapshot()
        var added = false
        for (id in known) {
            if (peerManager.getPeer(id) == null) {
                peerManager.noteGossipedPeer(id, null, trekId)
                added = true
            }
        }
        if (added) {
            storeAndForwardEngine.processPendingRetries()
            android.util.Log.d("MainViewModel", "[GOSSIP] Learned ${known.size} edge(s) via $senderId")
        }
    }

    // Last broadcast fan-out size, observed by the SOS screen ("pulse reached N").
    private val _lastBroadcastReach = MutableStateFlow(-1)
    val lastBroadcastReach: StateFlow<Int> = _lastBroadcastReach.asStateFlow()

    fun broadcastPacket(packet: MeshPacket) {
        // Fan out to ALL known peers with a BT address (connected + discovered),
        // not just GATT-connected ones. Discovered peers sit in DISCONNECTED until
        // something opens GATT (only ChatScreen auto-connects), so restricting to
        // connected peers meant SOS/PEER_INFO shouted into empty air whenever the
        // user had never opened chat. gattClient.sendPacket() connects on demand.
        val targets = (peerManager.getConnectedPeers() + peerManager.getAllPeers())
            .mapNotNull { it.bluetoothAddress }
            .distinct()
        _lastBroadcastReach.value = targets.size
        if (targets.isEmpty()) {
            android.util.Log.w("MainViewModel", "[BC] broadcast ${packet.header.type}: no known peers with BT address, dropping ${packet.header.messageId}")
            return
        }
        android.util.Log.d("MainViewModel", "[BC] broadcast ${packet.header.type} ${packet.header.messageId} to ${targets.size} peer(s)")
        targets.forEach { addr ->
            packetScheduler.enqueue(packet, addr)
        }
    }

    fun refreshPermissions() {
        val granted = PermissionUtils.hasAllRequiredPermissions(getApplication())
        _permissionsGranted.value = granted
        val btEnabled = bleManager.refreshBluetoothState()
        if (granted && btEnabled && !isAdvertising.value) {
            startMeshRadio()
        }
    }

    fun startMeshRadio() {
        val payload = BeaconPayload(
            version = 1,
            nodeId = localNodeId,
            trekIdHash = BeaconPayload.computeTrekHash(userPreferences.getActiveTrekId()),
            isSosActive = userPreferences.isSosActive(),
            batteryLevel = batteryOptimizer.batteryLevel.value,
            displayName = userPreferences.getDisplayName()
        )
        bleManager.startMeshServices(payload)
    }

    private fun updateMeshBeacon() {
        val payload = BeaconPayload(
            version = 1,
            nodeId = localNodeId,
            trekIdHash = BeaconPayload.computeTrekHash(userPreferences.getActiveTrekId()),
            isSosActive = userPreferences.isSosActive(),
            batteryLevel = batteryOptimizer.batteryLevel.value,
            displayName = userPreferences.getDisplayName()
        )
        bleManager.updateBeaconPayload(payload)
    }

    fun setDisplayName(name: String) {
        val trimmed = name.trim()
        if (trimmed.isBlank()) return
        userPreferences.setDisplayName(trimmed)
        updateMeshBeacon()
        broadcastPeerInfo(trimmed)
    }

    private fun broadcastPeerInfo(displayName: String) {
        // Gossip round doubles as the display-name broadcast (v2 JSON).
        broadcastTopologyGossip()
    }

    fun createTrek(name: String, passkey: String?) {
        val trekId = "TRK-${UUID.randomUUID().toString().replace("-", "").take(6).uppercase()}"
        userPreferences.setActiveTrek(trekId, name)
        userPreferences.setTrekPasskey(passkey)
        cryptoManager = CryptoManager(passkey)
        updateMeshBeacon()
        broadcastTopologyGossip()
    }

    fun joinTrek(trekId: String, trekName: String, passkey: String?) {
        userPreferences.setActiveTrek(trekId, trekName)
        userPreferences.setTrekPasskey(passkey)
        cryptoManager = CryptoManager(passkey)
        updateMeshBeacon()
        broadcastTopologyGossip()
    }

    fun leaveTrek() {
        userPreferences.clearActiveTrek()
        peerManager.clear()
        topologyGraph.clear()
        cryptoManager = CryptoManager(null)
        _routes.value = emptyList()
        _adjacencyList.value = emptyMap()
        updateMeshBeacon()
    }

    fun triggerSos(alertText: String) {
        val activeTrekId = userPreferences.getActiveTrekId() ?: "DEFAULT_TREK"
        val displayName = userPreferences.getDisplayName()

        val text = alertText.ifBlank { "EMERGENCY: Trekker in distress! Needs immediate assistance." }
        userPreferences.setSosActive(true)
        batteryOptimizer.setPowerMode(PowerMode.EMERGENCY_SOS)
        sosManager.triggerLocalSos(activeTrekId, displayName, text)

        val sos = Message(
            messageId = UUID.randomUUID().toString(),
            senderId = localNodeId,
            senderName = displayName,
            destinationId = Message.BROADCAST_DESTINATION,
            trekId = activeTrekId,
            type = MessageType.SOS,
            payload = text,
            priority = PacketPriority.HIGH,
            ttl = Message.DEFAULT_TTL,
            status = MessageStatus.SENDING,
            isOutgoing = true
        )

        updateMeshBeacon()
        messageRepository.saveMessage(sos)
        _messages.value = messageRepository.getAllMessages()
    }

    fun cancelSos() {
        val activeTrekId = userPreferences.getActiveTrekId() ?: "DEFAULT_TREK"
        val displayName = userPreferences.getDisplayName()

        userPreferences.setSosActive(false)
        batteryOptimizer.setPowerMode(PowerMode.ACTIVE_HIKING)
        sosManager.cancelLocalSos(activeTrekId, displayName)
        updateMeshBeacon()
    }

    fun sendTextMessage(destinationId: String, content: String) {
        if (content.isBlank()) return
        val activeTrekId = userPreferences.getActiveTrekId() ?: "DEFAULT_TREK"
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
        _messages.value = messageRepository.getAllMessages()

        messageForwarder.sendOutgoingMessage(msg) { _ ->
            _messages.value = messageRepository.getAllMessages()
        }
    }

    /** Manual resend from tapping a stuck/failed bubble: fresh retry budget. */
    fun resendMessage(messageId: String) {
        val msg = messageRepository.resetMessageForRetry(messageId) ?: return
        _messages.value = messageRepository.getAllMessages()
        messageForwarder.sendOutgoingMessage(msg) { _ ->
            _messages.value = messageRepository.getAllMessages()
        }
    }

    fun sendImageTransfer(destinationId: String, imageBytes: ByteArray) {
        val activeTrekId = userPreferences.getActiveTrekId() ?: "DEFAULT_TREK"
        if (!batteryOptimizer.isBulkTransferAllowed()) return

        val transferId = UUID.randomUUID()
        val packets = ImageChunker.chunkImage(
            transferId = transferId,
            sourceId = localNodeId,
            destinationId = destinationId,
            trekId = activeTrekId,
            imageData = imageBytes
        )

        val targetPeer = peerManager.getPeer(destinationId)
        val targetAddr = targetPeer?.bluetoothAddress

        packets.forEach { packet ->
            packetScheduler.enqueue(packet, targetAddr)
        }
    }

    fun connectToPeer(deviceAddressOrPeerId: String): Boolean {
        val peer = peerManager.getPeer(deviceAddressOrPeerId)
        val addr = peer?.bluetoothAddress ?: deviceAddressOrPeerId
        return if (BluetoothAdapter.checkBluetoothAddress(addr)) {
            bleManager.connectToPeer(addr)
        } else {
            false
        }
    }

    fun updateAdjacency(graph: Map<String, Set<String>>) {
        _adjacencyList.value = graph
    }

    fun updateRoutes(newRoutes: List<Route>) {
        _routes.value = newRoutes
        newRoutes.forEach { routeRepository.saveRoute(it) }
    }

    fun getRouteTo(destinationId: String): Route? {
        val cached = routeRepository.getRoute(localNodeId, destinationId)
        if (cached != null && cached.isValid) return cached
        return BfsRouter.findShortestRoute(topologyGraph, localNodeId, destinationId)?.also {
            routeRepository.saveRoute(it)
        }
    }

    private fun handleIncomingMeshPacket(packet: MeshPacket, senderAddress: String) {
        // 1. Verify CRC-32 checksum integrity
        if (!packet.isChecksumValid()) {
            android.util.Log.w("MainViewModel", "[RX] CORRUPTED from $senderAddress, dropping")
            return
        }

        // 2. Process via message forwarder for loop prevention, multi-hop relay or local delivery
        val result = messageForwarder.processIncomingPacket(packet, senderAddress)

        // ACKs only update the original message status inside the forwarder;
        // refresh the UI list so SENDING -> DELIVERED flips promptly.
        if (packet.header.type == MessageType.ACK) {
            _messages.value = messageRepository.getAllMessages()
            return
        }

        if (result == ForwardingResult.DELIVERED_LOCALLY) {
            when (packet.header.type) {
                MessageType.SOS -> {
                    sosManager.handleIncomingSosPacket(packet)
                    val incomingSos = Message(
                        messageId = packet.header.messageId.toString(),
                        senderId = packet.header.sourceId.trim(),
                        senderName = peerManager.getPeer(packet.header.sourceId.trim())?.displayName
                            ?: "Node-${packet.header.sourceId.trim()}",
                        destinationId = packet.header.destinationId.trim(),
                        trekId = packet.header.trekId.trim(),
                        type = MessageType.SOS,
                        payload = String(packet.payload, Charsets.UTF_8),
                        priority = PacketPriority.HIGH,
                        ttl = packet.header.ttl.toInt(),
                        status = MessageStatus.DELIVERED,
                        hopCount = (Message.DEFAULT_TTL - packet.header.ttl.toInt()).coerceAtLeast(0),
                        isOutgoing = false
                    )
                    messageRepository.saveMessage(incomingSos)
                    _messages.value = messageRepository.getAllMessages()
                }

                MessageType.TEXT -> {
                    val decryptedBytes = cryptoManager.decrypt(packet.payload) ?: packet.payload
                    val text = String(decryptedBytes, Charsets.UTF_8)
                    val incomingMsg = Message(
                        messageId = packet.header.messageId.toString(),
                        senderId = packet.header.sourceId.trim(),
                        senderName = peerManager.getPeer(packet.header.sourceId.trim())?.displayName
                            ?: "Node-${packet.header.sourceId.trim()}",
                        destinationId = packet.header.destinationId.trim(),
                        trekId = packet.header.trekId.trim(),
                        type = MessageType.TEXT,
                        payload = text,
                        priority = packet.header.priority,
                        ttl = packet.header.ttl.toInt(),
                        status = MessageStatus.DELIVERED,
                        hopCount = (Message.DEFAULT_TTL - packet.header.ttl.toInt()).coerceAtLeast(0),
                        isOutgoing = false
                    )
                    messageRepository.saveMessage(incomingMsg)
                    _messages.value = messageRepository.getAllMessages()
                    // Announce the chat unless the user is already viewing it.
                    notifyIncomingChat(incomingMsg)
                }

                MessageType.IMAGE_START -> {
                    imageReassembler.onStartPacket(packet)
                }

                MessageType.IMAGE_CHUNK -> {
                    val pair = imageReassembler.onChunkPacket(packet)
                    if (pair != null && pair.second) {
                        imageReassembler.assemble(packet.header.messageId.toString())
                    }
                }

                MessageType.PEER_INFO -> {
                    // v2 gossip round: absorb reported edges + note far peers.
                    // Legacy v1 senders transmit a plain display name instead.
                    val gossip = com.example.mini_project.mesh.peer.TopologyGossip.parse(packet.payload)
                    if (gossip != null) {
                        handleTopologyGossip(packet)
                    } else {
                        val newName = String(packet.payload, Charsets.UTF_8).trim()
                        val senderId = packet.header.sourceId.trim()
                        if (newName.isNotBlank() && senderId.isNotBlank() &&
                            !peerManager.isSelfNode(senderId)
                        ) {
                            if (peerManager.getPeer(senderId) != null) {
                                peerManager.updatePeerDisplayName(senderId, newName)
                                peerManager.getPeer(senderId)?.let { peerRepository.savePeer(it) }
                            } else {
                                peerManager.noteGossipedPeer(
                                    senderId, newName,
                                    userPreferences.getActiveTrekId() ?: "DEFAULT_TREK"
                                )
                            }
                        }
                    }
                }

                else -> {}
            }
        }
    }

    // ---- SOS alarm control (stoppable ringtone + tracked notifications) ----
    private var activeSosRingtone: android.media.Ringtone? = null
    private var sosAlarmStopJob: kotlinx.coroutines.Job? = null
    private val activeSosNotificationIds = mutableSetOf<Int>()

    companion object {
        const val TOPOLOGY_GOSSIP_INTERVAL_MS = 30_000L
        const val TOPOLOGY_GOSSIP_TTL = 4
        const val SOS_ALARM_TIMEOUT_MS = 90_000L
        const val SOS_ACTION_VIEW = "sos_view"
        const val SOS_ACTION_MUTE = "sos_mute"
        const val SOS_ACTION_REPLY = "sos_reply"
        const val SOS_ACTION_CHAT_OPEN = "chat_open"
        const val EXTRA_SOS_ACTION = "extra_sos_action"
        const val EXTRA_SOS_ALERT_ID = "extra_sos_alert_id"
        const val EXTRA_SOS_SENDER_ID = "extra_sos_sender_id"
        const val EXTRA_CHAT_PEER_ID = "extra_chat_peer_id"
    }

    /** Peer whose chat is currently open on screen (null = no chat open). */
    @Volatile
    var activeChatPeerId: String? = null
        private set

    /**
     * Called by ChatScreen on enter/exit. Opening a chat also clears any
     * pending notification for that peer (messages already seen).
     */
    fun setActiveChat(peerId: String?) {
        activeChatPeerId = peerId?.trim()?.takeIf { it.isNotBlank() }
        if (peerId != null) cancelChatNotification(peerId)
    }

    private fun isViewingChatWith(senderId: String): Boolean {
        val active = activeChatPeerId ?: return false
        val sender = senderId.trim()
        return active.equals(sender, ignoreCase = true) ||
            active.startsWith(sender, ignoreCase = true) ||
            sender.startsWith(active, ignoreCase = true)
    }

    /**
     * "X is texting you" notification for an incoming chat message. Skipped
     * when the user already has that chat open. Tap opens the chat (singleTop
     * resume, never a restart). One notification slot per sender.
     */
    private fun notifyIncomingChat(msg: Message) {
        if (msg.isOutgoing || isViewingChatWith(msg.senderId)) return
        try {
            val app = getApplication<Application>()
            val senderLabel = msg.senderName.ifBlank { msg.senderId }
            // v2 channel: HIGH importance so the notification POPS over the
            // screen (heads-up) instead of hiding in the shade. New id because
            // Android never upgrades an already-created channel's importance.
            val channelId = "trailmesh_chat_v2"
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
                app.getSystemService(android.app.NotificationManager::class.java)
                    ?.createNotificationChannel(
                        android.app.NotificationChannel(
                            channelId,
                            "Chat messages",
                            android.app.NotificationManager.IMPORTANCE_HIGH
                        ).apply { description = "Incoming mesh chat messages" }
                    )
            }
            val mutFlag = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.M)
                android.app.PendingIntent.FLAG_IMMUTABLE else 0
            val openChat = android.app.PendingIntent.getActivity(
                app,
                ("chat" + msg.senderId.trim()).hashCode(),
                android.content.Intent(app, com.example.mini_project.MainActivity::class.java)
                    .setAction("com.example.mini_project.CHAT_OPEN")
                    .addFlags(android.content.Intent.FLAG_ACTIVITY_SINGLE_TOP or android.content.Intent.FLAG_ACTIVITY_CLEAR_TOP)
                    .putExtra(EXTRA_SOS_ACTION, SOS_ACTION_CHAT_OPEN)
                    .putExtra(EXTRA_CHAT_PEER_ID, msg.senderId.trim()),
                android.app.PendingIntent.FLAG_UPDATE_CURRENT or mutFlag
            )
            val notification = androidx.core.app.NotificationCompat.Builder(app, channelId)
                .setSmallIcon(com.example.mini_project.R.mipmap.ic_launcher)
                .setContentTitle(senderLabel)
                .setContentText(msg.payload)
                .setStyle(androidx.core.app.NotificationCompat.BigTextStyle().bigText(msg.payload))
                .setPriority(androidx.core.app.NotificationCompat.PRIORITY_HIGH)
                .setDefaults(androidx.core.app.NotificationCompat.DEFAULT_ALL)
                .setCategory(androidx.core.app.NotificationCompat.CATEGORY_MESSAGE)
                .setAutoCancel(true)
                .setContentIntent(openChat)
                .build()
            val canNotify = android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.TIRAMISU ||
                androidx.core.content.ContextCompat.checkSelfPermission(
                    app, android.Manifest.permission.POST_NOTIFICATIONS
                ) == android.content.pm.PackageManager.PERMISSION_GRANTED
            if (canNotify) {
                androidx.core.app.NotificationManagerCompat.from(app)
                    .notify(msg.senderId.trim().hashCode(), notification)
            }
        } catch (e: Exception) {
            android.util.Log.w("MainViewModel", "[CHAT] notify failed: ${e.message}")
        }
    }

    fun cancelChatNotification(peerId: String) {
        try {
            androidx.core.app.NotificationManagerCompat.from(getApplication())
                .cancel(peerId.trim().hashCode())
        } catch (e: Exception) {}
    }

    private val _sosNavEvent = kotlinx.coroutines.flow.MutableSharedFlow<String>(extraBufferCapacity = 1)
    val sosNavEvent: kotlinx.coroutines.flow.SharedFlow<String> = _sosNavEvent.asSharedFlow()

    /** Stop any ringing SOS tone, its auto-stop timer and tracked notifications. */
    fun stopSosAlarm() {
        try { sosAlarmStopJob?.cancel() } catch (e: Exception) {}
        sosAlarmStopJob = null
        try {
            activeSosRingtone?.let { if (it.isPlaying) it.stop() }
        } catch (e: Exception) {
            android.util.Log.w("MainViewModel", "[SOS] ringtone stop failed: ${e.message}")
        }
        activeSosRingtone = null
        try {
            val nm = androidx.core.app.NotificationManagerCompat.from(getApplication())
            activeSosNotificationIds.toList().forEach { nm.cancel(it) }
            activeSosNotificationIds.clear()
        } catch (e: Exception) {
            android.util.Log.w("MainViewModel", "[SOS] notification cancel failed: ${e.message}")
        }
    }

    fun cancelSosNotification(alertId: String) {
        try {
            androidx.core.app.NotificationManagerCompat.from(getApplication()).cancel(alertId.hashCode())
            activeSosNotificationIds.remove(alertId.hashCode())
        } catch (e: Exception) {}
    }

    /**
     * Handle a notification tap / action button. Called from MainActivity for
     * both cold-start and onNewIntent (singleTop) deliveries.
     */
    fun handleSosNotificationAction(action: String?, alertId: String?, senderId: String?) {
        if (action == SOS_ACTION_CHAT_OPEN) {
            // senderId carries the chat peer for CHAT_OPEN intents.
            if (!senderId.isNullOrBlank()) {
                cancelChatNotification(senderId)
                _sosNavEvent.tryEmit("chat/${senderId.trim()}")
            }
            return
        }
        when (action) {
            SOS_ACTION_MUTE -> {
                if (!alertId.isNullOrBlank()) cancelSosNotification(alertId)
                if (activeSosNotificationIds.isEmpty()) stopSosAlarm() else stopSosAlarmSoundOnly()
            }
            SOS_ACTION_REPLY -> {
                if (!alertId.isNullOrBlank()) cancelSosNotification(alertId)
                stopSosAlarmSoundOnly()
                if (!senderId.isNullOrBlank()) {
                    sendTextMessage(senderId.trim(), "I'm coming to help — stay where you are!")
                    _sosNavEvent.tryEmit("chat/${senderId.trim()}")
                } else {
                    _sosNavEvent.tryEmit("sos")
                }
            }
            else -> { // SOS_ACTION_VIEW or plain content tap
                stopSosAlarm()
                _sosNavEvent.tryEmit("sos")
            }
        }
    }

    private fun stopSosAlarmSoundOnly() {
        try { sosAlarmStopJob?.cancel() } catch (e: Exception) {}
        sosAlarmStopJob = null
        try {
            activeSosRingtone?.let { if (it.isPlaying) it.stop() }
        } catch (e: Exception) {}
        activeSosRingtone = null
    }

    /**
     * Loud SOS alarm: system notification (HIGH channel) + SOS vibration
     * pattern (... --- ...) + alarm ringtone. Runs on the BLE callback thread,
     * so everything is guarded — an alarm failure must never break packet flow.
     */
    private fun triggerSosAlarm(alert: com.example.mini_project.sos.DistressAlert) {
        // Never overlap tones: a second SOS restarts (not stacks) the alarm.
        stopSosAlarmSoundOnly()
        try {
            val app = getApplication<Application>()
            val senderLabel = alert.senderName.ifBlank { alert.senderId }
            val notifId = alert.alertId.hashCode()

            // 1. System notification on a dedicated HIGH-importance channel
            try {
                val channelId = "trailmesh_sos"
                val nm = app.getSystemService(android.app.NotificationManager::class.java)
                if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
                    nm?.createNotificationChannel(
                        android.app.NotificationChannel(
                            channelId,
                            "Emergency SOS",
                            android.app.NotificationManager.IMPORTANCE_HIGH
                        ).apply { description = "Distress alerts from trek members" }
                    )
                }
                // Resume (don't restart) the existing task: singleTop + CLEAR_TOP.
                // Extras route the tap in MainActivity.onNewIntent/onCreate.
                val mutFlag = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.M)
                    android.app.PendingIntent.FLAG_IMMUTABLE else 0
                fun sosIntent(action: String, requestCode: Int): android.app.PendingIntent {
                    val i = android.content.Intent(app, com.example.mini_project.MainActivity::class.java)
                        .setAction("com.example.mini_project.SOS_$action")
                        .addFlags(android.content.Intent.FLAG_ACTIVITY_SINGLE_TOP or android.content.Intent.FLAG_ACTIVITY_CLEAR_TOP)
                        .putExtra(EXTRA_SOS_ACTION, action)
                        .putExtra(EXTRA_SOS_ALERT_ID, alert.alertId)
                        .putExtra(EXTRA_SOS_SENDER_ID, alert.senderId)
                    return android.app.PendingIntent.getActivity(
                        app, requestCode, i,
                        android.app.PendingIntent.FLAG_UPDATE_CURRENT or mutFlag
                    )
                }
                val notification = androidx.core.app.NotificationCompat.Builder(app, channelId)
                    .setSmallIcon(com.example.mini_project.R.mipmap.ic_launcher)
                    .setContentTitle("SOS from $senderLabel")
                    .setContentText(alert.messageText)
                    .setStyle(androidx.core.app.NotificationCompat.BigTextStyle().bigText(alert.messageText))
                    .setPriority(androidx.core.app.NotificationCompat.PRIORITY_MAX)
                    .setCategory(androidx.core.app.NotificationCompat.CATEGORY_ALARM)
                    .setAutoCancel(true)
                    .setOngoing(false)
                    .setContentIntent(sosIntent(SOS_ACTION_VIEW, notifId))
                    .addAction(0, "I'm coming", sosIntent(SOS_ACTION_REPLY, notifId + 1))
                    .addAction(0, "Mute alarm", sosIntent(SOS_ACTION_MUTE, notifId + 2))
                    .build()
                val canNotify = android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.TIRAMISU ||
                    androidx.core.content.ContextCompat.checkSelfPermission(
                        app, android.Manifest.permission.POST_NOTIFICATIONS
                    ) == android.content.pm.PackageManager.PERMISSION_GRANTED
                if (canNotify) {
                    androidx.core.app.NotificationManagerCompat.from(app).notify(notifId, notification)
                    activeSosNotificationIds.add(notifId)
                } else {
                    android.util.Log.w("MainViewModel", "[SOS] POST_NOTIFICATIONS not granted, skipping system notification (vibrate+sound still fire)")
                }
            } catch (e: Exception) {
                android.util.Log.w("MainViewModel", "[SOS] notification failed: ${e.message}")
            }

            // 2. SOS vibration pattern (... --- ...)
            try {
                val pattern = longArrayOf(0, 300, 200, 300, 200, 700, 200, 700, 200, 700, 300, 300, 200, 300)
                if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
                    val vm = app.getSystemService(android.os.VibratorManager::class.java)
                    vm?.defaultVibrator?.vibrate(
                        android.os.VibrationEffect.createWaveform(pattern, -1)
                    )
                } else {
                    @Suppress("DEPRECATION")
                    val vib = app.getSystemService(android.content.Context.VIBRATOR_SERVICE) as? android.os.Vibrator
                    if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
                        vib?.vibrate(android.os.VibrationEffect.createWaveform(pattern, -1))
                    } else {
                        @Suppress("DEPRECATION")
                        vib?.vibrate(pattern, -1)
                    }
                }
            } catch (e: Exception) {
                android.util.Log.w("MainViewModel", "[SOS] vibration failed: ${e.message}")
            }

            // 3. Alarm ringtone (falls back to notification sound).
            // Held in activeSosRingtone so any action / timeout can stop it.
            try {
                val uri = android.media.RingtoneManager.getDefaultUri(android.media.RingtoneManager.TYPE_ALARM)
                    ?: android.media.RingtoneManager.getDefaultUri(android.media.RingtoneManager.TYPE_NOTIFICATION)
                val tone = uri?.let { android.media.RingtoneManager.getRingtone(app, it) }
                if (tone != null) {
                    activeSosRingtone = tone
                    tone.play()
                    sosAlarmStopJob = viewModelScope.launch {
                        kotlinx.coroutines.delay(SOS_ALARM_TIMEOUT_MS)
                        android.util.Log.d("MainViewModel", "[SOS] alarm auto-stop after timeout")
                        stopSosAlarm()
                    }
                }
            } catch (e: Exception) {
                android.util.Log.w("MainViewModel", "[SOS] ringtone failed: ${e.message}")
            }
        } catch (e: Exception) {
            android.util.Log.e("MainViewModel", "[SOS] alarm failed: ${e.message}")
        }
    }

    override fun onCleared() {
        super.onCleared()
        try { gossipJob?.cancel() } catch (e: Exception) {}
        gossipJob = null
        stopSosAlarm()
        batteryOptimizer.unregister()
        packetScheduler.stop()
        sosManager.clear()
        storeAndForwardEngine.stop()
        bleManager.cleanup()
        peerManager.destroy()
    }
}
