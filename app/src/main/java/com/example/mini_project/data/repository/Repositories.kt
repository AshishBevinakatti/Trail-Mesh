package com.example.mini_project.data.repository

import com.example.mini_project.data.database.TrailMeshDatabase
import com.example.mini_project.data.database.entity.AcknowledgementEntity
import com.example.mini_project.data.database.entity.CheckpointCheckInEntity
import com.example.mini_project.data.database.entity.CheckpointEntity
import com.example.mini_project.data.database.entity.ImageTransferEntity
import com.example.mini_project.data.database.entity.MemberEventEntity
import com.example.mini_project.data.database.entity.MessageEntity
import com.example.mini_project.data.database.entity.PeerEntity
import com.example.mini_project.data.database.entity.RouteEntity
import com.example.mini_project.data.database.entity.SosAckEntity
import com.example.mini_project.data.database.entity.SosIncidentEntity
import com.example.mini_project.data.database.entity.TrekEntity
import com.example.mini_project.domain.model.Acknowledgement
import com.example.mini_project.domain.model.CheckpointCheckIn
import com.example.mini_project.domain.model.ConnectionState
import com.example.mini_project.domain.model.ImageTransfer
import com.example.mini_project.domain.model.MemberEvent
import com.example.mini_project.domain.model.Message
import com.example.mini_project.domain.model.MessageStatus
import com.example.mini_project.domain.model.Peer
import com.example.mini_project.domain.model.Route
import com.example.mini_project.domain.model.SosAcknowledgement
import com.example.mini_project.domain.model.SosIncident
import com.example.mini_project.domain.model.TransferStatus
import com.example.mini_project.domain.model.Trek
import com.example.mini_project.domain.model.TrekCheckpoint
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow

/** Emitted whenever a persisted message changes delivery state. */
data class MessageStatusUpdate(
    val messageId: String,
    val status: MessageStatus
)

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

    /** Active, non-archived treks, newest first. */
    fun getActiveTreks(): List<Trek> = getAllTreks().filter { it.isActive }

    /** Archived/left treks remain readable and can be reopened. */
    fun getArchivedTreks(): List<Trek> = getAllTreks().filter { !it.isActive }

    fun archiveTrek(trekId: String, status: String = "ARCHIVED"): Boolean {
        val current = getTrek(trekId) ?: return false
        saveTrek(current.copy(status = status, archived = true))
        return true
    }

    fun markLeft(trekId: String): Boolean = archiveTrek(trekId, status = "LEFT")

    fun reopenTrek(trekId: String): Trek? {
        val current = getTrek(trekId) ?: return null
        val reopened = current.copy(status = "ACTIVE", archived = false)
        saveTrek(reopened)
        return reopened
    }

    fun renameTrek(trekId: String, name: String): Trek? {
        val current = getTrek(trekId) ?: return null
        val updated = current.copy(trekName = name.trim())
        saveTrek(updated)
        return updated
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
    private val _statusUpdates = MutableSharedFlow<MessageStatusUpdate>(extraBufferCapacity = 64)
    val statusUpdates: SharedFlow<MessageStatusUpdate> = _statusUpdates.asSharedFlow()

    private fun publishStatus(messageId: String, status: MessageStatus) {
        _statusUpdates.tryEmit(MessageStatusUpdate(messageId, status))
    }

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

    /** Trek-scoped chat history. Blank/general maps to DEFAULT_TREK. */
    open fun getTrekConversation(
        trekId: String,
        peerId: String,
        localNodeId: String
    ): List<Message> {
        return database?.messageDao
            ?.getMessagesForTrekConversation(trekId, peerId, localNodeId)
            ?.map { it.toDomain() }
            ?: emptyList()
    }

    open fun getQueuedMessages(): List<Message> {
        return database?.messageDao?.getQueuedMessages()?.map { it.toDomain() } ?: emptyList()
    }

    open fun getPendingRetryMessages(maxRetries: Int = Message.MAX_RETRIES): List<Message> {
        return database?.messageDao?.getPendingRetryMessages(maxRetries)?.map { it.toDomain() } ?: emptyList()
    }

    open fun updateMessageStatus(messageId: String, status: MessageStatus, retryIncrement: Boolean = false) {
        database?.messageDao?.updateMessageStatus(messageId, status.name, retryIncrement)
        publishStatus(messageId, status)
    }

    /** Manual resend: back to QUEUED with a fresh retry budget, keeping position. */
    open fun resetMessageForRetry(messageId: String): Message? {
        val current = getMessage(messageId) ?: return null
        if (!current.isOutgoing) return null
        database?.messageDao?.resetMessageForRetry(messageId)
        publishStatus(messageId, MessageStatus.QUEUED)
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
        publishStatus(messageId, MessageStatus.FORWARDED)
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
        publishStatus(messageId, MessageStatus.DELIVERED)
    }
}


class ConversationReadRepository(private val database: TrailMeshDatabase) {
    fun getAllReads(): Map<String, Long> = database.conversationReadDao.getAllReads()

    fun getLastReadAt(conversationId: String): Long? =
        database.conversationReadDao.getLastReadAt(conversationId)

