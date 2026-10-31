package com.example.mini_project.ui

import android.app.Application
import android.bluetooth.BluetoothAdapter
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.mini_project.ble.BleManager
import com.example.mini_project.ble.advertiser.BeaconPayload
import com.example.mini_project.ble.protocol.MeshPacket
import com.example.mini_project.data.database.TrailMeshDatabase
import com.example.mini_project.data.preferences.UserPreferences
import com.example.mini_project.data.repository.ConversationReadRepository
import com.example.mini_project.data.repository.ImageTransferRepository
import com.example.mini_project.data.repository.MessageRepository
import com.example.mini_project.data.repository.PeerRepository
import com.example.mini_project.data.repository.RouteRepository
import com.example.mini_project.data.repository.TrekRepository
import com.example.mini_project.domain.conversation.ConversationBuilder
import com.example.mini_project.domain.model.ConnectionState
import com.example.mini_project.domain.model.Conversation
import com.example.mini_project.domain.model.ImageTransfer
import com.example.mini_project.domain.model.Message
import com.example.mini_project.domain.model.MessageStatus
import com.example.mini_project.domain.model.MessageType
import com.example.mini_project.domain.model.PacketPriority
import com.example.mini_project.domain.model.Peer
import com.example.mini_project.domain.model.PeerIdentity
import com.example.mini_project.domain.model.Route
import com.example.mini_project.domain.model.TransferStatus
import com.example.mini_project.domain.model.TransferTransport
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
import com.example.mini_project.transfer.classic.ClassicImageProtocol
import com.example.mini_project.transfer.classic.ClassicImageTransport
import com.example.mini_project.transfer.classic.ClassicIncomingImage
import com.example.mini_project.transfer.classic.ClassicSendResult
import com.example.mini_project.transfer.image.ImageChunker
import com.example.mini_project.transfer.image.ImagePrepareResult
import com.example.mini_project.transfer.image.ImagePreparer
import com.example.mini_project.transfer.image.ImageQualityPreset
import com.example.mini_project.transfer.image.ImageReassembler
import com.example.mini_project.transfer.image.ImageStore
import com.example.mini_project.transfer.image.ReassemblySession
import com.example.mini_project.transfer.scheduler.PriorityPacketScheduler
import com.example.mini_project.ui.screens.permissions.PermissionUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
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
import java.io.File
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import kotlin.coroutines.resume

class MainViewModel(application: Application) : AndroidViewModel(application) {

    val userPreferences = UserPreferences(application)
    val localNodeId: String = userPreferences.getNodeId()

    val database = TrailMeshDatabase.getInstance(application)
    val messageRepository = MessageRepository(database)
    val peerRepository = PeerRepository(database)
    val trekRepository = TrekRepository(database)
    val routeRepository = RouteRepository(database)
    val imageTransferRepository = ImageTransferRepository(database)
    val conversationReadRepository = ConversationReadRepository(database)

    val peerManager = PeerManager(localNodeId = localNodeId, scope = viewModelScope)
    val topologyGraph = TopologyGraph()
    val duplicateFilter = DuplicatePacketFilter()
    val batteryOptimizer = BatteryOptimizer(application)
    var cryptoManager = CryptoManager(userPreferences.getTrekPasskey())
    val imageReassembler = ImageReassembler()
    val packetScheduler = PriorityPacketScheduler(packetPacingMs = 35L)

    lateinit var bleManager: BleManager
    lateinit var classicImageTransport: ClassicImageTransport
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

    // Peers restored from SQLite so chats remain reachable after a restart or
    // after the peer walks out of BLE range. They are UI-only: stale entries
    // are never injected into PeerManager or the routing topology.
    private val _knownPeers = MutableStateFlow<List<Peer>>(emptyList())
    val knownPeers: StateFlow<List<Peer>> = _knownPeers.asStateFlow()

    private val _conversationReads = MutableStateFlow<Map<String, Long>>(emptyMap())
    val conversationReads: StateFlow<Map<String, Long>> = _conversationReads.asStateFlow()

    /** Live peers override saved peers; saved peers provide offline history. */
    val allPeers: StateFlow<List<Peer>> = combine(peers, knownPeers) { live, known ->
        val liveKeys = live.map { PeerIdentity.normalize(it.peerId) }.toSet()
        val merged = LinkedHashMap<String, Peer>()
        known.forEach { peer ->
            val key = PeerIdentity.normalize(peer.peerId)
            if (key.isNotBlank()) {
                // Never trust a persisted CONNECTED state after a cold start.
                merged[key] = peer.copy(connectionState = ConnectionState.DISCONNECTED)
            }
        }
        live.forEach { peer ->
            val key = PeerIdentity.normalize(peer.peerId)
            if (key.isNotBlank()) merged[key] = peer
        }
        merged.values.sortedWith(
            compareByDescending<Peer> {
                PeerIdentity.normalize(it.peerId) in liveKeys
            }.thenByDescending { it.lastSeen }
                .thenBy { it.displayName.lowercase() }
        )
    }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val conversations: StateFlow<List<Conversation>> = combine(
        _messages,
        allPeers,
        peers,
        _conversationReads
    ) { messages, all, live, reads ->
        ConversationBuilder.build(
            messages = messages,
            peers = all,
            onlinePeerIds = live.map { it.peerId }.toSet(),
            localNodeId = localNodeId,
            readMarkers = reads
        )
    }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    private val _transfers = MutableStateFlow<List<ImageTransfer>>(emptyList())
    val transfers: StateFlow<List<ImageTransfer>> = _transfers.asStateFlow()

