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
import com.example.mini_project.data.preferences.AppTheme
import com.example.mini_project.data.preferences.UserPreferences
import com.example.mini_project.data.repository.CheckpointRepository
import com.example.mini_project.data.repository.ConversationReadRepository
import com.example.mini_project.data.repository.ImageTransferRepository
import com.example.mini_project.data.repository.MemberEventRepository
import com.example.mini_project.data.repository.MessageRepository
import com.example.mini_project.data.repository.PeerRepository
import com.example.mini_project.data.repository.RouteRepository
import com.example.mini_project.data.repository.SosRepository
import com.example.mini_project.data.repository.TrekRepository
import com.example.mini_project.domain.conversation.ConversationBuilder
import com.example.mini_project.domain.geo.GeoDistance
import com.example.mini_project.domain.model.CheckpointCheckIn
import com.example.mini_project.domain.model.ConnectionState
import com.example.mini_project.domain.model.Conversation
import com.example.mini_project.domain.model.ImageTransfer
import com.example.mini_project.domain.model.MemberEvent
import com.example.mini_project.domain.model.MemberEventType
import com.example.mini_project.domain.model.MemberPresence
import com.example.mini_project.domain.model.MemberStatus
import com.example.mini_project.domain.model.Message
import com.example.mini_project.domain.model.MessageStatus
import com.example.mini_project.domain.model.MessageType
import com.example.mini_project.domain.model.PacketPriority
import com.example.mini_project.domain.model.Peer
import com.example.mini_project.domain.model.PeerIdentity
import com.example.mini_project.domain.model.Route
import com.example.mini_project.domain.model.SharedLocation
import com.example.mini_project.domain.model.SosAcknowledgement
import com.example.mini_project.domain.model.SosAckType
import com.example.mini_project.domain.model.SosIncident
import com.example.mini_project.domain.model.SosStatus
import com.example.mini_project.domain.model.TransferStatus
import com.example.mini_project.domain.model.TransferTransport
import com.example.mini_project.domain.model.Trek
import com.example.mini_project.domain.model.TrekCheckpoint
import com.example.mini_project.domain.model.TrekPrivacy
import com.example.mini_project.mesh.checkpoint.CheckpointManager
import com.example.mini_project.mesh.checkpoint.CheckpointProtocol
import com.example.mini_project.mesh.forwarding.DuplicatePacketFilter
import com.example.mini_project.mesh.forwarding.ForwardingResult
import com.example.mini_project.mesh.forwarding.MessageForwarder
import com.example.mini_project.mesh.forwarding.StoreAndForwardEngine
import com.example.mini_project.mesh.peer.PeerManager
import com.example.mini_project.mesh.presence.LocationProtocol
import com.example.mini_project.mesh.presence.MemberEventProtocol
import com.example.mini_project.mesh.presence.PresenceEvaluator
import com.example.mini_project.mesh.recovery.RouteRecoveryEngine
import com.example.mini_project.mesh.routing.BfsRouter
import com.example.mini_project.mesh.topology.TopologyGraph
import com.example.mini_project.location.LocationTracker
import com.example.mini_project.resource.battery.BatteryOptimizer
import com.example.mini_project.resource.battery.PowerMode
import com.example.mini_project.security.CryptoManager
import com.example.mini_project.security.TrekInvites
import com.example.mini_project.sos.SosControlAction
import com.example.mini_project.sos.SosControlPayload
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
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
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
    val sosRepository = SosRepository(database)
    val memberEventRepository = MemberEventRepository(database)
    val checkpointRepository = CheckpointRepository(database)
    lateinit var checkpointManager: CheckpointManager

    private val trekCryptoCache = ConcurrentHashMap<String, CryptoManager>()

    private val _treks = MutableStateFlow<List<Trek>>(emptyList())
    val treks: StateFlow<List<Trek>> = _treks.asStateFlow()

    private val _archivedTreks = MutableStateFlow<List<Trek>>(emptyList())
    val archivedTreks: StateFlow<List<Trek>> = _archivedTreks.asStateFlow()

    private val _activeTrek = MutableStateFlow<Trek?>(null)
    val activeTrek: StateFlow<Trek?> = _activeTrek.asStateFlow()

    private val _memberPresences = MutableStateFlow<List<MemberPresence>>(emptyList())
    val memberPresences: StateFlow<List<MemberPresence>> = _memberPresences.asStateFlow()

    private val _memberEvents = MutableStateFlow<List<MemberEvent>>(emptyList())
    val memberEvents: StateFlow<List<MemberEvent>> = _memberEvents.asStateFlow()

    private val _sosIncidents = MutableStateFlow<List<SosIncident>>(emptyList())
    val sosIncidents: StateFlow<List<SosIncident>> = _sosIncidents.asStateFlow()

    private val _sosAcks = MutableStateFlow<Map<String, List<SosAcknowledgement>>>(emptyMap())
    val sosAcks: StateFlow<Map<String, List<SosAcknowledgement>>> = _sosAcks.asStateFlow()

    private val sosJobs = ConcurrentHashMap<String, Job>()
    private val memberStatusCache = ConcurrentHashMap<String, MemberStatus>()
    private val handledEmergencyIds = ConcurrentHashMap.newKeySet<String>()
    private var memberMonitorJob: Job? = null

    val isLocalSosActive: StateFlow<Boolean>
        get() = sosManager.isLocalSosActive

    val peerManager = PeerManager(localNodeId = localNodeId, scope = viewModelScope)
    val offlineMapManager = com.example.mini_project.map.OfflineMapManager(application)

    private val _myLocation = MutableStateFlow<SharedLocation?>(null)
    val myLocation: StateFlow<SharedLocation?> = _myLocation.asStateFlow()

    private val _locationStatus = MutableStateFlow<String?>(null)
    val locationStatus: StateFlow<String?> = _locationStatus.asStateFlow()

    private val locationTracker = LocationTracker(
        context = application,
        onLocation = { location ->
            _myLocation.value = location
            if (::checkpointManager.isInitialized) {
                checkpointManager.evaluateGeofence(
                    location = location,
                    localNodeId = localNodeId,
                    localDisplayName = userPreferences.getDisplayName()
                ) { cp, isReturn, isFinalReturn ->
                    if (isFinalReturn) {
                        _locationStatus.value = "Safe Return! Reached final base checkpoint (${cp.name})"
                    } else if (isReturn) {
                        _locationStatus.value = "Reached descent checkpoint: ${cp.name}"
                    } else {
                        _locationStatus.value = "Reached Checkpoint #${cp.sequenceNumber}: ${cp.name}"
                    }
                }
            }
            if (userPreferences.isLocationSharingEnabled()) {
                _locationStatus.value = "Sharing with active trek"
                broadcastLocationIfEnabled()
            } else {
                _locationStatus.value = "GPS Active (Offline Map)"
            }
        },
        onStatus = { status ->
            _locationStatus.value = status
        }
    )

    private var lastLocationBroadcastAt = 0L
    private var lastBroadcastLocation: SharedLocation? = null

    val topologyGraph = TopologyGraph()
    val duplicateFilter = DuplicatePacketFilter()
    val batteryOptimizer = BatteryOptimizer(application)
    var cryptoManager = CryptoManager(null)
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

    /** Every trek, every peer. Chats inbox shows trek labels and identity. */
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
            readMarkers = reads,
            groupByTrek = true
        )
    }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    /**
     * Home inbox. General/legacy chats are intentionally separate from trek
     * chats so switching treks never mixes private group conversations.
     */
    val generalConversations: StateFlow<List<Conversation>> = combine(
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
            readMarkers = reads,
            trekScope = Message.GENERAL_TREK_ID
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

    /**
     * Fresh BFS route to every node currently in the topology graph.
     *
     * Recomputed only when the graph changes, not on every RSSI beacon, so the
     * Hikers list can show hop counts and per-hop GPS distances cheaply.
     */
    val peerRoutes: StateFlow<Map<String, Route>> = _adjacencyList
        .map { snapshot ->
            snapshot.keys
                .asSequence()
                .filter { it != localNodeId }
                .mapNotNull { peerId ->
                    BfsRouter.findShortestRoute(topologyGraph, localNodeId, peerId)
                        ?.let { peerId to it }
                }
                .toMap()
        }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyMap())

    private val _activeConnectionsCount = MutableStateFlow(0)
    val activeConnectionsCount: StateFlow<Int> = _activeConnectionsCount.asStateFlow()

    // Last broadcast fan-out size, observed by the SOS screen ("pulse reached N").
    // Declared before init: location callbacks fired during construction can
    // reach broadcastPacket() before later property initializers have run.
    private val _lastBroadcastReach = MutableStateFlow(-1)
    val lastBroadcastReach: StateFlow<Int> = _lastBroadcastReach.asStateFlow()

    // Radio status wired directly to BLE subsystem
    lateinit var isAdvertising: StateFlow<Boolean>
    lateinit var isScanning: StateFlow<Boolean>
    lateinit var isBluetoothEnabled: StateFlow<Boolean>

    // Emergency SOS active state
    val activeSosList: StateFlow<List<Message>> = _messages.combine(peers) { msgList, _ ->
        msgList.filter { it.isSos }
    }.stateIn(viewModelScope, SharingStarted.Lazily, emptyList())

    /**
     * Monotonic timestamp captured when this app session started.
     * `SystemClock.elapsedRealtime()` counts from device boot, so it must be
     * subtracted from this baseline to report how long TrailMesh has been up.
     */
    private val sessionStartElapsedRealtime = android.os.SystemClock.elapsedRealtime()

    /**
     * App-session uptime in milliseconds, refreshed once per minute while the
     * Profile screen is collecting it. Resets when the process is recreated.
     */
    val sessionUptimeMillis: StateFlow<Long> = flow {
        while (true) {
            emit(android.os.SystemClock.elapsedRealtime() - sessionStartElapsedRealtime)
            delay(60_000L)
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0L)

    init {
       bleManager = BleManager(
       context = application,
      batteryOptimizer = batteryOptimizer,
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

                // Fast-path connectionless distress detection: if beacon indicates active SOS,
                // trigger local alarm immediately without waiting for GATT connection handshake.
                if (beacon.payload.isSosActive && !peerManager.isSelfNode(beacon.payload.nodeId)) {
                    sosManager.handleBeaconSos(
                        senderNodeId = beacon.payload.nodeId,
                        senderDisplayName = beacon.payload.displayName,
                        trekId = userPreferences.getActiveTrekId()
                    )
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
                if (connected) {
                    if (::storeAndForwardEngine.isInitialized) {
                        storeAndForwardEngine.triggerImmediateCheck()
                    }
                    // Immediately sync checkpoints and location with the connected peer
                    syncCheckpointsWithConnectedPeers()
                    broadcastLocationIfEnabled(force = true)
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
            // Only user-visible messages belong in the chat table. Control
            // packets (PEER_INFO, PEER_LOCATION, ...) must not trigger a full
            // SQLite read on every gossip round.
            if (message.type == MessageType.TEXT || message.type == MessageType.SOS) {
                _messages.value = messageRepository.getAllMessages()
            }
        }
        // A status write can come from several places: the forwarder (ACKs),
        // the retry engine, or a manual resend. Repository events are the single
        // source of truth so every persisted transition reaches the open chat,
        // not just the ones that happen to call the forwarder callback.
        viewModelScope.launch {
            messageRepository.statusUpdates.collect { update ->
                _messages.update { list ->
                    list.map { msg ->
                        if (msg.messageId == update.messageId) msg.copy(status = update.status) else msg
                    }
                }
                if (update.status == MessageStatus.DELIVERED) {
                    markTransferDelivered(update.messageId)
                }
            }
        }
        messageForwarder.onMessageStatusUpdated = { id, status ->
            // Atomic in-memory update: patch only the affected message instead
            // of reloading the entire table from SQLite. This eliminates races
            // and binder-thread overhead on large chat histories.
            _messages.update { list ->
                list.map { msg ->
                    if (msg.messageId == id) msg.copy(status = status) else msg
                }
            }
            if (status == MessageStatus.DELIVERED) {
                markTransferDelivered(id)
            }
        }
        // Trek-aware crypto: a retry of an archived-trek message must use that
        // trek's key, not whatever trek happens to be active now. General chat
        // deliberately uses no key so it stays readable across treks.
        messageForwarder.cryptoProviderForTrek = { trekId -> cryptoForTrek(trekId) }

        // Route all message forwarder traffic (text, SOS, relays, ACKs) through the
        // priority packet queue so emergency SOS preempts text/images, anti-starvation applies,
        // and BLE GATT writes are safely paced (35ms) without collisions.
        messageForwarder.packetDispatcher = { targetAddress, packet, onComplete ->
            if (targetAddress == null) {
                broadcastPacket(packet)
                onComplete(true)
            } else {
                val maxRetries = if (packet.header.priority == PacketPriority.HIGH) 3 else 2
                val enqueued = packetScheduler.enqueue(
                    packet = packet,
                    destinationAddress = targetAddress,
                    maxRetries = maxRetries,
                    onSent = { onComplete(true) },
                    onFailed = { onComplete(false) }
                )
                if (!enqueued) {
                    bleManager.sendPacket(targetAddress, packet, onComplete)
                }
            }
        }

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
            val activeCrypto = cryptoForTrek(
                userPreferences.getActiveTrekId() ?: Message.GENERAL_TREK_ID
            )
            activeCrypto.takeIf { it.isEncryptionEnabled }?.encrypt(raw) ?: raw
        }
        sosManager.payloadDecryptForTrek = { raw, trekId -> cryptoForTrek(trekId).decrypt(raw) }
        // Audible + haptic + system-notification alarm for incoming distress.
        // Previously this callback was never assigned, so a delivered SOS was a
        // silent DB row nobody noticed unless staring at the SOS screen.
        sosManager.onEmergencyAlertReceived = { alert ->
            triggerSosAlarm(alert)
        }

        checkpointManager = CheckpointManager(
            context = application,
            repository = checkpointRepository,
            broadcastCreate = { cp -> broadcastCheckpointCreatePacket(cp) },
            broadcastCheckIn = { ci -> broadcastCheckpointCheckInPacket(ci) }
        )
        try {
            checkpointManager.loadForTrek(userPreferences.getActiveTrekId())
        } catch (e: Throwable) {
            android.util.Log.e("MainViewModel", "Failed to load checkpoints on startup: ${e.message}", e)
        }

        // Load persisted messages, routes, and transfers from local database with resilience
        try {
            _messages.value = messageRepository.getAllMessages()
        } catch (e: Throwable) {
            android.util.Log.e("MainViewModel", "Failed to restore messages on startup: ${e.message}", e)
            _messages.value = emptyList()
        }

        try {
            _routes.value = routeRepository.getAllValidRoutes()
        } catch (e: Throwable) {
            android.util.Log.e("MainViewModel", "Failed to restore routes on startup: ${e.message}", e)
            _routes.value = emptyList()
        }

        try {
            _transfers.value = imageTransferRepository.getAll()
        } catch (e: Throwable) {
            android.util.Log.e("MainViewModel", "Failed to restore image transfers on startup: ${e.message}", e)
            _transfers.value = emptyList()
        }

        // Clean up any legacy self-peer records from database
        try {
            peerRepository.deletePeer(localNodeId)
            if (localNodeId.length >= 6) {
                peerRepository.deletePeer(localNodeId.take(6))
            }
            _knownPeers.value = peerRepository.getAllPeers().map {
                it.copy(connectionState = ConnectionState.DISCONNECTED)
            }
        } catch (e: Throwable) {
            android.util.Log.e("MainViewModel", "Failed to restore known peers on startup: ${e.message}", e)
            _knownPeers.value = emptyList()
        }

        // Older databases may have stored a Bluetooth address or a legacy ID
        // as the marker key. Fold those aliases onto the canonical peer ID.
        try {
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
        } catch (e: Throwable) {
            android.util.Log.e("MainViewModel", "Failed to load conversation reads on startup: ${e.message}", e)
            _conversationReads.value = emptyMap()
        }

        try {
            restoreTrekState()
        } catch (e: Throwable) {
            android.util.Log.e("MainViewModel", "Failed to restore trek state on startup: ${e.message}", e)
        }

        try {
            refreshSosState()
        } catch (e: Throwable) {
            android.util.Log.e("MainViewModel", "Failed to refresh SOS state on startup: ${e.message}", e)
        }

        try {
            restoreSosEscalations()
        } catch (e: Throwable) {
            android.util.Log.e("MainViewModel", "Failed to restore SOS escalations on startup: ${e.message}", e)
        }

        try {
            refreshMemberEvents()
        } catch (e: Throwable) {
            android.util.Log.e("MainViewModel", "Failed to refresh member events on startup: ${e.message}", e)
        }

        startMemberMonitor()

        refreshPermissions()

        // Sync topology, route recovery, and persist peers
        peerManager.onPeerDiscovered = { peer ->
            try {
                if (!peerManager.isSelfNode(peer.peerId)) {
                    persistPeer(peer)
                    topologyGraph.addEdge(localNodeId, peer.peerId)
                    _adjacencyList.value = topologyGraph.getSnapshot()
                    val directRoute = Route.direct(localNodeId, peer.peerId)
                    routeRepository.saveRoute(directRoute)
                    _routes.value = routeRepository.getAllValidRoutes()
                    storeAndForwardEngine.triggerImmediateCheck()
                    messageForwarder.flushRelayQueue()
                    broadcastTopologyGossip()
                    broadcastLocationIfEnabled()
                    refreshMemberPresence()
                }
            } catch (e: Throwable) {
                android.util.Log.e("MainViewModel", "Error in onPeerDiscovered callback: ${e.message}", e)
            }
        }

        peerManager.onPeerLost = { lostPeerId ->
            try {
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
                refreshMemberPresence()
            } catch (e: Throwable) {
                android.util.Log.e("MainViewModel", "Error in onPeerLost callback: ${e.message}", e)
            }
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

        // Resume location sharing only if the user previously opted in and the
        // permission is still granted. Denying the optional permission must
        // never block the rest of the app. Dispatch to the main looper instead
        // of calling directly: LocationTracker.start() can emit a cached fix
        // synchronously, and that callback must not run until construction ends.
        viewModelScope.launch(Dispatchers.Main) {
            restoreLocationSharing()
        }

        // Pre-warm JCE crypto providers and entropy in background to avoid cold-start
        // latency spikes during first emergency SOS or encrypted message dispatch.
        viewModelScope.launch(Dispatchers.Default) {
            try {
                javax.crypto.Cipher.getInstance("AES/GCM/NoPadding")
                java.security.SecureRandom().nextBytes(ByteArray(16))
                java.security.MessageDigest.getInstance("SHA-256").digest(byteArrayOf(0))
            } catch (e: Exception) {
                // Ignore pre-warming failure
            }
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
                try {
                    broadcastTopologyGossip()
                    broadcastLocationIfEnabled()
                } catch (e: Exception) {
                    android.util.Log.e("MainViewModel", "Error in periodic topology gossip: ${e.message}", e)
                }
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
        // Only advertise direct, active neighbors heard via beacons/GATT.
        // Advertising far peers learned via gossip would create phantom 1-hop links
        // with null MAC addresses that mask valid multi-hop relay paths.
        val neighbors = peerManager.getAllPeers()
            .filter {
                !peerManager.isSelfNode(it.peerId) &&
                it.trekId == trekId &&
                it.bluetoothAddress != null &&
                it.isAlive
            }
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
        topologyGraph.updateExternalAdjacency(senderId, known, localNodeId)
        _adjacencyList.value = topologyGraph.getSnapshot()
        var added = false
        for (id in known) {
            if (peerManager.getPeer(id) == null) {
                peerManager.noteGossipedPeer(id, null, trekId)
                added = true
            }
        }
        // Immediately evaluate pending traffic over updated or recovered topology paths
        storeAndForwardEngine.triggerImmediateCheck()
        messageForwarder.flushRelayQueue()
        android.util.Log.d("MainViewModel", "[GOSSIP] Learned ${known.size} edge(s) via $senderId (added=$added)")
    }

    fun hasLocationPermission(): Boolean =
        LocationTracker.hasPermission(getApplication<Application>())

    fun hasFineLocationPermission(): Boolean =
        LocationTracker.hasFinePermission(getApplication<Application>())

    fun isDeviceLocationEnabled(): Boolean =
        LocationTracker.isLocationEnabled(getApplication<Application>())

    private fun restoreLocationSharing() {
        if (!userPreferences.isLocationSharingEnabled()) return
        if (!hasLocationPermission()) {
            userPreferences.setLocationSharingEnabled(false)
            _locationStatus.value = "Location permission is off."
            return
        }
        if (userPreferences.getActiveTrekId() == null) {
            _locationStatus.value = "Location sharing will start when you join a trek."
            return
        }
        startLocationTracking()
    }

    fun setLocationSharingEnabled(enabled: Boolean) {
        if (!enabled) {
            val wasEnabled = userPreferences.isLocationSharingEnabled()
            userPreferences.setLocationSharingEnabled(false)
            if (wasEnabled) {
                stopLocationTracking(sendClear = true)
            } else {
                locationTracker.stop()
                _myLocation.value = null
                _locationStatus.value = null
            }
            return
        }

        if (!hasLocationPermission()) {
            userPreferences.setLocationSharingEnabled(false)
            _locationStatus.value = "Location permission is off."
            return
        }

        // Keep the preference on even before a trek exists. No location is
        // collected or broadcast until the user joins an active trek.
        userPreferences.setLocationSharingEnabled(true)
        if (userPreferences.getActiveTrekId() == null) {
            locationTracker.stop()
            _myLocation.value = null
            _locationStatus.value = "Location sharing will start when you join a trek."
            return
        }
        startLocationTracking()
    }

    fun onLocationPermissionDenied() {
        userPreferences.setLocationSharingEnabled(false)
        locationTracker.stop()
        _myLocation.value = null
        _locationStatus.value = "Location permission is off."
    }

    /**
     * Called after the user returns from the system location/GPS screen.
     * Re-evaluates providers so enabling GPS mid-session starts fixes without
     * requiring the user to toggle sharing off and on.
     */
    fun retryLocationTracking() {
        if (!userPreferences.isLocationSharingEnabled()) return
        if (!hasLocationPermission()) {
            userPreferences.setLocationSharingEnabled(false)
            locationTracker.stop()
            _myLocation.value = null
            _locationStatus.value = "Location permission is off."
            return
        }
        if (userPreferences.getActiveTrekId() == null) {
            locationTracker.stop()
            _myLocation.value = null
            _locationStatus.value = "Location sharing will start when you join a trek."
            return
        }
        _locationStatus.value = "Waiting for a GPS fix…"
        locationTracker.restart()
    }

    private fun startLocationTracking() {
        if (!userPreferences.isLocationSharingEnabled()) return
        if (userPreferences.getActiveTrekId() == null) {
            _locationStatus.value = "Location sharing will start when you join a trek."
            return
        }
        _locationStatus.value = "Waiting for a GPS fix…"
        locationTracker.start()
    }

    private fun stopLocationTracking(sendClear: Boolean) {
        if (sendClear) sendLocationClearPacket()
        locationTracker.stop()
        _myLocation.value = null
        peerManager.clearPeerLocations()
        lastBroadcastLocation = null
        lastLocationBroadcastAt = 0L
        _locationStatus.value = null
    }

    /**
     * Starts native GPS fixes for the offline map view if location permission is granted.
     */
    fun startMapLocationTracking() {
        if (hasLocationPermission()) {
            userPreferences.setLocationSharingEnabled(true)
            locationTracker.start()
            if (::checkpointManager.isInitialized) {
                broadcastCheckpointSyncRequest()
            }
        }
    }

    /**
     * Broadcast the current fix at most every 10 seconds, or immediately after
     * a meaningful move (5 m). If no peer is reachable the throttle is left
     * open so the next discovery sends the fix straight away.
     */
    private fun broadcastLocationIfEnabled(force: Boolean = false) {
        val trekId = userPreferences.getActiveTrekId() ?: "DEFAULT_TREK"
        val now = System.currentTimeMillis()
        val location = _myLocation.value?.takeIf { it.isFresh(now) } ?: return
        val moved = lastBroadcastLocation?.let {
            GeoDistance.haversineMeters(it, location) >= LOCATION_MIN_MOVE_METERS
        } ?: true
        if (!force && !moved && now - lastLocationBroadcastAt < LOCATION_BROADCAST_INTERVAL_MS) {
            return
        }

        sendLocationPacket(trekId, location)
        lastLocationBroadcastAt = now
        lastBroadcastLocation = location
    }

    private fun sendLocationClearPacket() {
        val trekId = userPreferences.getActiveTrekId() ?: "DEFAULT_TREK"
        sendLocationPacket(
            trekId,
            SharedLocation(
                latitude = 0.0,
                longitude = 0.0,
                accuracyMeters = 0f,
                timestamp = System.currentTimeMillis(),
                sharing = false
            )
        )
    }

    private fun sendLocationPacket(trekId: String, location: SharedLocation) {
        val plaintext = LocationProtocol.encode(location)
        val crypto = cryptoForTrek(trekId)
        val payload = if (crypto.isEncryptionEnabled) crypto.encrypt(plaintext) else plaintext
        val packet = MeshPacket.create(
            type = MessageType.PEER_LOCATION,
            messageId = UUID.randomUUID(),
            sourceId = localNodeId,
            destinationId = Message.BROADCAST_DESTINATION,
            trekId = trekId,
            ttl = LOCATION_TTL,
            priority = PacketPriority.MEDIUM,
            payload = payload
        )
        broadcastPacket(packet)
    }

    private fun handleIncomingPeerLocation(packet: MeshPacket) {
        val packetTrekId = packet.header.trekId.trim()
        val activeTrekId = userPreferences.getActiveTrekId()?.trim() ?: "DEFAULT_TREK"
        val matches = packetTrekId.equals(activeTrekId, ignoreCase = true) ||
            Message.isGeneralTrek(packetTrekId) ||
            packetTrekId == "DEFAULT_TREK" ||
            activeTrekId == "DEFAULT_TREK"
        if (!matches) return

        val senderId = packet.header.sourceId.trim()
        if (senderId.isBlank() || peerManager.isSelfNode(senderId)) return

        val raw = cryptoForTrek(packetTrekId).decrypt(packet.payload) ?: return
        val location = LocationProtocol.decode(raw) ?: return
        if (peerManager.getPeer(senderId) == null) {
            peerManager.noteGossipedPeer(senderId, null, packetTrekId)
        }
        peerManager.updatePeerLocation(senderId, location.takeIf { it.sharing })
        android.util.Log.d(
            "MainViewModel",
            "[LOC] ${if (location.sharing) "Updated" else "Cleared"} location for $senderId"
        )
    }

    /**
     * Broadcasts all existing checkpoints and check-ins for the active trek to all mesh peers.
     */
    fun syncCheckpointsWithConnectedPeers() {
        if (!::checkpointManager.isInitialized) return
        val effectiveTrekId = userPreferences.getActiveTrekId() ?: "DEFAULT_TREK"
        val checkpoints = checkpointManager.getAllCheckpoints()
        val checkIns = checkpointManager.getAllCheckIns()
        if (checkpoints.isEmpty()) return

        viewModelScope.launch(Dispatchers.IO) {
            checkpoints.forEach { cp ->
                val targetCp = if (cp.trekId == "DEFAULT_TREK" && effectiveTrekId != "DEFAULT_TREK") {
                    cp.copy(trekId = effectiveTrekId)
                } else cp
                broadcastCheckpointCreatePacket(targetCp)
            }
            checkIns.forEach { ci ->
                val targetCi = if (ci.trekId == "DEFAULT_TREK" && effectiveTrekId != "DEFAULT_TREK") {
                    ci.copy(trekId = effectiveTrekId)
                } else ci
                broadcastCheckpointCheckInPacket(targetCi)
            }
        }
    }

    /**
     * Broadcasts a request asking peers to send any checkpoints they hold for the current trek.
     */
    fun broadcastCheckpointSyncRequest() {
        val trekId = userPreferences.getActiveTrekId() ?: "DEFAULT_TREK"
        val crypto = cryptoForTrek(trekId)
        val plaintext = localNodeId.toByteArray(Charsets.UTF_8)
        val payload = if (crypto.isEncryptionEnabled) crypto.encrypt(plaintext) else plaintext
        val packet = MeshPacket.create(
            type = MessageType.CHECKPOINT_SYNC_REQUEST,
            messageId = UUID.randomUUID(),
            sourceId = localNodeId,
            destinationId = Message.BROADCAST_DESTINATION,
            trekId = trekId,
            ttl = Message.DEFAULT_TTL,
            priority = PacketPriority.HIGH,
            payload = payload
        )
        broadcastPacket(packet)
    }

    private fun handleIncomingCheckpointSyncRequest(packet: MeshPacket) {
        val packetTrekId = packet.header.trekId.trim()
        val activeTrekId = userPreferences.getActiveTrekId()?.trim() ?: "DEFAULT_TREK"
        val matches = packetTrekId.equals(activeTrekId, ignoreCase = true) ||
            Message.isGeneralTrek(packetTrekId) ||
            packetTrekId == "DEFAULT_TREK" ||
            activeTrekId == "DEFAULT_TREK"
        if (!matches) return

        syncCheckpointsWithConnectedPeers()
    }

    fun broadcastCheckpointCreatePacket(checkpoint: TrekCheckpoint) {
        val trekId = checkpoint.trekId
        val plaintext = CheckpointProtocol.encodeCheckpoint(checkpoint)
        val crypto = cryptoForTrek(trekId)
        val payload = if (crypto.isEncryptionEnabled) crypto.encrypt(plaintext) else plaintext
        val packet = MeshPacket.create(
            type = MessageType.CHECKPOINT_CREATE,
            messageId = UUID.randomUUID(),
            sourceId = localNodeId,
            destinationId = Message.BROADCAST_DESTINATION,
            trekId = trekId,
            ttl = Message.DEFAULT_TTL,
            priority = PacketPriority.HIGH,
            payload = payload
        )
        broadcastPacket(packet)
    }

    fun broadcastCheckpointCheckInPacket(checkIn: CheckpointCheckIn) {
        val trekId = checkIn.trekId
        val plaintext = CheckpointProtocol.encodeCheckIn(checkIn)
        val crypto = cryptoForTrek(trekId)
        val payload = if (crypto.isEncryptionEnabled) crypto.encrypt(plaintext) else plaintext
        val packet = MeshPacket.create(
            type = MessageType.CHECKPOINT_CHECKIN,
            messageId = UUID.randomUUID(),
            sourceId = localNodeId,
            destinationId = Message.BROADCAST_DESTINATION,
            trekId = trekId,
            ttl = Message.DEFAULT_TTL,
            priority = PacketPriority.HIGH,
            payload = payload
        )
        broadcastPacket(packet)
    }

    private fun handleIncomingCheckpointCreate(packet: MeshPacket) {
        val packetTrekId = packet.header.trekId.trim()
        val activeTrekId = userPreferences.getActiveTrekId()?.trim() ?: "DEFAULT_TREK"
        val matches = packetTrekId.equals(activeTrekId, ignoreCase = true) ||
            Message.isGeneralTrek(packetTrekId) ||
            packetTrekId == "DEFAULT_TREK" ||
            activeTrekId == "DEFAULT_TREK"
        if (!matches) return

        val raw = cryptoForTrek(packetTrekId).decrypt(packet.payload) ?: packet.payload
        val checkpoint = CheckpointProtocol.decodeCheckpoint(raw) ?: return
        if (::checkpointManager.isInitialized) {
            val normalizedCp = if (activeTrekId != "DEFAULT_TREK" && checkpoint.trekId == "DEFAULT_TREK") {
                checkpoint.copy(trekId = activeTrekId)
            } else {
                checkpoint
            }
            checkpointManager.handleIncomingCheckpoint(normalizedCp)
        }
    }

    private fun handleIncomingCheckpointCheckIn(packet: MeshPacket) {
        val packetTrekId = packet.header.trekId.trim()
        val activeTrekId = userPreferences.getActiveTrekId()?.trim() ?: "DEFAULT_TREK"
        val matches = packetTrekId.equals(activeTrekId, ignoreCase = true) ||
            Message.isGeneralTrek(packetTrekId) ||
            packetTrekId == "DEFAULT_TREK" ||
            activeTrekId == "DEFAULT_TREK"
        if (!matches) return

        val raw = cryptoForTrek(packetTrekId).decrypt(packet.payload) ?: packet.payload
        val checkIn = CheckpointProtocol.decodeCheckIn(raw) ?: return
        if (::checkpointManager.isInitialized) {
            val normalizedCi = if (activeTrekId != "DEFAULT_TREK" && checkIn.trekId == "DEFAULT_TREK") {
                checkIn.copy(trekId = activeTrekId)
            } else {
                checkIn
            }
            checkpointManager.handleIncomingCheckIn(normalizedCi)
        }
    }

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
                    bleManager.sendPacket(targetAddress, packet) { success ->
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

        if (packet.header.priority == PacketPriority.HIGH) {
            // Emergency SOS: prioritize ready/connected peers first, and dispatch
            // concurrently so a single slow-connecting node cannot block alerts to everyone.
            val sortedTargets = targets.sortedByDescending { addr ->
                if (bleManager.isPeerReady(addr)) 2
                else if (bleManager.isPeerConnected(addr)) 1
                else 0
            }
            sortedTargets.forEach { addr ->
                viewModelScope.launch(Dispatchers.IO) {
                    try {
                        bleManager.sendPacketConfirmed(addr, packet) { ok ->
                            android.util.Log.d("MainViewModel", "[BC_SOS] Emergency packet to $addr: success=$ok")
                        }
                    } catch (e: Exception) {
                        android.util.Log.w("MainViewModel", "[BC_SOS] Emergency packet to $addr failed: ${e.message}")
                    }
                }
            }
            return
        }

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

    /** `general` route segments and the legacy namespace are the same scope. */
    fun normalizeTrekScope(trekId: String?): String {
        val raw = trekId?.trim().orEmpty()
        return when {
            raw.isBlank() -> Message.GENERAL_TREK_ID
            raw.equals("general", ignoreCase = true) -> Message.GENERAL_TREK_ID
            Message.isGeneralTrek(raw) -> Message.GENERAL_TREK_ID
            else -> raw.uppercase(java.util.Locale.ROOT)
        }
    }

    fun cryptoForTrek(trekId: String?): CryptoManager {
        if (!userPreferences.isEncryptionEnabled()) {
            return CryptoManager(null)
        }
        val scope = normalizeTrekScope(trekId)
        return trekCryptoCache.getOrPut(scope) {
            CryptoManager(userPreferences.getTrekPasskey(scope))
        }
    }

    fun setAppTheme(theme: AppTheme) {
        userPreferences.setAppTheme(theme)
    }

    fun setEncryptionEnabled(enabled: Boolean) {
        userPreferences.setEncryptionEnabled(enabled)
        trekCryptoCache.clear()
        val activeTrekId = userPreferences.getActiveTrekId() ?: Message.GENERAL_TREK_ID
        cryptoManager = cryptoForTrek(activeTrekId)
    }

    fun updateGeneralTrekPasskey(newKey: String) {
        userPreferences.setTrekPasskey(newKey, Message.GENERAL_TREK_ID)
        trekCryptoCache.remove(Message.GENERAL_TREK_ID)
        val activeTrekId = userPreferences.getActiveTrekId()
        if (activeTrekId == null || Message.isGeneralTrek(activeTrekId)) {
            cryptoManager = cryptoForTrek(Message.GENERAL_TREK_ID)
        }
    }

    private fun refreshTrekState() {
        _treks.value = trekRepository.getActiveTreks()
        _archivedTreks.value = trekRepository.getArchivedTreks()
        val activeId = userPreferences.getActiveTrekId()
        _activeTrek.value = activeId?.let { trekRepository.getTrek(it) }
        if (::checkpointManager.isInitialized) {
            checkpointManager.loadForTrek(activeId)
        }
    }

    /**
     * Restores the active trek after process death. A preferences ID that has
     * no treks row (first upgrade from a build that never persisted treks) is
     * materialized instead of silently dropping the user into general chat.
     */
    private fun restoreTrekState() {
        val activeId = userPreferences.getActiveTrekId()?.trim()?.takeIf { it.isNotBlank() }
        if (activeId == null) {
            cryptoManager = cryptoForTrek(Message.GENERAL_TREK_ID)
            refreshTrekState()
            refreshMemberPresence()
            return
        }
        val name = userPreferences.getActiveTrekName()?.trim()?.takeIf { it.isNotBlank() }
            ?: "Trek $activeId"
        var trek = trekRepository.getTrek(activeId)
        if (trek == null) {
            val hasKey = !userPreferences.getTrekPasskey(activeId).isNullOrBlank()
            trek = Trek(
                trekId = activeId,
                trekName = name,
                creatorId = localNodeId,
                status = "ACTIVE",
                privacyMode = if (hasKey) TrekPrivacy.INVITE_ONLY else TrekPrivacy.OPEN
            )
            trekRepository.saveTrek(trek)
        } else if (!trek.isActive) {
            trek = trekRepository.reopenTrek(activeId) ?: trek
        }
        userPreferences.setActiveTrek(trek.trekId, trek.trekName)
        cryptoManager = cryptoForTrek(trek.trekId)
        refreshTrekState()
        refreshMemberPresence()
    }

    /** Reset radio-visible graph state when the active trek changes. */
    private fun activateTrekLocally(trek: Trek, key: String?) {
        // Tell the old trek to forget our position before moving the scope.
        if (userPreferences.isLocationSharingEnabled() &&
            userPreferences.getActiveTrekId() != trek.trekId
        ) {
            sendLocationClearPacket()
        }
        userPreferences.setActiveTrek(trek.trekId, trek.trekName)
        userPreferences.setTrekPasskey(key, trek.trekId)
        trekCryptoCache.remove(normalizeTrekScope(trek.trekId))
        cryptoManager = cryptoForTrek(trek.trekId)
        peerManager.clear()
        lastBroadcastLocation = null
        lastLocationBroadcastAt = 0L
        topologyGraph.clear()
        _routes.value = emptyList()
        _adjacencyList.value = emptyMap()
        _activeConnectionsCount.value = 0
        memberStatusCache.clear()
        _memberPresences.value = emptyList()
        _activeTrek.value = trek
        refreshTrekState()
        refreshSosState()
        refreshMemberEvents()
        updateMeshBeacon()
        broadcastTopologyGossip()
        if (hasLocationPermission()) {
            userPreferences.setLocationSharingEnabled(true)
            startLocationTracking()
        }
        if (::checkpointManager.isInitialized) {
            checkpointRepository.migrateCheckpointsToTrek("DEFAULT_TREK", trek.trekId)
            checkpointManager.loadForTrek(trek.trekId)
            syncCheckpointsWithConnectedPeers()
            broadcastCheckpointSyncRequest()
        }
        broadcastLocationIfEnabled(force = true)
    }

    fun createTrek(
        name: String,
        description: String = "",
        privacy: TrekPrivacy = TrekPrivacy.INVITE_ONLY
    ): String {
        val trekId = "TRK-${UUID.randomUUID().toString().replace("-", "").take(6).uppercase()}"
        val key = if (privacy == TrekPrivacy.INVITE_ONLY) TrekInvites.generateKey() else null
        val trek = Trek(
            trekId = trekId,
            trekName = name.trim(),
            creatorId = localNodeId,
            description = description.trim(),
            privacyMode = privacy
        )
        trekRepository.saveTrek(trek)
        activateTrekLocally(trek, key)
        return trekId
    }

    /**
     * Accepts `TM1|TREK|KEY` or a bare Trek ID. Bare IDs are only appropriate
     * for open treks and never receive the legacy "INVITE" placeholder key.
     * @return null on success, otherwise a user-facing error.
     */
    fun joinTrek(inviteOrTrekId: String, trekName: String? = null): String? {
        val parsed = TrekInvites.parse(inviteOrTrekId)
            ?: return "Enter a valid invite (TM1|TREK|KEY) or Trek ID."
        val existing = trekRepository.getTrek(parsed.trekId)
        if (existing?.privacyMode == TrekPrivacy.INVITE_ONLY && parsed.key.isBlank()) {
            return "This trek is invite-only. Paste the full invite code."
        }
        val resolvedName = trekName?.trim()?.takeIf { it.isNotBlank() }
            ?: existing?.trekName
            ?: "Trek ${parsed.trekId}"
        val trek = existing?.copy(
            trekName = resolvedName,
            status = "ACTIVE",
            archived = false
        ) ?: Trek(
            trekId = parsed.trekId,
            trekName = resolvedName,
            creatorId = localNodeId,
            privacyMode = if (parsed.key.isNotBlank()) TrekPrivacy.INVITE_ONLY else TrekPrivacy.OPEN
        )
        trekRepository.saveTrek(trek)
        activateTrekLocally(trek, parsed.key.takeIf { it.isNotBlank() })
        return null
    }

    fun switchTrek(trekId: String): Boolean {
        val scope = normalizeTrekScope(trekId)
        if (Message.isGeneralTrek(scope)) return false
        val current = trekRepository.getTrek(scope) ?: return false
        val reopened = if (current.isActive) current else (trekRepository.reopenTrek(scope) ?: current)
        activateTrekLocally(reopened, userPreferences.getTrekPasskey(scope))
        return true
    }

    fun leaveTrek() {
        if (userPreferences.isLocationSharingEnabled()) {
            setLocationSharingEnabled(false)
        }
        val activeId = userPreferences.getActiveTrekId()
        if (activeId != null) {
            trekRepository.markLeft(activeId)
            val now = System.currentTimeMillis()
            val event = MemberEvent(
                eventId = "LEFT|$activeId|$localNodeId|${now / 60_000L}",
                trekId = activeId,
                actorId = localNodeId,
                actorName = userPreferences.getDisplayName(),
                type = MemberEventType.LEFT_TREK,
                timestamp = now,
                lastSeen = now,
                resolved = true
            )
            if (memberEventRepository.saveEvent(event)) broadcastMemberEvent(event)
            refreshMemberEvents()
        }
        userPreferences.clearActiveTrek()
        cryptoManager = cryptoForTrek(Message.GENERAL_TREK_ID)
        peerManager.clear()
        topologyGraph.clear()
        _routes.value = emptyList()
        _adjacencyList.value = emptyMap()
        _activeConnectionsCount.value = 0
        memberStatusCache.clear()
        _memberPresences.value = emptyList()
        _activeTrek.value = null
        refreshTrekState()
        refreshSosState()
        refreshMemberEvents()
        updateMeshBeacon()
        broadcastTopologyGossip()
    }

    fun getTrekInvite(trekId: String? = userPreferences.getActiveTrekId()): String? {
        val id = trekId?.trim()?.takeIf { it.isNotBlank() } ?: return null
        val trek = trekRepository.getTrek(id) ?: return null
        if (trek.privacyMode == TrekPrivacy.OPEN) return id
        val key = userPreferences.getTrekPasskey(id) ?: return null
        return try {
            TrekInvites.createInvite(id, key)
        } catch (e: Exception) {
            null
        }
    }

    private fun startMemberMonitor() {
        memberMonitorJob?.cancel()
        memberMonitorJob = viewModelScope.launch {
            while (isActive) {
                delay(5_000L)
                try {
                    if (userPreferences.getActiveTrekId() != null) {
                        refreshMemberPresence()
                    }
                } catch (e: Exception) {
                    android.util.Log.e("MainViewModel", "Error in member monitor: ${e.message}", e)
                }
            }
        }
    }

    /**
     * Recompute dashboard presence. Status transitions are persisted and
     * gossiped as MEMBER_EVENT; unchanged samples only refresh the list.
     */
    fun refreshMemberPresence() {
        val trekId = userPreferences.getActiveTrekId() ?: run {
            _memberPresences.value = emptyList()
            return
        }
        val now = System.currentTimeMillis()
        val livePeers = peerManager.getAllPeers().associateBy {
            PeerIdentity.normalize(it.peerId)
        }
        val peers = (_knownPeers.value + peerManager.getAllPeers())
            .distinctBy { PeerIdentity.normalize(it.peerId) }
            .filter {
                it.trekId.equals(trekId, ignoreCase = true) &&
                    !peerManager.isSelfNode(it.peerId)
            }

        val presences = peers.map { peer ->
            val live = livePeers[PeerIdentity.normalize(peer.peerId)] != null
            PresenceEvaluator.evaluate(
                trekId = trekId,
                peer = peer,
                now = now,
                hasLiveBeacon = live,
                isGossipFresh = peerManager.isGossipFresh(peer.peerId)
            )
        }.sortedWith(
            compareBy<MemberPresence> { presencePriority(it.status) }
                .thenByDescending { it.lastSeen ?: 0L }
        )
        _memberPresences.value = presences

        if (memberStatusCache.isEmpty()) {
            // Startup/trek-switch seed: never emit events for a pre-existing
            // state that the user simply has not seen yet.
            presences.forEach { memberStatusCache[presenceKey(it.trekId, it.peerId)] = it.status }
            return
        }

        presences.forEach { presence ->
            val key = presenceKey(presence.trekId, presence.peerId)
            val previous = memberStatusCache.put(key, presence.status)
            when {
                PresenceEvaluator.shouldRecordDisconnect(previous, presence.status) ->
                    recordMemberDisconnect(presence, previous)
                PresenceEvaluator.shouldRecordReconnect(previous, presence.status) ->
                    recordMemberReconnect(presence)
            }
        }
    }

    private fun presenceKey(trekId: String, peerId: String): String =
        "${normalizeTrekScope(trekId)}|${PeerIdentity.normalize(peerId)}"

    private fun presencePriority(status: MemberStatus): Int = when (status) {
        MemberStatus.ONLINE -> 0
        MemberStatus.RELAYED -> 1
        MemberStatus.SUSPECTED_DISCONNECTED -> 2
        MemberStatus.DISCONNECTED -> 3
        MemberStatus.LEFT_TREK -> 4
    }

    private fun recordMemberDisconnect(presence: MemberPresence, previous: MemberStatus?) {
        val now = System.currentTimeMillis()
        val lastSeen = presence.lastSeen ?: 0L
        val event = MemberEvent(
            eventId = "D|${normalizeTrekScope(presence.trekId)}|${presence.peerId}|$lastSeen",
            trekId = normalizeTrekScope(presence.trekId),
            actorId = presence.peerId,
            actorName = presence.displayName,
            type = MemberEventType.DISCONNECTED,
            timestamp = now,
            lastSeen = presence.lastSeen,
            longitude = null,
            latitude = null
        )
        if (memberEventRepository.saveEvent(event)) {
            broadcastMemberEvent(event)
            notifyMemberEvent(event)
            refreshMemberEvents()
        }
        android.util.Log.d(
            "MainViewModel",
            "[PRESENCE] ${presence.displayName} ${previous ?: "?"} -> DISCONNECTED"
        )
    }

    private fun recordMemberReconnect(presence: MemberPresence) {
        val now = System.currentTimeMillis()
        memberEventRepository.resolveDisconnectEvents(
            normalizeTrekScope(presence.trekId),
            presence.peerId,
            now
        )
        val event = MemberEvent(
            eventId = "R|${normalizeTrekScope(presence.trekId)}|${presence.peerId}|${now / 60_000L}",
            trekId = normalizeTrekScope(presence.trekId),
            actorId = presence.peerId,
            actorName = presence.displayName,
            type = MemberEventType.RECONNECTED,
            timestamp = now,
            lastSeen = presence.lastSeen,
            resolved = true
        )
        if (memberEventRepository.saveEvent(event)) {
            broadcastMemberEvent(event)
            notifyMemberEvent(event)
            refreshMemberEvents()
        }
    }

    private fun refreshMemberEvents() {
        val trekId = userPreferences.getActiveTrekId()
        _memberEvents.value = if (trekId == null) emptyList()
        else memberEventRepository.getEventsForTrek(trekId)
    }

    private fun broadcastMemberEvent(event: MemberEvent) {
        val packet = MeshPacket.create(
            type = MessageType.MEMBER_EVENT,
            messageId = UUID.randomUUID(),
            sourceId = localNodeId,
            destinationId = Message.BROADCAST_DESTINATION,
            trekId = event.trekId,
            ttl = Message.DEFAULT_TTL,
            priority = PacketPriority.MEDIUM,
            payload = MemberEventProtocol.encode(event)
        )
        broadcastPacket(packet)
    }

    private fun handleIncomingMemberEvent(packet: MeshPacket) {
        val event = MemberEventProtocol.decode(packet.payload) ?: return
        if (event.actorId == localNodeId) return
        if (!memberEventRepository.saveEvent(event)) return
        if (event.type == MemberEventType.RECONNECTED) {
            memberEventRepository.resolveDisconnectEvents(
                event.trekId,
                event.actorId,
                event.timestamp
            )
        }
        val key = presenceKey(event.trekId, event.actorId)
        when (event.type) {
            MemberEventType.DISCONNECTED -> memberStatusCache[key] = MemberStatus.DISCONNECTED
            MemberEventType.RECONNECTED -> {
                if (memberStatusCache[key] == MemberStatus.DISCONNECTED) {
                    memberStatusCache[key] = MemberStatus.ONLINE
                }
            }
            MemberEventType.LEFT_TREK -> memberStatusCache[key] = MemberStatus.LEFT_TREK
        }
        notifyMemberEvent(event)
        refreshMemberEvents()
        refreshMemberPresence()
    }

    private fun notifyMemberEvent(event: MemberEvent) {
        try {
            val app = getApplication<Application>()
            val channelId = "trailmesh_member_v1"
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
                app.getSystemService(android.app.NotificationManager::class.java)
                    ?.createNotificationChannel(
                        android.app.NotificationChannel(
                            channelId,
                            "Trek member activity",
                            android.app.NotificationManager.IMPORTANCE_DEFAULT
                        ).apply { description = "Hiker disconnect and reconnect alerts" }
                    )
            }
            val title = when (event.type) {
                MemberEventType.DISCONNECTED -> "${event.actorName.ifBlank { event.actorId }} disconnected"
                MemberEventType.RECONNECTED -> "${event.actorName.ifBlank { event.actorId }} reconnected"
                MemberEventType.LEFT_TREK -> "${event.actorName.ifBlank { event.actorId }} left the trek"
            }
            val mutFlag = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.M)
                android.app.PendingIntent.FLAG_IMMUTABLE else 0
            val openDashboard = android.app.PendingIntent.getActivity(
                app,
                ("member_notif|${event.trekId}|${event.eventId}").hashCode(),
                android.content.Intent(app, com.example.mini_project.MainActivity::class.java)
                    .setAction("com.example.mini_project.TREK_DASHBOARD")
                    .addFlags(android.content.Intent.FLAG_ACTIVITY_SINGLE_TOP or android.content.Intent.FLAG_ACTIVITY_CLEAR_TOP)
                    .putExtra(EXTRA_SOS_ACTION, "TREK_DASHBOARD")
                    .putExtra(EXTRA_SOS_TREK_ID, event.trekId),
                android.app.PendingIntent.FLAG_UPDATE_CURRENT or mutFlag
            )
            val notification = androidx.core.app.NotificationCompat.Builder(app, channelId)
                .setSmallIcon(com.example.mini_project.R.mipmap.ic_launcher)
                .setContentTitle(title)
                .setContentText("Trek: ${event.trekId}")
                .setPriority(androidx.core.app.NotificationCompat.PRIORITY_DEFAULT)
                .setAutoCancel(true)
                .setContentIntent(openDashboard)
                .build()
            val canNotify = android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.TIRAMISU ||
                androidx.core.content.ContextCompat.checkSelfPermission(
                    app, android.Manifest.permission.POST_NOTIFICATIONS
                ) == android.content.pm.PackageManager.PERMISSION_GRANTED
            if (canNotify) {
                androidx.core.app.NotificationManagerCompat.from(app).notify(
                    ("member|${event.trekId}|${event.eventId}").hashCode(),
                    notification
                )
            }
        } catch (e: Exception) {
            android.util.Log.w("MainViewModel", "[PRESENCE] notification failed: ${e.message}")
        }
    }

    fun triggerSos(alertText: String) {
        val activeTrekId = userPreferences.getActiveTrekId() ?: Message.GENERAL_TREK_ID
        val displayName = userPreferences.getDisplayName()
        val now = System.currentTimeMillis()
        val text = alertText.ifBlank { "EMERGENCY: Trekker in distress! Needs immediate assistance." }
        val sosId = UUID.randomUUID().toString()

        userPreferences.setSosActive(true)
        batteryOptimizer.setPowerMode(PowerMode.EMERGENCY_SOS)

        // 1. FAST PATH: Update over-the-air beacon payload immediately (< 10ms)
        // so any nearby listening scanner hears the distress beacon instantly.
        updateMeshBeacon()

        // 2. FAST PATH: Dispatch the initial high-priority SOS broadcast packet
        sosManager.triggerLocalSos(activeTrekId, displayName, text, sosId)

        val sos = Message(
            messageId = sosId,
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

        // 3. FAST PATH: Optimistically update in-memory message list for instant UI feedback
        _messages.update { current -> current + sos }

        val incident = SosIncident(
            sosId = sosId,
            trekId = activeTrekId,
            senderId = localNodeId,
            senderName = displayName,
            createdAt = now,
            message = text,
            status = SosStatus.ACTIVE,
            escalationDeadline = now + userPreferences.getSosAckTimeoutMs(),
            updatedAt = now,
            origin = true
        )
        scheduleSosEscalation(incident)

        // 4. BACKGROUND PATH: Persist to SQLite and refresh state off the main UI thread
        viewModelScope.launch(Dispatchers.IO) {
            sosRepository.saveIncident(incident)
            messageRepository.saveMessage(sos)
            refreshSosState()
        }
    }

    fun cancelSos() {
        val activeTrekId = userPreferences.getActiveTrekId() ?: Message.GENERAL_TREK_ID
        val displayName = userPreferences.getDisplayName()
        val incident = sosRepository.getOpenIncidents().firstOrNull {
            it.origin && it.trekId.equals(activeTrekId, ignoreCase = true)
        }

        userPreferences.setSosActive(false)
        batteryOptimizer.setPowerMode(PowerMode.ACTIVE_HIKING)
        sosManager.cancelLocalSos(activeTrekId, displayName)
        if (incident != null) {
            sosJobs.remove(incident.sosId)?.cancel()
            sosRepository.saveIncident(
                incident.copy(
                    status = SosStatus.CANCELLED,
                    updatedAt = System.currentTimeMillis()
                )
            )
            broadcastSosControl(incident, SosControlAction.CANCEL, "SOS cancelled")
            refreshSosState()
        }
        updateMeshBeacon()
    }

    fun acknowledgeSos(
        sosId: String,
        type: SosAckType = SosAckType.COMING,
        message: String = ""
    ): Boolean {
        val incident = sosRepository.getIncident(sosId) ?: return false
        if (!incident.isOpen) return false
        val ack = SosAcknowledgement(
            sosId = sosId,
            responderId = localNodeId,
            responderName = userPreferences.getDisplayName(),
            type = type,
            message = message,
            timestamp = System.currentTimeMillis()
        )
        if (!sosRepository.saveAcknowledgement(ack)) return false
        if (incident.senderId != localNodeId) {
            sendSosControlPacket(
                sosManager.buildAckPacket(
                    sosId = sosId,
                    trekId = incident.trekId,
                    destinationId = incident.senderId,
                    type = type,
                    message = message,
                    responderName = userPreferences.getDisplayName()
                ),
                incident.senderId
            )
        }
        if (incident.origin) {
            // Any explicit acknowledgement cancels automatic escalation.
            sosJobs.remove(sosId)?.cancel()
        }
        refreshSosState()
        return true
    }

    fun resolveSos(sosId: String) {
        val incident = sosRepository.getIncident(sosId) ?: return
        if (!incident.origin) return
        sosJobs.remove(sosId)?.cancel()
        sosRepository.saveIncident(
            incident.copy(status = SosStatus.RESOLVED, updatedAt = System.currentTimeMillis())
        )
        sosManager.cancelLocalSos(incident.trekId, userPreferences.getDisplayName())
        broadcastSosControl(incident, SosControlAction.RESOLVE, "Incident resolved")
        userPreferences.setSosActive(false)
        updateMeshBeacon()
        refreshSosState()
    }

    /** Re-arm deadline timers after process death. */
    private fun restoreSosEscalations() {
        sosRepository.getOpenIncidents()
            .filter { it.origin && it.status == SosStatus.ACTIVE }
            .forEach { scheduleSosEscalation(it) }
    }

    private fun scheduleSosEscalation(incident: SosIncident) {
        if (!incident.origin) return
        sosJobs.remove(incident.sosId)?.cancel()
        val waitMs = (incident.escalationDeadline - System.currentTimeMillis()).coerceAtLeast(0L)
        sosJobs[incident.sosId] = viewModelScope.launch {
            delay(waitMs)
            val current = sosRepository.getIncident(incident.sosId) ?: return@launch
            if (current.status == SosStatus.ACTIVE && current.origin &&
                sosRepository.getExplicitAckCount(current.sosId) == 0
            ) {
                escalateSos(current)
            }
            sosJobs.remove(incident.sosId)
        }
    }

    /**
     * No human acknowledged before the deadline: raise the incident to the
     * general emergency channel. The broadcast marker prevents a late retry
     * from escalating the same incident twice.
     */
    private fun escalateSos(incident: SosIncident) {
        if (incident.escalationBroadcastAt != null) return
        val now = System.currentTimeMillis()
        val escalated = incident.copy(
            status = SosStatus.ESCALATED,
            escalationBroadcastAt = now,
            updatedAt = now
        )
        sosRepository.saveIncident(escalated)

        broadcastPacket(
            sosManager.buildEmergencyPacket(
                sosId = incident.sosId,
                originTrekId = incident.trekId,
                senderName = incident.senderName,
                message = incident.message,
                createdAt = incident.createdAt
            )
        )

        val emergencyMessage = Message(
            messageId = UUID.randomUUID().toString(),
            senderId = localNodeId,
            senderName = incident.senderName,
            destinationId = Message.BROADCAST_DESTINATION,
            trekId = Message.GENERAL_TREK_ID,
            type = MessageType.EMERGENCY_BROADCAST,
            payload = "SOS ESCALATED (${incident.trekId}): ${incident.message}",
            priority = PacketPriority.HIGH,
            ttl = Message.DEFAULT_TTL,
            status = MessageStatus.DELIVERED,
            isOutgoing = true
        )
        messageRepository.saveMessage(emergencyMessage)
        _messages.value = messageRepository.getAllMessages()
        refreshSosState()
    }

    private fun broadcastSosControl(
        incident: SosIncident,
        action: SosControlAction,
        message: String
    ) {
        broadcastPacket(
            sosManager.buildControlPacket(
                sosId = incident.sosId,
                trekId = incident.trekId,
                action = action,
                message = message
            )
        )
    }

    /** Prefer a unicast ACK; fall back to meshed broadcast if no route exists. */
    private fun sendSosControlPacket(packet: MeshPacket, destinationId: String) {
        val address = resolveSendAddress(destinationId)
        if (address != null) {
            packetScheduler.enqueue(packet, address)
        } else {
            broadcastPacket(packet)
        }
    }

    private fun refreshSosState() {
        val open = sosRepository.getOpenIncidents()
        _sosIncidents.value = open
        _sosAcks.value = open.associate { incident ->
            incident.sosId to sosRepository.getAcknowledgements(incident.sosId)
        }
    }

    private fun handleIncomingSosAck(packet: MeshPacket) {
        val ack = sosManager.parseAck(packet) ?: return
        val incident = sosRepository.getIncident(ack.sosId) ?: return
        if (!incident.isOpen) return
        val responderName = ack.responderName.ifBlank {
            peerManager.getPeer(ack.responderId)?.displayName ?: "Node-${ack.responderId}"
        }
        val ackObj = SosAcknowledgement(
            sosId = ack.sosId,
            responderId = ack.responderId,
            responderName = responderName,
            type = ack.type,
            message = ack.message,
            timestamp = ack.timestamp
        )
        val stored = sosRepository.saveAcknowledgement(ackObj)
        if (stored) {
            if (incident.origin) {
                sosJobs.remove(ack.sosId)?.cancel()
            }
            notifySosAck(ackObj, incident)
        }
        refreshSosState()
    }

    private fun handleIncomingSosControl(packet: MeshPacket) {
        val control = sosManager.parseControl(packet) ?: return
        val incident = sosRepository.getIncident(control.sosId) ?: return
        when (control.action) {
            SosControlAction.CANCEL -> {
                sosJobs.remove(control.sosId)?.cancel()
                sosRepository.saveIncident(
                    incident.copy(
                        status = SosStatus.CANCELLED,
                        updatedAt = System.currentTimeMillis()
                    )
                )
                cancelSosNotification(control.sosId)
                if (incident.origin) {
                    sosManager.cancelLocalSos(incident.trekId, userPreferences.getDisplayName())
                } else {
                    stopSosAlarm()
                }
                notifySosControl(control, incident)
                refreshSosState()
            }
            SosControlAction.RESOLVE -> {
                sosJobs.remove(control.sosId)?.cancel()
                sosRepository.saveIncident(
                    incident.copy(
                        status = SosStatus.RESOLVED,
                        updatedAt = System.currentTimeMillis()
                    )
                )
                cancelSosNotification(control.sosId)
                if (incident.origin) {
                    sosManager.cancelLocalSos(incident.trekId, userPreferences.getDisplayName())
                } else {
                    stopSosAlarm()
                }
                notifySosControl(control, incident)
                refreshSosState()
            }
            SosControlAction.ACK_REQUEST -> {
                // A relay asking for acknowledgement is informational only.
            }
        }
    }

    private fun notifySosAck(ack: SosAcknowledgement, incident: SosIncident) {
        try {
            val app = getApplication<Application>()
            val channelId = "trailmesh_sos_ack"
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
                app.getSystemService(android.app.NotificationManager::class.java)
                    ?.createNotificationChannel(
                        android.app.NotificationChannel(
                            channelId,
                            "SOS responses",
                            android.app.NotificationManager.IMPORTANCE_HIGH
                        ).apply { description = "Responses and acknowledgements to SOS alerts" }
                    )
            }
            val mutFlag = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.M)
                android.app.PendingIntent.FLAG_IMMUTABLE else 0
            val openSos = android.app.PendingIntent.getActivity(
                app,
                ("sos_ack|${ack.sosId}|${ack.responderId}").hashCode(),
                android.content.Intent(app, com.example.mini_project.MainActivity::class.java)
                    .setAction("com.example.mini_project.SOS_VIEW")
                    .addFlags(android.content.Intent.FLAG_ACTIVITY_SINGLE_TOP or android.content.Intent.FLAG_ACTIVITY_CLEAR_TOP)
                    .putExtra(EXTRA_SOS_ACTION, SOS_ACTION_VIEW)
                    .putExtra(EXTRA_SOS_ALERT_ID, ack.sosId)
                    .putExtra(EXTRA_SOS_TREK_ID, incident.trekId),
                android.app.PendingIntent.FLAG_UPDATE_CURRENT or mutFlag
            )
            val actionLabel = when (ack.type) {
                SosAckType.COMING -> "is coming to assist"
                SosAckType.WITH_PERSON -> "is with the person"
                SosAckType.SERVICES_CONTACTED -> "contacted emergency services"
                SosAckType.ACKNOWLEDGED -> "acknowledged the alert"
            }
            val body = if (ack.message.isNotBlank()) "${ack.responderName} $actionLabel: \"${ack.message}\"" else "${ack.responderName} $actionLabel"
            val notification = androidx.core.app.NotificationCompat.Builder(app, channelId)
                .setSmallIcon(com.example.mini_project.R.mipmap.ic_launcher)
                .setContentTitle("SOS Response: ${ack.responderName}")
                .setContentText(body)
                .setStyle(androidx.core.app.NotificationCompat.BigTextStyle().bigText(body))
                .setPriority(androidx.core.app.NotificationCompat.PRIORITY_HIGH)
                .setAutoCancel(true)
                .setContentIntent(openSos)
                .build()
            val canNotify = android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.TIRAMISU ||
                androidx.core.content.ContextCompat.checkSelfPermission(
                    app, android.Manifest.permission.POST_NOTIFICATIONS
                ) == android.content.pm.PackageManager.PERMISSION_GRANTED
            if (canNotify) {
                androidx.core.app.NotificationManagerCompat.from(app).notify(
                    ("ack|${ack.sosId}|${ack.responderId}").hashCode(),
                    notification
                )
            }
        } catch (e: Exception) {
            android.util.Log.w("MainViewModel", "[SOS] ack notification failed: ${e.message}")
        }
    }

    private fun notifySosControl(control: SosControlPayload, incident: SosIncident) {
        try {
            val app = getApplication<Application>()
            val channelId = "trailmesh_sos_ack"
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
                app.getSystemService(android.app.NotificationManager::class.java)
                    ?.createNotificationChannel(
                        android.app.NotificationChannel(
                            channelId,
                            "SOS responses",
                            android.app.NotificationManager.IMPORTANCE_HIGH
                        ).apply { description = "Responses and acknowledgements to SOS alerts" }
                    )
            }
            val mutFlag = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.M)
                android.app.PendingIntent.FLAG_IMMUTABLE else 0
            val openSos = android.app.PendingIntent.getActivity(
                app,
                ("sos_ctrl|${control.sosId}").hashCode(),
                android.content.Intent(app, com.example.mini_project.MainActivity::class.java)
                    .setAction("com.example.mini_project.SOS_VIEW")
                    .addFlags(android.content.Intent.FLAG_ACTIVITY_SINGLE_TOP or android.content.Intent.FLAG_ACTIVITY_CLEAR_TOP)
                    .putExtra(EXTRA_SOS_ACTION, SOS_ACTION_VIEW)
                    .putExtra(EXTRA_SOS_ALERT_ID, control.sosId)
                    .putExtra(EXTRA_SOS_TREK_ID, incident.trekId),
                android.app.PendingIntent.FLAG_UPDATE_CURRENT or mutFlag
            )
            val actionText = when (control.action) {
                SosControlAction.CANCEL -> "Cancelled"
                SosControlAction.RESOLVE -> "Resolved"
                SosControlAction.ACK_REQUEST -> return
            }
            val title = "SOS $actionText"
            val body = if (control.message.isNotBlank()) "Emergency $actionText: ${control.message}" else "Emergency $actionText for ${incident.trekId}"
            val notification = androidx.core.app.NotificationCompat.Builder(app, channelId)
                .setSmallIcon(com.example.mini_project.R.mipmap.ic_launcher)
                .setContentTitle(title)
                .setContentText(body)
                .setStyle(androidx.core.app.NotificationCompat.BigTextStyle().bigText(body))
                .setPriority(androidx.core.app.NotificationCompat.PRIORITY_HIGH)
                .setAutoCancel(true)
                .setContentIntent(openSos)
                .build()
            val canNotify = android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.TIRAMISU ||
                androidx.core.content.ContextCompat.checkSelfPermission(
                    app, android.Manifest.permission.POST_NOTIFICATIONS
                ) == android.content.pm.PackageManager.PERMISSION_GRANTED
            if (canNotify) {
                androidx.core.app.NotificationManagerCompat.from(app).notify(
                    ("ctrl|${control.sosId}").hashCode(),
                    notification
                )
            }
        } catch (e: Exception) {
            android.util.Log.w("MainViewModel", "[SOS] control notification failed: ${e.message}")
        }
    }

    private fun handleIncomingEmergency(packet: MeshPacket) {
        val payload = sosManager.parseEmergency(packet) ?: return
        if (payload.senderId == localNodeId) return
        if (!handledEmergencyIds.add(payload.sosId)) return
        val existing = sosRepository.getIncident(payload.sosId)
        val incident = (existing ?: SosIncident(
            sosId = payload.sosId,
            trekId = payload.originTrekId,
            senderId = payload.senderId,
            senderName = payload.senderName,
            createdAt = payload.createdAt,
            latitude = payload.latitude,
            longitude = payload.longitude,
            message = payload.message,
            status = SosStatus.ESCALATED,
            escalationDeadline = payload.createdAt,
            updatedAt = System.currentTimeMillis(),
            origin = false,
            escalationBroadcastAt = System.currentTimeMillis()
        )).copy(
            status = SosStatus.ESCALATED,
            senderName = existing?.senderName ?: payload.senderName,
            message = existing?.message ?: payload.message,
            updatedAt = System.currentTimeMillis()
        )
        sosRepository.saveIncident(incident)

        val emergencyMessage = Message(
            messageId = packet.header.messageId.toString(),
            senderId = payload.senderId,
            senderName = payload.senderName.ifBlank { "Node-${payload.senderId}" },
            destinationId = Message.BROADCAST_DESTINATION,
            trekId = Message.GENERAL_TREK_ID,
            type = MessageType.EMERGENCY_BROADCAST,
            payload = "SOS ESCALATED (${payload.originTrekId}): ${payload.message}",
            priority = PacketPriority.HIGH,
            ttl = packet.header.ttl.toInt(),
            status = MessageStatus.DELIVERED,
            isOutgoing = false
        )
        messageRepository.saveMessage(emergencyMessage)
        _messages.value = messageRepository.getAllMessages()
        triggerSosAlarm(
            com.example.mini_project.sos.DistressAlert(
                alertId = payload.sosId,
                senderId = payload.senderId,
                senderName = payload.senderName,
                trekId = payload.originTrekId,
                timestamp = payload.createdAt,
                messageText = payload.message,
                isResolved = false,
                latitude = payload.latitude,
                longitude = payload.longitude
            )
        )
        refreshSosState()
    }

    private fun recordIncomingSosIncident(
        sosId: String,
        trekId: String,
        senderId: String,
        senderName: String,
        messageText: String,
        createdAt: Long,
        resolved: Boolean
    ) {
        val existing = sosRepository.getIncident(sosId)
        if (resolved) {
            if (existing != null && existing.isOpen) {
                sosJobs.remove(existing.sosId)?.cancel()
                sosRepository.saveIncident(
                    existing.copy(
                        status = SosStatus.CANCELLED,
                        updatedAt = System.currentTimeMillis()
                    )
                )
            }
            refreshSosState()
            return
        }
        val incident = existing?.copy(
            updatedAt = System.currentTimeMillis()
        ) ?: SosIncident(
            sosId = sosId,
            trekId = trekId,
            senderId = senderId,
            senderName = senderName,
            createdAt = createdAt,
            message = messageText,
            status = SosStatus.ACTIVE,
            escalationDeadline = createdAt + userPreferences.getSosAckTimeoutMs(),
            updatedAt = System.currentTimeMillis(),
            origin = false
        )
        sosRepository.saveIncident(incident)
        refreshSosState()
    }

    fun sendTextMessage(destinationId: String, content: String, trekId: String? = null) {
        if (content.isBlank()) return
        val activeTrekId = normalizeTrekScope(
            trekId ?: userPreferences.getActiveTrekId() ?: Message.GENERAL_TREK_ID
        )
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

    /** Reload persisted messages so a returning screen never shows a stale tick. */
    fun refreshMessages() {
        _messages.value = messageRepository.getAllMessages()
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
        preset: ImageQualityPreset = ImageQualityPreset.BALANCED,
        trekId: String? = null
    ) {
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                ImagePreparer.prepareFromUri(getApplication(), uri, preset)
            }
            when (result) {
                is ImagePrepareResult.Success ->
                    sendPreparedImage(destinationId, result.image, preset, trekId)
                is ImagePrepareResult.Error -> notifyImage(result.message)
            }
        }
    }

    fun sendImageFromFile(
        destinationId: String,
        filePath: String,
        preset: ImageQualityPreset = ImageQualityPreset.BALANCED,
        trekId: String? = null
    ) {
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                ImagePreparer.prepareFromFile(File(filePath), preset)
            }
            try { File(filePath).delete() } catch (e: Exception) { /* camera temp cleanup */ }
            when (result) {
                is ImagePrepareResult.Success ->
                    sendPreparedImage(destinationId, result.image, preset, trekId)
                is ImagePrepareResult.Error -> notifyImage(result.message)
            }
        }
    }

    /** Kept for callers that already hold raw bytes (tests/legacy screens). */
    fun sendImageTransfer(
        destinationId: String,
        imageBytes: ByteArray,
        preset: ImageQualityPreset = ImageQualityPreset.BALANCED,
        trekId: String? = null
    ) {
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                ImagePreparer.prepareFromBytes(imageBytes, preset)
            }
            when (result) {
                is ImagePrepareResult.Success ->
                    sendPreparedImage(destinationId, result.image, preset, trekId)
                is ImagePrepareResult.Error -> notifyImage(result.message)
            }
        }
    }

    private suspend fun sendPreparedImage(
        destinationId: String,
        image: com.example.mini_project.transfer.image.PreparedImage,
        preset: ImageQualityPreset,
        trekId: String? = null
    ) {
        val destination = destinationId.trim().ifBlank { return }
        if (!batteryOptimizer.isBulkTransferAllowed()) {
            notifyImage("Photo sending is paused in low-battery mode. Charge the phone or switch power mode.")
            return
        }

        val activeTrekId = normalizeTrekScope(
            trekId ?: userPreferences.getActiveTrekId() ?: Message.GENERAL_TREK_ID
        )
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
                    val senderId = packet.header.sourceId.trim()
                    val senderName = peerManager.getPeer(senderId)?.displayName
                        ?: "Node-$senderId"
                    val alert = sosManager.handleIncomingSosPacket(packet, senderName)
                    val decrypted = cryptoForTrek(packet.header.trekId)
                        .decrypt(packet.payload) ?: packet.payload
                    val payloadText = String(decrypted, Charsets.UTF_8)
                    val incomingSos = Message(
                        messageId = packet.header.messageId.toString(),
                        senderId = senderId,
                        senderName = senderName,
                        destinationId = packet.header.destinationId.trim(),
                        trekId = packet.header.trekId.trim(),
                        type = MessageType.SOS,
                        payload = payloadText,
                        priority = PacketPriority.HIGH,
                        ttl = packet.header.ttl.toInt(),
                        status = MessageStatus.DELIVERED,
                        hopCount = (Message.DEFAULT_TTL - packet.header.ttl.toInt()).coerceAtLeast(0),
                        isOutgoing = false
                    )
                    messageRepository.saveMessage(incomingSos)
                    _messages.update { current ->
                        if (current.any { it.messageId == incomingSos.messageId }) current
                        else current + incomingSos
                    }
                    recordIncomingSosIncident(
                        sosId = packet.header.messageId.toString(),
                        trekId = packet.header.trekId.trim(),
                        senderId = senderId,
                        senderName = senderName,
                        messageText = payloadText,
                        createdAt = System.currentTimeMillis(),
                        resolved = alert?.isResolved == true ||
                            payloadText.startsWith(SosManager.RESOLVED_PREFIX)
                    )
                }

                MessageType.TEXT -> {
                    val decryptedBytes = cryptoForTrek(packet.header.trekId)
                        .decrypt(packet.payload) ?: packet.payload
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

                MessageType.SOS_ACK -> handleIncomingSosAck(packet)
                MessageType.SOS_CONTROL -> handleIncomingSosControl(packet)
                MessageType.MEMBER_EVENT -> handleIncomingMemberEvent(packet)
                MessageType.EMERGENCY_BROADCAST -> handleIncomingEmergency(packet)
                MessageType.PEER_LOCATION -> handleIncomingPeerLocation(packet)
                MessageType.CHECKPOINT_CREATE -> handleIncomingCheckpointCreate(packet)
                MessageType.CHECKPOINT_CHECKIN -> handleIncomingCheckpointCheckIn(packet)
                MessageType.CHECKPOINT_SYNC_REQUEST -> handleIncomingCheckpointSyncRequest(packet)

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
        const val LOCATION_BROADCAST_INTERVAL_MS = 10_000L
        const val LOCATION_MIN_MOVE_METERS = 5.0
        const val LOCATION_TTL = 4
        const val SOS_ALARM_TIMEOUT_MS = 90_000L
        const val SOS_ACTION_VIEW = "sos_view"
        const val SOS_ACTION_MUTE = "sos_mute"
        const val SOS_ACTION_REPLY = "sos_reply"
        const val SOS_ACTION_CHAT_OPEN = "chat_open"
        const val EXTRA_SOS_ACTION = "extra_sos_action"
        const val EXTRA_SOS_ALERT_ID = "extra_sos_alert_id"
        const val EXTRA_SOS_SENDER_ID = "extra_sos_sender_id"
        const val EXTRA_SOS_TREK_ID = "extra_sos_trek_id"
        const val EXTRA_CHAT_PEER_ID = "extra_chat_peer_id"
    }

    /** Read markers and notification slots are scoped by trek + peer. */
    fun chatConversationKey(peerId: String, trekId: String? = null): String {
        val scope = normalizeTrekScope(trekId ?: userPreferences.getActiveTrekId())
        return "$scope|${PeerIdentity.normalize(peerId)}"
    }

    private fun chatNotificationId(peerId: String, trekId: String?): Int =
        chatConversationKey(peerId, trekId).hashCode()

    /** Peer whose chat is currently open on screen (null = no chat open). */
    @Volatile
    var activeChatPeerId: String? = null
        private set

    @Volatile
    var activeChatTrekId: String? = null
        private set

    /**
     * Called by ChatScreen on enter/exit. Opening a chat also clears any
     * pending notification and records the read marker for that conversation.
     */
    fun setActiveChat(peerId: String?, trekId: String? = null) {
        activeChatPeerId = peerId?.trim()?.takeIf { it.isNotBlank() }
        activeChatTrekId = if (activeChatPeerId == null) null else normalizeTrekScope(
            trekId ?: userPreferences.getActiveTrekId()
        )
        if (peerId != null) {
            cancelChatNotification(peerId, trekId)
            markConversationRead(peerId, trekId)
        }
    }

    /** Persists the last-seen point so unread badges survive app restarts. */
    fun markConversationRead(peerId: String, trekId: String? = null) {
        val key = chatConversationKey(peerId, trekId)
        if (key.endsWith("|")) return
        val now = System.currentTimeMillis()
        conversationReadRepository.markRead(key, now)
        _conversationReads.value = _conversationReads.value + (key to now)
    }

    private fun isViewingChatWith(senderId: String, trekId: String): Boolean {
        val active = activeChatPeerId ?: return false
        if (normalizeTrekScope(activeChatTrekId) != normalizeTrekScope(trekId)) return false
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
            normalizeTrekScope(activeChatTrekId) == normalizeTrekScope(msg.trekId) &&
            PeerIdentity.normalize(activeChatPeerId ?: "") ==
            PeerIdentity.normalize(Message.BROADCAST_DESTINATION)
        if (viewingBroadcast || isViewingChatWith(msg.senderId, msg.trekId)) return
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
            val chatScope = normalizeTrekScope(msg.trekId)
            val openChat = android.app.PendingIntent.getActivity(
                app,
                ("chat|$chatScope|" + msg.senderId.trim()).hashCode(),
                android.content.Intent(app, com.example.mini_project.MainActivity::class.java)
                    .setAction("com.example.mini_project.CHAT_OPEN")
                    .addFlags(android.content.Intent.FLAG_ACTIVITY_SINGLE_TOP or android.content.Intent.FLAG_ACTIVITY_CLEAR_TOP)
                    .putExtra(EXTRA_SOS_ACTION, SOS_ACTION_CHAT_OPEN)
                    .putExtra(EXTRA_CHAT_PEER_ID, msg.senderId.trim())
                    .putExtra(EXTRA_SOS_TREK_ID, chatScope),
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
                    .notify(chatNotificationId(msg.senderId, msg.trekId), notification)
            }
        } catch (e: Exception) {
            android.util.Log.w("MainViewModel", "[CHAT] notify failed: ${e.message}")
        }
    }

    fun cancelChatNotification(peerId: String, trekId: String? = null) {
        try {
            androidx.core.app.NotificationManagerCompat.from(getApplication())
                .cancel(chatNotificationId(peerId, trekId))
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
    fun handleSosNotificationAction(
        action: String?,
        alertId: String?,
        senderId: String?,
        trekId: String? = null
    ) {
        val chatScope = normalizeTrekScope(trekId ?: userPreferences.getActiveTrekId())
        if (action == "TREK_DASHBOARD") {
            _sosNavEvent.tryEmit("trek_dashboard")
            return
        }
        if (action == SOS_ACTION_CHAT_OPEN) {
            // senderId carries the chat peer for CHAT_OPEN intents.
            if (!senderId.isNullOrBlank()) {
                cancelChatNotification(senderId, chatScope)
                _sosNavEvent.tryEmit("chat/$chatScope/${senderId.trim()}")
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
                    sendTextMessage(
                        senderId.trim(),
                        "I'm coming to help — stay where you are!",
                        chatScope
                    )
                    _sosNavEvent.tryEmit("chat/$chatScope/${senderId.trim()}")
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
                        .putExtra(EXTRA_SOS_TREK_ID, normalizeTrekScope(alert.trekId))
                    return android.app.PendingIntent.getActivity(
                        app, requestCode, i,
                        android.app.PendingIntent.FLAG_UPDATE_CURRENT or mutFlag
                    )
                }
                val activeTrek = userPreferences.getActiveTrekId()
                val isEscalated = alert.trekId == Message.GENERAL_TREK_ID ||
                    (!activeTrek.isNullOrBlank() && !alert.trekId.equals(activeTrek, ignoreCase = true))
                val title = if (isEscalated) {
                    "⚠️ ESCALATED EMERGENCY from $senderLabel"
                } else {
                    "🚨 TREK SOS from $senderLabel"
                }
                val bodyText = if (isEscalated && alert.trekId != Message.GENERAL_TREK_ID) {
                    "[Origin: ${alert.trekId}] ${alert.messageText}"
                } else {
                    alert.messageText
                }
                val notification = androidx.core.app.NotificationCompat.Builder(app, channelId)
                    .setSmallIcon(com.example.mini_project.R.mipmap.ic_launcher)
                    .setContentTitle(title)
                    .setContentText(bodyText)
                    .setStyle(androidx.core.app.NotificationCompat.BigTextStyle().bigText(bodyText))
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
        locationTracker.stop()
        packetScheduler.stop()
        sosManager.clear()
        storeAndForwardEngine.stop()
        classicImageTransport.stop()
        bleManager.cleanup()
        peerManager.destroy()
    }
}