    fun markRead(conversationId: String, timestamp: Long = System.currentTimeMillis()) {
        database.conversationReadDao.markRead(conversationId, timestamp)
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

class ImageTransferRepository(private val database: TrailMeshDatabase? = null) {
    fun save(transfer: ImageTransfer) {
        database?.imageTransferDao?.insertTransfer(
            ImageTransferEntity(
                transferId = transfer.transferId,
                messageId = transfer.messageId,
                senderId = transfer.senderId,
                receiverId = transfer.receiverId,
                trekId = transfer.trekId,
                totalChunks = transfer.totalChunks,
                // Outgoing transfers track confirmed writes in sentChunks; the
                // entity only has one progress column, so persist the furthest
                // point reached and restore it for both directions.
                receivedChunks = maxOf(transfer.receivedChunks, transfer.sentChunks),
                checksum = transfer.checksum,
                status = transfer.status.name,
                filePath = transfer.filePath,
                mimeType = transfer.mimeType,
                totalBytes = transfer.totalBytes,
                createdAt = transfer.createdAt
            )
        )
    }

    fun get(transferId: String): ImageTransfer? =
        database?.imageTransferDao?.getTransferById(transferId)?.toDomain()

    fun getAll(): List<ImageTransfer> =
        database?.imageTransferDao?.getAllTransfers()?.map { it.toDomain() } ?: emptyList()

    private fun ImageTransferEntity.toDomain(): ImageTransfer = ImageTransfer(
        transferId = transferId,
        messageId = messageId,
        senderId = senderId,
        receiverId = receiverId,
        trekId = trekId,
        totalChunks = totalChunks,
        receivedChunks = receivedChunks,
        checksum = checksum,
        status = try { TransferStatus.valueOf(status) } catch (e: Exception) { TransferStatus.INITIATED },
        filePath = filePath,
        mimeType = mimeType,
        totalBytes = totalBytes,
        createdAt = createdAt
    )
}


class SosRepository(private val database: TrailMeshDatabase) {
    fun saveIncident(incident: SosIncident) {
        database.sosIncidentDao.insertOrUpdate(SosIncidentEntity.fromDomain(incident))
    }

    fun getIncident(sosId: String): SosIncident? =
        database.sosIncidentDao.getIncident(sosId)?.toDomain()

    fun getOpenIncidents(): List<SosIncident> =
        database.sosIncidentDao.getOpenIncidents().map { it.toDomain() }

    fun getIncidentsForTrek(trekId: String): List<SosIncident> =
        database.sosIncidentDao.getIncidentsForTrek(trekId).map { it.toDomain() }

    /** Returns false when this (sosId, responder, type) was already stored. */
    fun saveAcknowledgement(ack: SosAcknowledgement): Boolean =
        database.sosIncidentDao.insertAck(SosAckEntity.fromDomain(ack))

    fun getAcknowledgements(sosId: String): List<SosAcknowledgement> =
        database.sosIncidentDao.getAcks(sosId).map { it.toDomain() }

    fun getExplicitAckCount(sosId: String): Int =
        database.sosIncidentDao.getExplicitAckCount(sosId)
}

class MemberEventRepository(private val database: TrailMeshDatabase) {
    /** Deduplicated by deterministic eventId. */
    fun saveEvent(event: MemberEvent): Boolean =
        database.memberEventDao.insert(MemberEventEntity.fromDomain(event))

    fun getEvent(eventId: String): MemberEvent? =
        database.memberEventDao.getEvent(eventId)?.toDomain()

    fun getEventsForTrek(trekId: String): List<MemberEvent> =
        database.memberEventDao.getEventsForTrek(trekId).map { it.toDomain() }

    fun getAllEvents(): List<MemberEvent> =
        database.memberEventDao.getAllEvents().map { it.toDomain() }

    fun getOpenDisconnectEvent(trekId: String, actorId: String): MemberEvent? =
        database.memberEventDao.getOpenDisconnectEvent(trekId, actorId)?.toDomain()

    fun resolveDisconnectEvents(trekId: String, actorId: String, timestamp: Long) {
        database.memberEventDao.resolveDisconnectEvents(trekId, actorId, timestamp)
    }
}

class CheckpointRepository(private val database: TrailMeshDatabase) {

    fun saveCheckpoint(checkpoint: TrekCheckpoint) {
        database.checkpointDao.insertOrUpdateCheckpoint(CheckpointEntity.fromDomain(checkpoint))
    }

    fun getCheckpointsForTrek(trekId: String): List<TrekCheckpoint> =
        database.checkpointDao.getCheckpointsForTrek(trekId).map { it.toDomain() }

    fun getCheckpointById(checkpointId: String): TrekCheckpoint? =
        database.checkpointDao.getCheckpointById(checkpointId)?.toDomain()

    fun deleteCheckpoint(checkpointId: String) {
        database.checkpointDao.deleteCheckpoint(checkpointId)
    }

    fun deleteCheckpointsForTrek(trekId: String) {
        database.checkpointDao.deleteCheckpointsForTrek(trekId)
    }

    fun deleteAllCheckpoints() {
        database.checkpointDao.deleteAllCheckpoints()
    }

    fun migrateCheckpointsToTrek(oldTrekId: String, newTrekId: String) {
        database.checkpointDao.migrateCheckpointsToTrek(oldTrekId, newTrekId)
    }

    fun recordCheckIn(checkIn: CheckpointCheckIn): Boolean =
        database.checkpointDao.insertCheckIn(CheckpointCheckInEntity.fromDomain(checkIn))

    fun getCheckInsForCheckpoint(checkpointId: String): List<CheckpointCheckIn> =
        database.checkpointDao.getCheckInsForCheckpoint(checkpointId).map { it.toDomain() }

    fun getCheckInsForTrek(trekId: String): List<CheckpointCheckIn> =
        database.checkpointDao.getCheckInsForTrek(trekId).map { it.toDomain() }

    fun hasHikerCheckedIn(checkpointId: String, hikerId: String): Boolean =
        database.checkpointDao.hasHikerCheckedIn(checkpointId, hikerId)
}