    private val _imageEvents = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val imageEvents: SharedFlow<String> = _imageEvents.asSharedFlow()

    // Prevents two completion callbacks (last chunk + IMAGE_END) from saving
    // the same incoming image twice.
    private val finalizingTransfers = ConcurrentHashMap.newKeySet<String>()
    /** Fails an outgoing BLE photo if all chunks were written but no ACK arrives. */
    private val imageAckWatchdogs = ConcurrentHashMap<String, Job>()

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
                // A short beacon gap prunes the peer to DISCONNECTED even when
                // its GATT link is still alive. When the beacon returns, restore
                // the live state so the chat header and routing agree again.
                val peer = peerManager.getPeer(beacon.payload.nodeId)
                if (peer != null && ::bleManager.isInitialized &&
                    bleManager.isPeerConnected(beacon.deviceAddress) &&
                    peer.connectionState != ConnectionState.CONNECTED
                ) {
                    peerManager.updatePeerConnectionState(peer.peerId, ConnectionState.CONNECTED)
                }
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
                // A fresh GATT link is exactly when queued text should leave;
                // don't make it wait for the periodic retry tick.
                if (connected && ::storeAndForwardEngine.isInitialized) {
                    storeAndForwardEngine.triggerImmediateCheck()
                }
            }
        )

        isAdvertising = bleManager.isAdvertising
        isScanning = bleManager.isScanning
        isBluetoothEnabled = bleManager.isBluetoothEnabled

        // Bluetooth Classic RFCOMM is used only for direct photo transfers.
        // Text, SOS, discovery and multi-hop relay stay on the BLE mesh.
        classicImageTransport = ClassicImageTransport(
            context = application,
            scope = viewModelScope,
            onImageReceived = { image -> handleClassicIncomingImage(image) },
            onLog = { message -> android.util.Log.d("MainViewModel", "[CLASSIC] $message") }
        )

        messageForwarder = MessageForwarder(
            localNodeId = localNodeId,
            graph = topologyGraph,
            duplicateFilter = duplicateFilter,
            messageRepository = messageRepository,
            peerManager = peerManager,
            bleManager = bleManager
        )
        messageForwarder.onMessageDeliveredLocally = { message ->
            // Image chunks are handled by the reassembler; avoid a full message
            // table read for each of the hundreds of chunks in one photo.
            if (!message.isImage) {
                _messages.value = messageRepository.getAllMessages()
            }
        }
        messageForwarder.onMessageStatusUpdated = { id, status ->
            _messages.value = messageRepository.getAllMessages()
            if (status == MessageStatus.DELIVERED) {
                markTransferDelivered(id)
            }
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
        _transfers.value = imageTransferRepository.getAll()

        // Clean up any legacy self-peer records from database
        peerRepository.deletePeer(localNodeId)
        if (localNodeId.length >= 6) {
            peerRepository.deletePeer(localNodeId.take(6))
        }

        // Restore saved peers/read markers only after the self-peer cleanup.
        _knownPeers.value = peerRepository.getAllPeers().map {
            it.copy(connectionState = ConnectionState.DISCONNECTED)
        }
        // Older databases may have stored a Bluetooth address or a legacy ID
        // as the marker key. Fold those aliases onto the canonical peer ID.
        val storedReads = conversationReadRepository.getAllReads()
            .mapKeys { PeerIdentity.normalize(it.key) }
            .toMutableMap()
        _knownPeers.value.forEach { peer ->
            val peerKey = PeerIdentity.normalize(peer.peerId)
            val aliasRead = listOfNotNull(peer.peerId, peer.bluetoothAddress)
                .mapNotNull { storedReads[PeerIdentity.normalize(it)] }
                .maxOrNull()
            if (aliasRead != null) {
                storedReads[peerKey] = maxOf(storedReads[peerKey] ?: Long.MIN_VALUE, aliasRead)
            }
        }
        _conversationReads.value = storedReads

        refreshPermissions()

        // Sync topology, route recovery, and persist peers
        peerManager.onPeerDiscovered = { peer ->
            if (!peerManager.isSelfNode(peer.peerId)) {
                persistPeer(peer)
                topologyGraph.addEdge(localNodeId, peer.peerId)
                _adjacencyList.value = topologyGraph.getSnapshot()
                val directRoute = Route.direct(localNodeId, peer.peerId)
                routeRepository.saveRoute(directRoute)
                _routes.value = routeRepository.getAllValidRoutes()
                storeAndForwardEngine.triggerImmediateCheck()
                broadcastTopologyGossip()
            }
        }

        peerManager.onPeerLost = { lostPeerId ->
            peerRepository.updateConnectionState(lostPeerId, ConnectionState.DISCONNECTED)
            val lostKey = PeerIdentity.normalize(lostPeerId)
            _knownPeers.value = _knownPeers.value.map { known ->
                if (PeerIdentity.normalize(known.peerId) == lostKey) {
                    known.copy(connectionState = ConnectionState.DISCONNECTED)
                } else {
                    known
                }
            }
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

        // Start priority packet scheduler worker loop. The send action must
        // await the GATT result; otherwise every failed write looks successful
        // and retries never happen.
        packetScheduler.start(viewModelScope) { scheduledItem ->
            val target = scheduledItem.destinationAddress
            if (target != null) {
                sendPacketAwait(target, scheduledItem.packet)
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

    /** Saves a peer and keeps the offline-friendly UI cache in sync. */
    private fun persistPeer(peer: Peer) {
        peerRepository.savePeer(peer)
        val key = PeerIdentity.normalize(peer.peerId)
        _knownPeers.value = _knownPeers.value
            .filterNot { PeerIdentity.normalize(it.peerId) == key } + peer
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
                peerManager.getPeer(senderId)?.let { persistPeer(it) }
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

    /**
     * Bridges the callback-based GATT write into a suspending result so the
     * scheduler can retry genuine failures and report per-image progress.
     */
    private suspend fun sendPacketAwait(targetAddress: String, packet: MeshPacket): Boolean {
        // GattClientManager now bounds connect/discovery/write waits (~32 s
        // worst case), so this outer guard only catches a wedged stack.
        return withTimeoutOrNull(40_000L) {
            suspendCancellableCoroutine { continuation ->
                try {
                    bleManager.sendPacketConfirmed(targetAddress, packet) { success ->
                        if (continuation.isActive) continuation.resume(success)
                    }
                } catch (e: Exception) {
                    android.util.Log.w("MainViewModel", "[TX] sendPacket failed: ${e.message}")
                    if (continuation.isActive) continuation.resume(false)
                }
            }
        } ?: false
    }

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
        } else if (!granted) {
            classicImageTransport.stop()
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
        // Classic photo listener runs alongside BLE; text/SOS/relay remain BLE.
        classicImageTransport.start()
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
        val current = messageRepository.getMessage(messageId) ?: return
        if (current.isImage) {
            notifyImage("Photo transfers cannot be retried. Please send the photo again.")
            return
        }
        val msg = messageRepository.resetMessageForRetry(messageId) ?: return
        _messages.value = messageRepository.getAllMessages()
        messageForwarder.sendOutgoingMessage(msg) { _ ->
            _messages.value = messageRepository.getAllMessages()
        }
    }

    /**
     * Send a gallery/camera image. The source is hard-capped at 5 MB and is
     * always downscaled/JPEG-compressed before chunking.
     */
    fun sendImageFromUri(
        destinationId: String,
        uri: Uri,
        preset: ImageQualityPreset = ImageQualityPreset.BALANCED
    ) {
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                ImagePreparer.prepareFromUri(getApplication(), uri, preset)
            }
            when (result) {
                is ImagePrepareResult.Success -> sendPreparedImage(destinationId, result.image, preset)
                is ImagePrepareResult.Error -> notifyImage(result.message)
            }
        }
    }

    fun sendImageFromFile(
        destinationId: String,
        filePath: String,
        preset: ImageQualityPreset = ImageQualityPreset.BALANCED
    ) {
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                ImagePreparer.prepareFromFile(File(filePath), preset)
            }
            try { File(filePath).delete() } catch (e: Exception) { /* camera temp cleanup */ }
            when (result) {
                is ImagePrepareResult.Success -> sendPreparedImage(destinationId, result.image, preset)
                is ImagePrepareResult.Error -> notifyImage(result.message)
            }
        }
    }

    /** Kept for callers that already hold raw bytes (tests/legacy screens). */
    fun sendImageTransfer(
        destinationId: String,
        imageBytes: ByteArray,
        preset: ImageQualityPreset = ImageQualityPreset.BALANCED
    ) {
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                ImagePreparer.prepareFromBytes(imageBytes, preset)
            }
            when (result) {
                is ImagePrepareResult.Success -> sendPreparedImage(destinationId, result.image, preset)
                is ImagePrepareResult.Error -> notifyImage(result.message)
            }
        }
    }

    private suspend fun sendPreparedImage(
        destinationId: String,
        image: com.example.mini_project.transfer.image.PreparedImage,
        preset: ImageQualityPreset
    ) {
        val destination = destinationId.trim().ifBlank { return }
        if (!batteryOptimizer.isBulkTransferAllowed()) {
            notifyImage("Photo sending is paused in low-battery mode. Charge the phone or switch power mode.")
            return
        }

        val activeTrekId = userPreferences.getActiveTrekId() ?: "DEFAULT_TREK"
        val targetAddr = resolveSendAddress(destination)
        if (targetAddr == null && destination != Message.BROADCAST_DESTINATION) {
            notifyImage("No route to this hiker yet. Move closer and try again.")
            return
        }

        val transferId = UUID.randomUUID()
        val transferKey = transferId.toString()
        val localPath = withContext(Dispatchers.IO) {
            ImageStore.saveOutgoing(getApplication(), transferId, image.bytes)
        }
        val sha256 = withContext(Dispatchers.Default) { ImageChunker.computeSha256(image.bytes) }
        val now = System.currentTimeMillis()

        val outgoing = Message(
            messageId = transferKey,
            senderId = localNodeId,
            senderName = userPreferences.getDisplayName(),
            destinationId = destination,
            trekId = activeTrekId,
            type = MessageType.IMAGE_START,
            payload = localPath,
            priority = PacketPriority.LOW,
            ttl = Message.DEFAULT_TTL,
            createdAt = now,
            status = MessageStatus.QUEUED,
            isOutgoing = true
        )
        messageRepository.saveMessage(outgoing)
        _messages.value = messageRepository.getAllMessages()

        val directPeer = isDirectImageTarget(destination, targetAddr)
        var transfer = ImageTransfer(
            transferId = transferKey,
            messageId = transferKey,
            senderId = localNodeId,
            receiverId = destination,
            trekId = activeTrekId,
            // Display/persistence estimate until BLE re-chunks at the live MTU.
            totalChunks = ((image.bytes.size + 159) / 160).coerceAtLeast(1),
            receivedChunks = 0,
            checksum = sha256,
            status = TransferStatus.IN_PROGRESS,
            filePath = localPath,
            totalBytes = image.bytes.size.toLong(),
            createdAt = now,
            originalBytes = image.originalBytes,
            sentChunks = 0,
            transport = if (directPeer) TransferTransport.CLASSIC else TransferTransport.BLE
        )
        upsertTransfer(transfer, persist = true)
        messageRepository.updateMessageStatus(transferKey, MessageStatus.SENDING)
        _messages.value = messageRepository.getAllMessages()
        notifyImage(
            "Sending photo: ${image.bytes.size / 1024} KB" +
                if (directPeer) ", trying Bluetooth Classic…" else " over BLE…"
        )

        // 1. Direct nearby peer: Bluetooth Classic is faster and has no MTU
        //    fragmentation. It is point-to-point, so relayed/broadcast photos
        //    always stay on the BLE mesh.
        if (directPeer && targetAddr != null) {
            if (classicImageTransport.start()) {
                transfer = transfer.copy(transport = TransferTransport.CLASSIC, lastError = null)
                upsertTransfer(transfer, persist = false)
                val result = classicImageTransport.sendImage(
                    targetAddress = targetAddr,
                    senderId = localNodeId,
                    receiverId = destination,
                    trekId = activeTrekId,
                    transferId = transferId,
                    imageBytes = image.bytes,
                    checksum = sha256,
                    onProgress = { sent, total -> updateClassicProgress(transferKey, sent, total) }
                )

                val live = _transfers.value.find { it.transferId == transferKey }
                // Cancelled while Classic was in flight: never fall back.
                if (live?.status == TransferStatus.FAILED) return

                if (result is ClassicSendResult.Success) {
                    val completed = (live ?: transfer).copy(
                        status = TransferStatus.COMPLETED,
                        transport = TransferTransport.CLASSIC,
                        sentChunks = (live ?: transfer).totalChunks,
                        bytesTransferred = image.bytes.size.toLong(),
                        lastError = null
                    )
                    upsertTransfer(completed, persist = true)
                    messageRepository.updateMessageStatus(transferKey, MessageStatus.DELIVERED)
                    _messages.value = messageRepository.getAllMessages()
                    notifyImage("Photo sent over Bluetooth Classic (SHA-256 verified).")
                    return
                }

                val reason = (result as ClassicSendResult.Failure).message
                transfer = (live ?: transfer).copy(
                    transport = TransferTransport.BLE,
                    lastError = reason,
                    bytesTransferred = 0L
                )
                upsertTransfer(transfer, persist = false)
                notifyImage("Bluetooth Classic failed ($reason). Retrying over BLE…")
            } else {
                transfer = transfer.copy(
                    transport = TransferTransport.BLE,
                    lastError = "Bluetooth Classic is unavailable"
                )
                upsertTransfer(transfer, persist = false)
            }
        }

        // 2. BLE fallback. Wait for a confirmed GATT client link before
        //    chunking so the chunk size matches the negotiated MTU and queued
        //    writes cannot silently expire while connecting.
        if (targetAddr != null) {
            transfer = transfer.copy(
                transport = TransferTransport.BLE,
                lastError = transfer.lastError ?: "Connecting over BLE…"
            )
            upsertTransfer(transfer, persist = false)
            if (!awaitBleLink(targetAddr)) {
                failImageTransfer(
                    transferKey,
                    "Could not connect over BLE. Move closer and try again."
                )
                return
            }
            // Cancelled while the link was being established.
            if (!isImageTransferActive(transferKey)) return
        }

        val chunkSize = chooseChunkSize(targetAddr)
        val packets = try {
            withContext(Dispatchers.Default) {
                ImageChunker.chunkImage(
                    transferId = transferId,
                    sourceId = localNodeId,
                    destinationId = destination,
                    trekId = activeTrekId,
                    imageData = image.bytes,
                    chunkSize = chunkSize
                )
            }
        } catch (e: Exception) {
            failImageTransfer(
                transferKey,
                "Could not prepare photo: ${e.message ?: "unknown error"}"
            )
            return
        }

        val totalChunks = packets.count { it.header.type == MessageType.IMAGE_CHUNK }
        transfer = (_transfers.value.find { it.transferId == transferKey } ?: transfer).copy(
            totalChunks = totalChunks,
            transport = TransferTransport.BLE,
            lastError = null,
            bytesTransferred = 0L
        )
        upsertTransfer(transfer, persist = true)

        var failedToQueue = 0
        for ((index, packet) in packets.withIndex()) {
            // A failed write cancels the transfer while this loop is running.
            if (!isImageTransferActive(transferKey)) return
            var enqueued = false
            var attempt = 0
            while (!enqueued && attempt < 4) {
                enqueued = packetScheduler.enqueue(
                    packet = packet,
                    destinationAddress = targetAddr,
                    // Images are re-chunked/retried by the user on failure;
                    // stacked scheduler retries were creating duplicate writes.
                    maxRetries = 1,
                    onSent = if (packet.header.type == MessageType.IMAGE_CHUNK) {
                        { markImageChunkSent(transferKey) }
                    } else null,
                    onFailed = { attempts ->
                        onImagePacketFailed(transferKey, attempts)
                    }
                )
                if (!enqueued) {
                    attempt++
                    delay(50)
                }
            }
            if (!enqueued) {
                failedToQueue = packets.size - index
                break
            }
        }

        if (failedToQueue > 0) {
            failImageTransfer(
                transferKey,
                "Photo queue is full ($failedToQueue chunks dropped). Try again.",
                cancelQueue = false
            )
            return
        }

        notifyImage(
            "Sending photo over BLE: ${image.bytes.size / 1024} KB, " +
                "$totalChunks chunks (${preset.displayName})."
        )
    }

    fun cancelImageTransfer(transferId: String) {
        val uuid = try { UUID.fromString(transferId) } catch (e: Exception) { null } ?: return
        val current = _transfers.value.find { it.transferId == transferId } ?: return
        if (current.status == TransferStatus.COMPLETED || current.status == TransferStatus.FAILED) return
        imageAckWatchdogs.remove(transferId)?.cancel()
        classicImageTransport.cancel(uuid)
        val removed = packetScheduler.cancelIf { it.packet.header.messageId == uuid }
        messageRepository.updateMessageStatus(transferId, MessageStatus.FAILED)
        _messages.value = messageRepository.getAllMessages()
        upsertTransfer(
            current.copy(status = TransferStatus.FAILED, lastError = "Cancelled"),
            persist = true
        )
        notifyImage(if (removed > 0) "Photo transfer cancelled." else "Photo transfer stopped.")
    }

    private fun resolveSendAddress(destinationId: String): String? {
        val peer = peerManager.getPeer(destinationId)
        val direct = peer?.bluetoothAddress?.takeIf { peer.isAlive || peer.isDirectlyConnected }
            ?: if (BluetoothAdapter.checkBluetoothAddress(destinationId)) destinationId else null
        if (direct != null) return direct
        val route = BfsRouter.findShortestRoute(topologyGraph, localNodeId, destinationId)
        val nextHopId = route?.nextHopAfter(localNodeId)
        return nextHopId?.let { peerManager.getPeer(it)?.bluetoothAddress }
    }

    /** True when the destination itself is the nearby peer (not a relay hop). */
    private fun isDirectImageTarget(destinationId: String, targetAddress: String?): Boolean {
        if (targetAddress == null || destinationId == Message.BROADCAST_DESTINATION) return false
        val peer = peerManager.getPeer(destinationId)
        if (peer?.bluetoothAddress?.equals(targetAddress, ignoreCase = true) == true &&
            (peer.isAlive || peer.isDirectlyConnected)
        ) return true
        return BluetoothAdapter.checkBluetoothAddress(destinationId) &&
            destinationId.equals(targetAddress, ignoreCase = true)
    }

    /**
     * Conservative BLE chunk sizing: the 72-byte mesh header means a 320-byte
     * chunk needs an MTU of 395+. On the common 247-byte MTU those packets
     * used to become long writes that the peer could not reassemble.
     */
    private fun chooseChunkSize(targetAddress: String?): Int {
        if (targetAddress == null) return 160
        val mtu = try { bleManager.gattClient.getMtu(targetAddress) } catch (e: Exception) { 23 }
        val payloadBudget = mtu - 3 - com.example.mini_project.ble.protocol.PacketHeader.HEADER_SIZE
        return when {
            payloadBudget >= ImageChunker.DEFAULT_CHUNK_SIZE -> ImageChunker.DEFAULT_CHUNK_SIZE
            payloadBudget >= 160 -> 160
            payloadBudget >= 100 -> 100
            payloadBudget >= 64 -> 64
            else -> 48
        }
    }

    /**
     * Connect/verify a confirmed GATT client link before an image transfer.
     * Server notifications are intentionally not accepted here: image progress
     * must map to acknowledged writes, not fire-and-forget notify calls.
     */
    private suspend fun awaitBleLink(targetAddress: String, timeoutMs: Long = 12_000L): Boolean {
        if (bleManager.gattClient.isServiceReady(targetAddress)) return true
        if (!bleManager.connectToPeer(targetAddress)) return false
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            if (bleManager.gattClient.isServiceReady(targetAddress)) return true
            delay(200L)
        }
        return bleManager.gattClient.isServiceReady(targetAddress)
    }

    private fun updateClassicProgress(transferId: String, sent: Long, total: Long) {
        val current = _transfers.value.find { it.transferId == transferId } ?: return
        if (current.status != TransferStatus.IN_PROGRESS) return
        upsertTransfer(
            current.copy(
                transport = TransferTransport.CLASSIC,
                bytesTransferred = sent,
                totalBytes = total,
                lastError = null
            ),
            persist = false
        )
    }

    private fun isImageTransferActive(transferId: String): Boolean =
        _transfers.value.find { it.transferId == transferId }?.status == TransferStatus.IN_PROGRESS

    private fun onImagePacketFailed(transferId: String, attempts: Int) {
        val current = _transfers.value.find { it.transferId == transferId } ?: return
        if (current.status != TransferStatus.IN_PROGRESS) return
        failImageTransfer(
            transferId,
            "BLE photo write failed after ${attempts + 1} attempt(s). Move closer and retry."
        )
    }

    private fun failImageTransfer(
        transferId: String,
        reason: String,
        cancelQueue: Boolean = true
    ) {
        imageAckWatchdogs.remove(transferId)?.cancel()
        if (cancelQueue) {
            val uuid = try { UUID.fromString(transferId) } catch (e: Exception) { null }
            if (uuid != null) {
                packetScheduler.cancelIf { it.packet.header.messageId == uuid }
            }
        }
        messageRepository.updateMessageStatus(transferId, MessageStatus.FAILED)
        _messages.value = messageRepository.getAllMessages()
        val current = _transfers.value.find { it.transferId == transferId }
        if (current != null) {
            upsertTransfer(
                current.copy(status = TransferStatus.FAILED, lastError = reason),
                persist = true
            )
        }
        notifyImage("Photo failed: $reason")
    }

    private fun markImageChunkSent(transferId: String) {
        val current = _transfers.value.find { it.transferId == transferId } ?: return
        if (current.status != TransferStatus.IN_PROGRESS) return
        val sent = (current.sentChunks + 1).coerceAtMost(current.totalChunks)
        val updated = current.copy(sentChunks = sent)
        upsertTransfer(updated, persist = sent == current.totalChunks)
        if (sent == current.totalChunks) {
            startImageAckWatchdog(transferId)
        }
    }

    private fun startImageAckWatchdog(transferId: String) {
        imageAckWatchdogs.remove(transferId)?.cancel()
        imageAckWatchdogs[transferId] = viewModelScope.launch {
            delay(30_000L)
            val current = _transfers.value.find { it.transferId == transferId }
            if (current?.status == TransferStatus.IN_PROGRESS) {
                failImageTransfer(
                    transferId,
                    "All photo chunks were sent but the receiver did not confirm. Try again."
                )
            }
            imageAckWatchdogs.remove(transferId)
        }
    }

    private fun markTransferDelivered(messageId: String) {
        imageAckWatchdogs.remove(messageId)?.cancel()
        val current = _transfers.value.find { it.transferId == messageId } ?: return
        if (current.status == TransferStatus.COMPLETED) return
        upsertTransfer(
            current.copy(
                status = TransferStatus.COMPLETED,
                sentChunks = current.totalChunks
            ),
            persist = true
        )
    }

    private fun upsertTransfer(transfer: ImageTransfer, persist: Boolean) {
        val next = (_transfers.value.filterNot { it.transferId == transfer.transferId } + transfer)
            .sortedByDescending { it.createdAt }
        _transfers.value = next
        if (persist) {
            try {
                imageTransferRepository.save(transfer)
            } catch (e: Exception) {
                android.util.Log.w("MainViewModel", "[IMG] Could not persist transfer: ${e.message}")
            }
        }
    }

    private fun notifyImage(message: String) {
        _imageEvents.tryEmit(message)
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
        // refresh the UI list so SENDING -> DELIVERED flips promptly. A relayed
        // ACK belongs to another node and does not touch local status.
        if (packet.header.type == MessageType.ACK) {
            if (result == ForwardingResult.DELIVERED_LOCALLY) {
                _messages.value = messageRepository.getAllMessages()
            }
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
                    val session = imageReassembler.onStartPacket(packet)
                    if (session != null) {
                        upsertTransfer(
                            ImageTransfer(
                                transferId = session.transferId,
                                messageId = session.transferId,
                                senderId = session.sourceId,
                                receiverId = session.destinationId,
                                trekId = session.trekId,
                                totalChunks = session.totalChunks,
                                receivedChunks = session.chunks.size,
                                checksum = session.expectedSha256,
                                status = TransferStatus.IN_PROGRESS,
                                totalBytes = session.totalBytes.toLong(),
                                createdAt = session.startTime
                            ),
                            persist = true
                        )
                        if (session.isComplete) finalizeIncomingImage(session)
                    }
                }

                MessageType.IMAGE_CHUNK -> {
                    val pair = imageReassembler.onChunkPacket(packet)
                    if (pair != null) {
                        val session = pair.first
                        val current = _transfers.value.find { it.transferId == session.transferId }
                        val updated = (current ?: ImageTransfer(
                            transferId = session.transferId,
                            messageId = session.transferId,
                            senderId = session.sourceId,
                            receiverId = session.destinationId,
                            trekId = session.trekId,
                            totalChunks = session.totalChunks,
                            checksum = session.expectedSha256,
                            totalBytes = session.totalBytes.toLong(),
                            createdAt = session.startTime
                        )).copy(
                            receivedChunks = session.chunks.size,
                            status = if (pair.second) TransferStatus.COMPLETED else TransferStatus.IN_PROGRESS
                        )
                        // Avoid one SQLite write per chunk; persist every 20
                        // chunks and at completion.
                        upsertTransfer(
                            updated,
                            persist = pair.second || session.chunks.size % 20 == 0
                        )
                        if (pair.second) finalizeIncomingImage(session)
                    }
                }

                MessageType.IMAGE_END -> {
                    val pair = imageReassembler.onEndPacket(packet)
                    if (pair != null && pair.second) {
                        finalizeIncomingImage(pair.first)
                    } else {
                        val missing = pair?.first?.getMissingChunkIndices()?.size ?: 0
                        if (missing > 0) {
                            android.util.Log.w(
                                "MainViewModel",
                                "[IMG] IMAGE_END arrived with $missing missing chunks for ${packet.header.messageId}"
                            )
                        }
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
                                peerManager.getPeer(senderId)?.let { persistPeer(it) }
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

    /**
     * A complete image arrived over Bluetooth Classic. The RFCOMM layer has
     * already checked the frame length, but we verify SHA-256 again before
     * writing it to disk. Returning true is what triggers the sender's ACK.
     */
    private suspend fun handleClassicIncomingImage(image: ClassicIncomingImage): Boolean =
        withContext(Dispatchers.IO) {
            val transferId = image.transferId.toString()
            if (image.receiverId != localNodeId && image.receiverId != Message.BROADCAST_DESTINATION) {
                android.util.Log.w(
                    "MainViewModel",
                    "[CLASSIC] Rejected photo $transferId for ${image.receiverId} (local=$localNodeId)"
                )
                return@withContext false
            }
            if (!ClassicImageProtocol.verifyChecksum(image.bytes, image.checksum)) {
                android.util.Log.w("MainViewModel", "[CLASSIC] SHA-256 mismatch for $transferId")
                return@withContext false
            }
            // Duplicate Classic frame (sender retry): already saved, ACK again.
            if (messageRepository.getMessage(transferId) != null) return@withContext true
            if (!finalizingTransfers.add(transferId)) return@withContext true

            try {
                val localPath = ImageStore.saveIncoming(
                    getApplication(), transferId, image.bytes
                )
                val senderName = peerManager.getPeer(image.senderId)?.displayName
                    ?: "Node-${image.senderId}"
                val incoming = Message(
                    messageId = transferId,
                    senderId = image.senderId,
                    senderName = senderName,
                    destinationId = image.receiverId,
                    trekId = image.trekId,
                    type = MessageType.IMAGE_START,
                    payload = localPath,
                    priority = PacketPriority.LOW,
                    ttl = Message.DEFAULT_TTL,
                    status = MessageStatus.DELIVERED,
                    isOutgoing = false
                )
                messageRepository.saveMessage(incoming)
                _messages.value = messageRepository.getAllMessages()

                val existing = _transfers.value.find { it.transferId == transferId }
                val completed = (existing ?: ImageTransfer(
                    transferId = transferId,
                    messageId = transferId,
                    senderId = image.senderId,
                    receiverId = image.receiverId,
                    trekId = image.trekId,
                    totalChunks = 1,
                    receivedChunks = 0,
                    checksum = image.checksum,
                    status = TransferStatus.IN_PROGRESS,
                    totalBytes = image.bytes.size.toLong()
                )).copy(
                    status = TransferStatus.COMPLETED,
                    transport = TransferTransport.CLASSIC,
                    receivedChunks = 1,
                    filePath = localPath,
                    totalBytes = image.bytes.size.toLong(),
                    bytesTransferred = image.bytes.size.toLong(),
                    lastError = null
                )
                upsertTransfer(completed, persist = true)
                notifyIncomingChat(incoming.copy(payload = "📷 Photo"))
                android.util.Log.d(
                    "MainViewModel",
                    "[CLASSIC] Received photo $transferId from ${image.senderId} (${image.bytes.size} bytes)"
                )
                true
            } catch (e: Exception) {
                android.util.Log.e(
                    "MainViewModel",
                    "[CLASSIC] Could not store incoming photo: ${e.message}"
                )
                notifyImage("Could not save received photo.")
                false
            } finally {
                finalizingTransfers.remove(transferId)
            }
        }

    /**
     * Full image has been received: verify SHA-256, store it, insert a chat
     * message row and send the single end-to-end delivery ACK.
     */
    private fun finalizeIncomingImage(session: ReassemblySession) {
        if (!finalizingTransfers.add(session.transferId)) return
        val bytes = imageReassembler.assemble(session.transferId)
        if (bytes == null) {
            finalizingTransfers.remove(session.transferId)
            val current = _transfers.value.find { it.transferId == session.transferId }
            if (current != null) {
                upsertTransfer(current.copy(status = TransferStatus.FAILED), persist = true)
            }
            notifyImage("Photo from ${session.sourceId} failed integrity check.")
            return
        }

        viewModelScope.launch(Dispatchers.IO) {
            try {
                val localPath = ImageStore.saveIncoming(
                    getApplication(), session.transferId, bytes
                )
                val senderName = peerManager.getPeer(session.sourceId)?.displayName
                    ?: "Node-${session.sourceId}"
                val incoming = Message(
                    messageId = session.transferId,
                    senderId = session.sourceId,
                    senderName = senderName,
                    destinationId = session.destinationId,
                    trekId = session.trekId,
                    type = MessageType.IMAGE_START,
                    payload = localPath,
                    priority = PacketPriority.LOW,
                    ttl = Message.DEFAULT_TTL,
                    status = MessageStatus.DELIVERED,
                    isOutgoing = false
                )
                messageRepository.saveMessage(incoming)
                _messages.value = messageRepository.getAllMessages()

                val current = _transfers.value.find { it.transferId == session.transferId }
                if (current != null) {
                    upsertTransfer(
                        current.copy(
                            status = TransferStatus.COMPLETED,
                            receivedChunks = current.totalChunks,
                            filePath = localPath,
                            totalBytes = bytes.size.toLong()
                        ),
                        persist = true
                    )
                }

                notifyIncomingChat(incoming.copy(payload = "📷 Photo"))
                val uuid = try { UUID.fromString(session.transferId) } catch (e: Exception) { null }
                if (uuid != null) {
                    messageForwarder.sendImageDeliveredAck(
                        destinationId = session.sourceId,
                        transferId = uuid,
                        trekId = session.trekId
                    )
                }
                imageReassembler.remove(session.transferId)
                android.util.Log.d(
                    "MainViewModel",
                    "[IMG] Received image ${session.transferId} from ${session.sourceId} (${bytes.size} bytes)"
                )
            } catch (e: Exception) {
                android.util.Log.e("MainViewModel", "[IMG] Failed to store incoming image: ${e.message}")
                notifyImage("Could not save received photo.")
            } finally {
                finalizingTransfers.remove(session.transferId)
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
     * pending notification and records the read marker for that conversation.
     */
    fun setActiveChat(peerId: String?) {
        activeChatPeerId = peerId?.trim()?.takeIf { it.isNotBlank() }
        if (peerId != null) {
            cancelChatNotification(peerId)
            markConversationRead(peerId)
        }
    }

    /** Persists the last-seen point so unread badges survive app restarts. */
    fun markConversationRead(peerId: String) {
        val key = PeerIdentity.normalize(peerId)
        if (key.isBlank()) return
        val now = System.currentTimeMillis()
        conversationReadRepository.markRead(key, now)
        _conversationReads.value = _conversationReads.value + (key to now)
    }

    private fun isViewingChatWith(senderId: String): Boolean {
        val active = activeChatPeerId ?: return false
        val peers = peerManager.getAllPeers() + _knownPeers.value
        return PeerIdentity.normalize(PeerIdentity.resolve(active, peers)) ==
            PeerIdentity.normalize(PeerIdentity.resolve(senderId, peers))
    }

    /**
     * "X is texting you" notification for an incoming chat message. Skipped
     * when the user already has that chat open. Tap opens the chat (singleTop
     * resume, never a restart). One notification slot per sender.
     */
    private fun notifyIncomingChat(msg: Message) {
        if (msg.isOutgoing) return
        val viewingBroadcast = msg.isBroadcast &&
            PeerIdentity.normalize(activeChatPeerId ?: "") ==
            PeerIdentity.normalize(Message.BROADCAST_DESTINATION)
        if (viewingBroadcast || isViewingChatWith(msg.senderId)) return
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
        classicImageTransport.stop()
        bleManager.cleanup()
        peerManager.destroy()
    }
}
