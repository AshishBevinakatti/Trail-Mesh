package com.example.mini_project.data.repository

import com.example.mini_project.data.database.TrailMeshDatabase
import com.example.mini_project.data.database.entity.AcknowledgementEntity
import com.example.mini_project.data.database.entity.MessageEntity
import com.example.mini_project.data.database.entity.PeerEntity
import com.example.mini_project.data.database.entity.RouteEntity
import com.example.mini_project.data.database.entity.TrekEntity
import com.example.mini_project.domain.model.Acknowledgement
import com.example.mini_project.domain.model.ConnectionState
import com.example.mini_project.domain.model.Message
import com.example.mini_project.domain.model.MessageStatus
import com.example.mini_project.domain.model.Peer
import com.example.mini_project.domain.model.Route
import com.example.mini_project.domain.model.Trek

class TrekRepository(private val database: TrailMeshDatabase) {
    fun saveTrek(trek: Trek) {
        database.trekDao.insertOrUpdate(TrekEntity.fromDomain(trek))
    }

    fun getTrek(trekId: String): Trek? {
        return database.trekDao.getTrekById(trekId)?.toDomain()
    }

    fun getAllTreks(): List<Trek> {
        return database.trekDao.getAllTreks().map { it.toDomain() }
    }
}

class PeerRepository(private val database: TrailMeshDatabase) {
    fun savePeer(peer: Peer) {
        database.peerDao.insertOrUpdate(PeerEntity.fromDomain(peer))
    }

    fun getPeer(peerId: String): Peer? {
        return database.peerDao.getPeerById(peerId)?.toDomain()
    }

    fun getAllPeers(): List<Peer> {
        return database.peerDao.getAllPeers().map { it.toDomain() }
    }

    fun updateConnectionState(peerId: String, state: ConnectionState) {
        database.peerDao.updateConnectionState(peerId, state.name)
    }

    fun updateLastSeen(peerId: String, lastSeen: Long, rssi: Int) {
        database.peerDao.updateLastSeen(peerId, lastSeen, rssi)
    }

    fun deletePeer(peerId: String) {
        database.peerDao.deletePeer(peerId)
    }
}

open class MessageRepository(private val database: TrailMeshDatabase? = null) {
    open fun saveMessage(message: Message) {
        database?.messageDao?.insertOrUpdate(MessageEntity.fromDomain(message))
    }

    open fun getMessage(messageId: String): Message? {
        return database?.messageDao?.getMessageById(messageId)?.toDomain()
    }

    open fun getAllMessages(): List<Message> {
        return database?.messageDao?.getAllMessages()?.map { it.toDomain() } ?: emptyList()
    }

    open fun getConversation(peerId: String, localNodeId: String): List<Message> {
        return database?.messageDao?.getMessagesForConversation(peerId, localNodeId)?.map { it.toDomain() } ?: emptyList()
    }

    open fun getQueuedMessages(): List<Message> {
        return database?.messageDao?.getQueuedMessages()?.map { it.toDomain() } ?: emptyList()
    }

    open fun getPendingRetryMessages(maxRetries: Int = Message.MAX_RETRIES): List<Message> {
        return database?.messageDao?.getPendingRetryMessages(maxRetries)?.map { it.toDomain() } ?: emptyList()
    }

    open fun updateMessageStatus(messageId: String, status: MessageStatus, retryIncrement: Boolean = false) {
        database?.messageDao?.updateMessageStatus(messageId, status.name, retryIncrement)
    }

    /** Manual resend: back to QUEUED with a fresh retry budget, keeping position. */
    open fun resetMessageForRetry(messageId: String): Message? {
        val current = getMessage(messageId) ?: return null
        if (!current.isOutgoing) return null
        database?.messageDao?.resetMessageForRetry(messageId)
        return current.copy(status = MessageStatus.QUEUED, retryCount = 0)
    }

    open fun recordHopAck(messageId: String, relayId: String, receiverId: String) {
        database?.withTransaction {
            database.acknowledgementDao.insert(
                AcknowledgementEntity(
                    messageId = messageId,
                    senderId = relayId,
                    receiverId = receiverId,
                    isEndToEnd = false,
                    status = MessageStatus.FORWARDED.name,
                    timestamp = System.currentTimeMillis()
                )
            )
            database.messageDao.updateMessageStatus(messageId, MessageStatus.FORWARDED.name)
        }
    }

    open fun recordDeliveryAck(messageId: String, destinationId: String, receiverId: String) {
        database?.withTransaction {
            database.acknowledgementDao.insert(
                AcknowledgementEntity(
                    messageId = messageId,
                    senderId = destinationId,
                    receiverId = receiverId,
                    isEndToEnd = true,
                    status = MessageStatus.DELIVERED.name,
                    timestamp = System.currentTimeMillis()
                )
            )
            database.messageDao.updateMessageStatus(messageId, MessageStatus.DELIVERED.name)
        }
    }
}


open class RouteRepository(private val database: TrailMeshDatabase? = null) {
    open fun saveRoute(route: Route) {
        database?.routeDao?.insertOrUpdate(RouteEntity.fromDomain(route))
    }

    open fun getRoute(source: String, destination: String): Route? {
        return database?.routeDao?.getRoute(source, destination)?.toDomain()
    }

    open fun getAllValidRoutes(): List<Route> {
        return database?.routeDao?.getAllValidRoutes(System.currentTimeMillis())?.map { it.toDomain() } ?: emptyList()
    }

    open fun invalidateRoute(source: String, destination: String) {
        database?.routeDao?.invalidateRoute(source, destination)
    }

    open fun invalidateRoutesThrough(nodeId: String) {
        database?.routeDao?.invalidateAllRoutesThroughNode(nodeId)
    }
}

