package com.example.mini_project.transfer.classic

import java.io.DataInputStream
import java.io.DataOutputStream
import java.security.MessageDigest
import java.util.UUID

/**
 * Pure wire protocol for direct Bluetooth Classic photo transfers.
 *
 * Keeping framing here (instead of inside the socket code) makes the format
 * unit-testable on the JVM. Both image frames and acknowledgements are
 * length-delimited by their fixed header fields; the JPEG payload length is
 * carried in the header.
 */
object ClassicImageProtocol {
    const val MAGIC = 0x544D494D // 'T','M','I','M'
    const val VERSION = 1
    const val TYPE_IMAGE = 1
    const val TYPE_ACK = 2

    const val MAX_IMAGE_BYTES = 5 * 1024 * 1024
    const val MAX_STRING_BYTES = 128
    const val SHA256_HEX_LENGTH = 64

    data class ImageHeader(
        val transferId: UUID,
        val senderId: String,
        val receiverId: String,
        val trekId: String,
        val totalBytes: Int,
        val checksum: String
    )

    data class Ack(
        val transferId: UUID,
        val success: Boolean
    )

    fun writeImageHeader(
        output: DataOutputStream,
        transferId: UUID,
        senderId: String,
        receiverId: String,
        trekId: String,
        totalBytes: Int,
        checksum: String
    ) {
        output.writeInt(MAGIC)
        output.writeByte(VERSION)
        output.writeByte(TYPE_IMAGE)
        output.writeLong(transferId.mostSignificantBits)
        output.writeLong(transferId.leastSignificantBits)
        output.writeInt(totalBytes)
        val hashBytes = checksum.toByteArray(Charsets.US_ASCII)
        output.writeByte(hashBytes.size)
        output.write(hashBytes)
        writeString(output, senderId)
        writeString(output, receiverId)
        writeString(output, trekId)
    }

    /**
     * Reads one image header. Returns null for a structurally valid stream that
     * advertises an unacceptable transfer; throws [java.io.EOFException] when
     * the peer disconnects mid-header.
     */
    fun readImageHeader(input: DataInputStream): ImageHeader? {
        if (input.readInt() != MAGIC) return null
        if (input.readUnsignedByte() != VERSION) return null
        if (input.readUnsignedByte() != TYPE_IMAGE) return null
        val transferId = UUID(input.readLong(), input.readLong())
        val totalBytes = input.readInt()
        if (totalBytes <= 0 || totalBytes > MAX_IMAGE_BYTES) return null
        val hashLength = input.readUnsignedByte()
        if (hashLength != SHA256_HEX_LENGTH) return null
        val hashBytes = ByteArray(hashLength)
        input.readFully(hashBytes)
        val checksum = String(hashBytes, Charsets.US_ASCII)
        val senderId = readString(input) ?: return null
        val receiverId = readString(input) ?: return null
        val trekId = readString(input) ?: return null
        return ImageHeader(
            transferId = transferId,
            senderId = senderId,
            receiverId = receiverId,
            trekId = trekId,
            totalBytes = totalBytes,
            checksum = checksum
        )
    }

    fun writeAck(output: DataOutputStream, transferId: UUID, success: Boolean) {
        output.writeInt(MAGIC)
        output.writeByte(VERSION)
        output.writeByte(TYPE_ACK)
        output.writeLong(transferId.mostSignificantBits)
        output.writeLong(transferId.leastSignificantBits)
        output.writeByte(if (success) 0 else 1)
    }

    fun readAck(input: DataInputStream): Ack? {
        if (input.readInt() != MAGIC) return null
        if (input.readUnsignedByte() != VERSION) return null
        if (input.readUnsignedByte() != TYPE_ACK) return null
        val transferId = UUID(input.readLong(), input.readLong())
        val status = input.readUnsignedByte()
        return Ack(transferId = transferId, success = status == 0)
    }

    fun sha256Hex(data: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(data)
        return digest.joinToString("") { "%02x".format(it) }
    }

    fun verifyChecksum(data: ByteArray, expectedChecksum: String): Boolean =
        sha256Hex(data).equals(expectedChecksum.trim(), ignoreCase = true)

    private fun writeString(output: DataOutputStream, value: String) {
        val bytes = value.toByteArray(Charsets.UTF_8)
        val length = bytes.size.coerceAtMost(MAX_STRING_BYTES)
        output.writeByte(length)
        output.write(bytes, 0, length)
    }

    private fun readString(input: DataInputStream): String? {
        val length = input.readUnsignedByte()
        if (length <= 0 || length > MAX_STRING_BYTES) return null
        val bytes = ByteArray(length)
        input.readFully(bytes)
        return String(bytes, Charsets.UTF_8)
    }
}
