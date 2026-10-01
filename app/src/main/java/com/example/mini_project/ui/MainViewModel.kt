package com.example.mini_project.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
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
import com.example.mini_project.ui.screens.permissions.PermissionUtils
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.UUID

class MainViewModel(application: Application) : AndroidViewModel(application) {

    val userPreferences = UserPreferences(application)

    private val _permissionsGranted = MutableStateFlow(
        PermissionUtils.hasAllRequiredPermissions(application)
    )
    val permissionsGranted: StateFlow<Boolean> = _permissionsGranted.asStateFlow()

    private val _peers = MutableStateFlow<List<Peer>>(emptyList())
    val peers: StateFlow<List<Peer>> = _peers.asStateFlow()

    private val _messages = MutableStateFlow<List<Message>>(emptyList())
    val messages: StateFlow<List<Message>> = _messages.asStateFlow()

    private val _transfers = MutableStateFlow<List<ImageTransfer>>(emptyList())
    val transfers: StateFlow<List<ImageTransfer>> = _transfers.asStateFlow()

    private val _routes = MutableStateFlow<List<Route>>(emptyList())
    val routes: StateFlow<List<Route>> = _routes.asStateFlow()

    // Dynamic network graph adjacency list: NodeId -> Set of direct neighbor NodeIds
    private val _adjacencyList = MutableStateFlow<Map<String, Set<String>>>(emptyMap())
    val adjacencyList: StateFlow<Map<String, Set<String>>> = _adjacencyList.asStateFlow()

    // Radio status
    private val _isAdvertising = MutableStateFlow(false)
    val isAdvertising: StateFlow<Boolean> = _isAdvertising.asStateFlow()

    private val _isScanning = MutableStateFlow(false)
    val isScanning: StateFlow<Boolean> = _isScanning.asStateFlow()

    private val _activeConnectionsCount = MutableStateFlow(0)
    val activeConnectionsCount: StateFlow<Int> = _activeConnectionsCount.asStateFlow()

    // Emergency SOS active state
    val activeSosList: StateFlow<List<Message>> = _messages.combine(_peers) { msgList, _ ->
        msgList.filter { it.isSos }
    }.stateIn(viewModelScope, SharingStarted.Lazily, emptyList())

    init {
        refreshPermissions()
    }

    fun refreshPermissions() {
        _permissionsGranted.value = PermissionUtils.hasAllRequiredPermissions(getApplication())
    }

    fun setDisplayName(name: String) {
        userPreferences.setDisplayName(name)
    }

    fun createTrek(name: String, passkey: String?) {
        val trekId = "TRK-${UUID.randomUUID().toString().replace("-", "").take(6).uppercase()}"
        userPreferences.setActiveTrek(trekId, name)
    }

    fun joinTrek(trekId: String, trekName: String, passkey: String?) {
        userPreferences.setActiveTrek(trekId, trekName)
    }

    fun leaveTrek() {
        userPreferences.clearActiveTrek()
        _peers.value = emptyList()
        _routes.value = emptyList()
        _adjacencyList.value = emptyMap()
    }

    fun triggerSos(alertText: String) {
        val activeTrekId = userPreferences.getActiveTrekId() ?: "DEFAULT_TREK"
        val localNodeId = userPreferences.getNodeId()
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
        _messages.value = _messages.value + sos
    }

    fun cancelSos() {
        userPreferences.setSosActive(false)
    }

    fun sendTextMessage(destinationId: String, content: String) {
        if (content.isBlank()) return
        val activeTrekId = userPreferences.getActiveTrekId() ?: return
        val localNodeId = userPreferences.getNodeId()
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
        _messages.value = _messages.value + msg
    }

    // Direct mutators for test and mesh layer integration
    fun updatePeers(newPeers: List<Peer>) {
        _peers.value = newPeers
    }

    fun updateAdjacency(graph: Map<String, Set<String>>) {
        _adjacencyList.value = graph
    }

    fun updateRoutes(newRoutes: List<Route>) {
        _routes.value = newRoutes
    }

    fun updateRadioState(advertising: Boolean, scanning: Boolean, connections: Int) {
        _isAdvertising.value = advertising
        _isScanning.value = scanning
        _activeConnectionsCount.value = connections
    }
}
