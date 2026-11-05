package com.example.mini_project.data.database.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.example.mini_project.domain.model.ConnectionState
import com.example.mini_project.domain.model.Message
import com.example.mini_project.domain.model.MessageStatus
import com.example.mini_project.domain.model.MessageType
import com.example.mini_project.domain.model.PacketPriority
import com.example.mini_project.domain.model.Peer
import com.example.mini_project.domain.model.Route
import com.example.mini_project.domain.model.Trek

@Entity(
    tableName = "treks",
    indices = [Index(value = ["trekId"], unique = true)]
)
data class TrekEntity(
    @PrimaryKey val trekId: String,
    val trekName: String,
    val creatorId: String,
    val createdAt: Long,
    val status: String,
    val passkey: String?,
    val description: String = "",
    val privacyMode: String = "INVITE_ONLY",
    val ownerId: String = creatorId,
    val archived: Boolean = false
) {
    fun toDomain(): Trek = Trek(
        trekId = trekId,
        trekName = trekName,
        creatorId = creatorId,
        createdAt = createdAt,
        status = status,
        passkey = passkey,
        description = description,
        privacyMode = try {
            com.example.mini_project.domain.model.TrekPrivacy.valueOf(privacyMode)
        } catch (e: Exception) {
            com.example.mini_project.domain.model.TrekPrivacy.INVITE_ONLY
        },
        ownerId = ownerId,
        archived = archived
    )

    companion object {
        fun fromDomain(trek: Trek): TrekEntity = TrekEntity(
            trekId = trek.trekId,
            trekName = trek.trekName,
            creatorId = trek.creatorId,
            createdAt = trek.createdAt,
            status = trek.status,
            passkey = trek.passkey,
            description = trek.description,
            privacyMode = trek.privacyMode.name,
            ownerId = trek.ownerId,
            archived = trek.archived
        )
    }
}

@Entity(
    tableName = "peers",
    indices = [
        Index(value = ["peerId"], unique = true),
        Index(value = ["trekId"]),
        Index(value = ["lastSeen"])
    ]
)
data class PeerEntity(
    @PrimaryKey val peerId: String,
    val displayName: String,
    val trekId: String?,
    val connectionState: String,
    val lastSeen: Long,
    val rssi: Int,
    val batteryLevel: Int?,
    val bluetoothAddress: String?
) {
    fun toDomain(): Peer = Peer(
        peerId = peerId,
        displayName = displayName,
        trekId = trekId,
        connectionState = try { ConnectionState.valueOf(connectionState) } catch (e: Exception) { ConnectionState.DISCONNECTED },
        lastSeen = lastSeen,
        rssi = rssi,
        batteryLevel = batteryLevel,
        bluetoothAddress = bluetoothAddress
    )

    companion object {
        fun fromDomain(peer: Peer): PeerEntity = PeerEntity(
            peerId = peer.peerId,
            displayName = peer.displayName,
            trekId = peer.trekId,
            connectionState = peer.connectionState.name,
            lastSeen = peer.lastSeen,
            rssi = peer.rssi,
            batteryLevel = peer.batteryLevel,
            bluetoothAddress = peer.bluetoothAddress
        )
    }
}

@Entity(
    tableName = "messages",
    indices = [
        Index(value = ["messageId"], unique = true),
        Index(value = ["trekId"]),
        Index(value = ["destinationId"]),
        Index(value = ["status"]),
        Index(value = ["priority"]),
        Index(value = ["createdAt"])
    ]
)
data class MessageEntity(
    @PrimaryKey val messageId: String,
    val senderId: String,
    val senderName: String,
    val destinationId: String,
    val trekId: String,
    val type: String,
    val payload: String,
    val priority: Int,
    val ttl: Int,
    val createdAt: Long,
    val status: String,
    val retryCount: Int,
    val hopCount: Int,
    val isOutgoing: Boolean
) {
    fun toDomain(): Message = Message(
        messageId = messageId,
        senderId = senderId,
        senderName = senderName,
        destinationId = destinationId,
        trekId = trekId,
        type = try { MessageType.valueOf(type) } catch (e: Exception) { MessageType.TEXT },
        payload = payload,
        priority = PacketPriority.fromLevel(priority),
        ttl = ttl,
        createdAt = createdAt,
        status = try { MessageStatus.valueOf(status) } catch (e: Exception) { MessageStatus.QUEUED },
        retryCount = retryCount,
        hopCount = hopCount,
        isOutgoing = isOutgoing
    )

    companion object {
        fun fromDomain(msg: Message): MessageEntity = MessageEntity(
            messageId = msg.messageId,
            senderId = msg.senderId,
            senderName = msg.senderName,
            destinationId = msg.destinationId,
            trekId = msg.trekId,
            type = msg.type.name,
            payload = msg.payload,
            priority = msg.priority.level,
            ttl = msg.ttl,
            createdAt = msg.createdAt,
            status = msg.status.name,
            retryCount = msg.retryCount,
            hopCount = msg.hopCount,
            isOutgoing = msg.isOutgoing
        )
    }
}

