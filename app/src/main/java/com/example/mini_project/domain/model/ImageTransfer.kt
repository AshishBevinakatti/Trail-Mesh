package com.example.mini_project.domain.model

data class ImageTransfer(
    val transferId: String,
    val messageId: String,
    val senderId: String,
    val receiverId: String,
    val trekId: String,
    val totalChunks: Int,
    val receivedChunks: Int = 0,
    val checksum: String, // SHA-256 of complete original image
    val status: TransferStatus = TransferStatus.INITIATED,
    val filePath: String? = null,
    val mimeType: String = "image/jpeg",
    val totalBytes: Long = 0L,
    val createdAt: Long = System.currentTimeMillis(),
    /** Original size before mesh compression (runtime only). */
    val originalBytes: Long = 0L,
    /** Outgoing chunks handed to the radio successfully (runtime only). */
    val sentChunks: Int = 0,
    /** Link carrying this transfer (runtime only). */
    val transport: TransferTransport = TransferTransport.UNKNOWN,
    /** Last transport error shown on the transfer screen (runtime only). */
    val lastError: String? = null,
    /** Bytes confirmed written/read for byte-oriented transports (runtime only). */
    val bytesTransferred: Long = 0L
) {
    val progress: Float
        get() = if (totalChunks > 0) receivedChunks.toFloat() / totalChunks.toFloat() else 0f

    val byteProgress: Float
        get() = if (totalBytes > 0) {
            (bytesTransferred.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
        } else 0f

    val isComplete: Boolean
        get() = receivedChunks >= totalChunks && totalChunks > 0
}

data class ImageChunk(
    val chunkId: String,
    val transferId: String,
    val sequenceNumber: Int,
    val totalChunks: Int,
    val payload: ByteArray,
    val checksum: Long, // CRC-32
    val status: TransferStatus = TransferStatus.INITIATED
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (javaClass != other?.javaClass) return false

        other as ImageChunk
        return chunkId == other.chunkId && sequenceNumber == other.sequenceNumber
    }

    override fun hashCode(): Int {
        var result = chunkId.hashCode()
        result = 31 * result + sequenceNumber
        return result
    }
}
