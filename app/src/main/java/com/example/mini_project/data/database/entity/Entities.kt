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
    val passkey: String?
) {
    fun toDomain(): Trek = Trek(
        trekId = trekId,
        trekName = trekName,
        creatorId = creatorId,
        createdAt = createdAt,
        status = status,
        passkey = passkey
    )

    companion object {
        fun fromDomain(trek: Trek): TrekEntity = TrekEntity(
            trekId = trek.trekId,
            trekName = trek.trekName,
            creatorId = trek.creatorId,
            createdAt = trek.createdAt,
            status = trek.status,
            passkey = trek.passkey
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
        path = pathJson.split(",").map { it.trim() }.filter { it.isNotEmpty() },
        hopCount = hopCount,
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