@Entity(
    tableName = "routes",
    indices = [
        Index(value = ["source", "destination"], unique = true),
        Index(value = ["expiresAt"])
    ]
)
data class RouteEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val source: String,
    val destination: String,
    val pathJson: String, // Comma-delimited peer IDs: "A,B,C,D"
    val hopCount: Int,
    val createdAt: Long,
    val expiresAt: Long,
    val isValid: Boolean
) {
    fun toDomain(): Route = Route(
        source = source,
        destination = destination,
        path = try {
            pathJson.split(",").map { it.trim() }.filter { it.isNotEmpty() }
                .ifEmpty { listOf(source, destination) }
        } catch (e: Exception) {
            listOf(source, destination)
        },
        hopCount = if (hopCount > 0) hopCount else 1,
        createdAt = createdAt,
        expiresAt = expiresAt,
        isValid = isValid
    )

    companion object {
        fun fromDomain(route: Route): RouteEntity = RouteEntity(
            source = route.source,
            destination = route.destination,
            pathJson = route.path.joinToString(","),
            hopCount = route.hopCount,
            createdAt = route.createdAt,
            expiresAt = route.expiresAt,
            isValid = route.isValid
        )
    }
}

@Entity(
    tableName = "image_transfers",
    indices = [
        Index(value = ["transferId"], unique = true),
        Index(value = ["messageId"]),
        Index(value = ["trekId"]),
        Index(value = ["status"])
    ]
)
data class ImageTransferEntity(
    @PrimaryKey val transferId: String,
    val messageId: String,
    val senderId: String,
    val receiverId: String,
    val trekId: String,
    val totalChunks: Int,
    val receivedChunks: Int,
    val checksum: String,
    val status: String,
    val filePath: String?,
    val mimeType: String,
    val totalBytes: Long,
    val createdAt: Long
)

@Entity(
    tableName = "image_chunks",
    indices = [
        Index(value = ["chunkId"], unique = true),
        Index(value = ["transferId", "sequenceNumber"], unique = true)
    ],
    foreignKeys = [
        ForeignKey(
            entity = ImageTransferEntity::class,
            parentColumns = ["transferId"],
            childColumns = ["transferId"],
            onDelete = ForeignKey.CASCADE
        )
    ]
)
data class ImageChunkEntity(
    @PrimaryKey val chunkId: String,
    val transferId: String,
    val sequenceNumber: Int,
    val totalChunks: Int,
    val payload: ByteArray,
    val checksum: Long,
    val status: String
)

@Entity(
    tableName = "acknowledgements",
    indices = [
        Index(value = ["messageId"]),
        Index(value = ["senderId"]),
        Index(value = ["timestamp"])
    ]
)
data class AcknowledgementEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val messageId: String,
    val senderId: String,
    val receiverId: String,
    val isEndToEnd: Boolean,
    val status: String,
    val timestamp: Long
)

@Entity(
    tableName = "sos_incidents",
    indices = [
        Index(value = ["trekId"]),
        Index(value = ["senderId"]),
        Index(value = ["status"]),
        Index(value = ["escalationDeadline"])
    ]
)
data class SosIncidentEntity(
    @PrimaryKey val sosId: String,
    val trekId: String,
    val senderId: String,
    val senderName: String,
    val createdAt: Long,
    val latitude: Double?,
    val longitude: Double?,
    val locationAccuracyMeters: Float?,
    val locationAgeMs: Long?,
    val message: String,
    val status: String,
    val escalationDeadline: Long,
    val updatedAt: Long,
    val origin: Boolean,
    val escalationBroadcastAt: Long?
) {
    fun toDomain(): com.example.mini_project.domain.model.SosIncident =
        com.example.mini_project.domain.model.SosIncident(
            sosId = sosId,
            trekId = trekId,
            senderId = senderId,
            senderName = senderName,
            createdAt = createdAt,
            latitude = latitude,
            longitude = longitude,
            locationAccuracyMeters = locationAccuracyMeters,
            locationAgeMs = locationAgeMs,
            message = message,
            status = try {
                com.example.mini_project.domain.model.SosStatus.valueOf(status)
            } catch (e: Exception) {
                com.example.mini_project.domain.model.SosStatus.ACTIVE
            },
            escalationDeadline = escalationDeadline,
            updatedAt = updatedAt,
            origin = origin,
            escalationBroadcastAt = escalationBroadcastAt
        )

    companion object {
        fun fromDomain(incident: com.example.mini_project.domain.model.SosIncident): SosIncidentEntity =
            SosIncidentEntity(
                sosId = incident.sosId,
                trekId = incident.trekId,
                senderId = incident.senderId,
                senderName = incident.senderName,
                createdAt = incident.createdAt,
                latitude = incident.latitude,
                longitude = incident.longitude,
                locationAccuracyMeters = incident.locationAccuracyMeters,
                locationAgeMs = incident.locationAgeMs,
                message = incident.message,
                status = incident.status.name,
                escalationDeadline = incident.escalationDeadline,
                updatedAt = incident.updatedAt,
                origin = incident.origin,
                escalationBroadcastAt = incident.escalationBroadcastAt
            )
    }
}

