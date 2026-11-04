package com.example.mini_project.data.database.dao

import com.example.mini_project.data.database.entity.AcknowledgementEntity
import com.example.mini_project.data.database.entity.ImageChunkEntity
import com.example.mini_project.data.database.entity.ImageTransferEntity
import com.example.mini_project.data.database.entity.MemberEventEntity
import com.example.mini_project.data.database.entity.MessageEntity
import com.example.mini_project.data.database.entity.PeerEntity
import com.example.mini_project.data.database.entity.RouteEntity
import com.example.mini_project.data.database.entity.SosAckEntity
import com.example.mini_project.data.database.entity.SosIncidentEntity
import com.example.mini_project.data.database.entity.TrekEntity

interface TrekDao {
    fun insertOrUpdate(trek: TrekEntity)
    fun getTrekById(trekId: String): TrekEntity?
    fun getAllTreks(): List<TrekEntity>
    fun deleteTrek(trekId: String)
}

interface PeerDao {
    fun insertOrUpdate(peer: PeerEntity)
    fun getPeerById(peerId: String): PeerEntity?
    fun getAllPeers(): List<PeerEntity>
    fun getPeersByTrek(trekId: String): List<PeerEntity>
    fun updateConnectionState(peerId: String, state: String)
    fun updateLastSeen(peerId: String, lastSeen: Long, rssi: Int)
    fun deletePeer(peerId: String)
    fun deleteAllPeers()
}

interface MessageDao {
    fun insertOrUpdate(message: MessageEntity)
    fun getMessageById(messageId: String): MessageEntity?
    fun getAllMessages(): List<MessageEntity>
    /** Legacy unscoped lookup retained for compatibility/tests. */
    fun getMessagesForConversation(peerId: String, localNodeId: String): List<MessageEntity>
    /** Trek-scoped conversation lookup. General chat maps blank/DEFAULT. */
    fun getMessagesForTrekConversation(trekId: String, peerId: String, localNodeId: String): List<MessageEntity>
    fun getQueuedMessages(): List<MessageEntity>
    fun getPendingRetryMessages(maxRetries: Int): List<MessageEntity>
    fun updateMessageStatus(messageId: String, status: String, retryIncrement: Boolean = false)
    fun resetMessageForRetry(messageId: String)
    fun deleteMessage(messageId: String)
}

interface ConversationReadDao {
    fun getLastReadAt(conversationId: String): Long?
    fun getAllReads(): Map<String, Long>
    fun markRead(conversationId: String, timestamp: Long)
}

interface RouteDao {
    fun insertOrUpdate(route: RouteEntity)
    fun getRoute(source: String, destination: String): RouteEntity?
    fun getAllValidRoutes(currentTime: Long): List<RouteEntity>
    fun invalidateRoute(source: String, destination: String)
    fun invalidateAllRoutesThroughNode(nodeId: String)
    fun deleteExpiredRoutes(currentTime: Long)
}

interface ImageTransferDao {
    fun insertTransfer(transfer: ImageTransferEntity)
    fun updateTransferStatus(transferId: String, status: String, receivedChunks: Int)
    fun getTransferById(transferId: String): ImageTransferEntity?
    fun getAllTransfers(): List<ImageTransferEntity>

    fun insertChunk(chunk: ImageChunkEntity)
    fun getChunksForTransfer(transferId: String): List<ImageChunkEntity>
    fun getReceivedChunkIndices(transferId: String): List<Int>
    fun deleteChunks(transferId: String)
}

interface AcknowledgementDao {
    fun insert(ack: AcknowledgementEntity)
    fun getAcksForMessage(messageId: String): List<AcknowledgementEntity>
}

interface SosIncidentDao {
    fun insertOrUpdate(incident: SosIncidentEntity)
    fun getIncident(sosId: String): SosIncidentEntity?
    fun getAllIncidents(): List<SosIncidentEntity>
    fun getOpenIncidents(): List<SosIncidentEntity>
    fun getIncidentsForTrek(trekId: String): List<SosIncidentEntity>

    fun insertAck(ack: SosAckEntity): Boolean
    fun getAcks(sosId: String): List<SosAckEntity>
    fun getExplicitAckCount(sosId: String): Int
}

interface MemberEventDao {
    /** Returns false when an event with the same deterministic ID exists. */
    fun insert(event: MemberEventEntity): Boolean
    fun getEvent(eventId: String): MemberEventEntity?
    fun getAllEvents(): List<MemberEventEntity>
    fun getEventsForTrek(trekId: String): List<MemberEventEntity>
    fun getOpenDisconnectEvent(trekId: String, actorId: String): MemberEventEntity?
    fun resolveDisconnectEvents(trekId: String, actorId: String, timestamp: Long)
}

interface CheckpointDao {
    fun insertOrUpdateCheckpoint(checkpoint: com.example.mini_project.data.database.entity.CheckpointEntity)
    fun getCheckpointsForTrek(trekId: String): List<com.example.mini_project.data.database.entity.CheckpointEntity>
    fun getCheckpointById(checkpointId: String): com.example.mini_project.data.database.entity.CheckpointEntity?
    fun deleteCheckpoint(checkpointId: String)
    fun deleteCheckpointsForTrek(trekId: String)
    fun deleteAllCheckpoints()
    fun migrateCheckpointsToTrek(oldTrekId: String, newTrekId: String)

    fun insertCheckIn(checkIn: com.example.mini_project.data.database.entity.CheckpointCheckInEntity): Boolean
    fun getCheckInsForCheckpoint(checkpointId: String): List<com.example.mini_project.data.database.entity.CheckpointCheckInEntity>
    fun getCheckInsForTrek(trekId: String): List<com.example.mini_project.data.database.entity.CheckpointCheckInEntity>
    fun hasHikerCheckedIn(checkpointId: String, hikerId: String): Boolean
}