@Entity(
    tableName = "sos_acknowledgements",
    indices = [
        Index(value = ["sosId"]),
        Index(value = ["responderId"]),
        Index(value = ["sosId", "responderId", "type"], unique = true)
    ]
)
data class SosAckEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val sosId: String,
    val responderId: String,
    val responderName: String,
    val type: String,
    val message: String,
    val timestamp: Long
) {
    fun toDomain(): com.example.mini_project.domain.model.SosAcknowledgement =
        com.example.mini_project.domain.model.SosAcknowledgement(
            id = id,
            sosId = sosId,
            responderId = responderId,
            responderName = responderName,
            type = try {
                com.example.mini_project.domain.model.SosAckType.valueOf(type)
            } catch (e: Exception) {
                com.example.mini_project.domain.model.SosAckType.ACKNOWLEDGED
            },
            message = message,
            timestamp = timestamp
        )

    companion object {
        fun fromDomain(ack: com.example.mini_project.domain.model.SosAcknowledgement): SosAckEntity =
            SosAckEntity(
                id = ack.id,
                sosId = ack.sosId,
                responderId = ack.responderId,
                responderName = ack.responderName,
                type = ack.type.name,
                message = ack.message,
                timestamp = ack.timestamp
            )
    }
}

@Entity(
    tableName = "member_events",
    indices = [
        Index(value = ["trekId"]),
        Index(value = ["actorId"]),
        Index(value = ["type"]),
        Index(value = ["timestamp"])
    ]
)
data class MemberEventEntity(
    @PrimaryKey val eventId: String,
    val trekId: String,
    val actorId: String,
    val actorName: String,
    val type: String,
    val timestamp: Long,
    val lastSeen: Long?,
    val latitude: Double?,
    val longitude: Double?,
    val resolved: Boolean
) {
    fun toDomain(): com.example.mini_project.domain.model.MemberEvent =
        com.example.mini_project.domain.model.MemberEvent(
            eventId = eventId,
            trekId = trekId,
            actorId = actorId,
            actorName = actorName,
            type = try {
                com.example.mini_project.domain.model.MemberEventType.valueOf(type)
            } catch (e: Exception) {
                com.example.mini_project.domain.model.MemberEventType.DISCONNECTED
            },
            timestamp = timestamp,
            lastSeen = lastSeen,
            latitude = latitude,
            longitude = longitude,
            resolved = resolved
        )

    companion object {
        fun fromDomain(event: com.example.mini_project.domain.model.MemberEvent): MemberEventEntity =
            MemberEventEntity(
                eventId = event.eventId,
                trekId = event.trekId,
                actorId = event.actorId,
                actorName = event.actorName,
                type = event.type.name,
                timestamp = event.timestamp,
                lastSeen = event.lastSeen,
                latitude = event.latitude,
                longitude = event.longitude,
                resolved = event.resolved
            )
    }
}

data class CheckpointEntity(
    val checkpointId: String,
    val trekId: String,
    val sequenceNumber: Int,
    val name: String,
    val latitude: Double,
    val longitude: Double,
    val altitude: Double,
    val radiusMeters: Float,
    val creatorId: String,
    val creatorName: String,
    val createdAt: Long
) {
    fun toDomain(): com.example.mini_project.domain.model.TrekCheckpoint =
        com.example.mini_project.domain.model.TrekCheckpoint(
            checkpointId = checkpointId,
            trekId = trekId,
            sequenceNumber = sequenceNumber,
            name = name,
            latitude = latitude,
            longitude = longitude,
            altitude = altitude,
            radiusMeters = radiusMeters,
            creatorId = creatorId,
            creatorName = creatorName,
            createdAt = createdAt
        )

    companion object {
        fun fromDomain(cp: com.example.mini_project.domain.model.TrekCheckpoint): CheckpointEntity =
            CheckpointEntity(
                checkpointId = cp.checkpointId,
                trekId = cp.trekId,
                sequenceNumber = cp.sequenceNumber,
                name = cp.name,
                latitude = cp.latitude,
                longitude = cp.longitude,
                altitude = cp.altitude,
                radiusMeters = cp.radiusMeters,
                creatorId = cp.creatorId,
                creatorName = cp.creatorName,
                createdAt = cp.createdAt
            )
    }
}

data class CheckpointCheckInEntity(
    val checkpointId: String,
    val trekId: String,
    val hikerId: String,
    val hikerName: String,
    val checkedInAt: Long
) {
    fun toDomain(): com.example.mini_project.domain.model.CheckpointCheckIn =
        com.example.mini_project.domain.model.CheckpointCheckIn(
            checkpointId = checkpointId,
            trekId = trekId,
            hikerId = hikerId,
            hikerName = hikerName,
            checkedInAt = checkedInAt
        )

    companion object {
        fun fromDomain(ci: com.example.mini_project.domain.model.CheckpointCheckIn): CheckpointCheckInEntity =
            CheckpointCheckInEntity(
                checkpointId = ci.checkpointId,
                trekId = ci.trekId,
                hikerId = ci.hikerId,
                hikerName = ci.hikerName,
                checkedInAt = ci.checkedInAt
            )
    }
}
