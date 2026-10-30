package com.example.mini_project.transfer.classic

import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothServerSocket
import android.bluetooth.BluetoothSocket
import android.content.Context
import android.util.Log
import com.example.mini_project.ui.screens.permissions.PermissionUtils
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.IOException
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

data class ClassicIncomingImage(
    val transferId: UUID,
    val senderId: String,
    val receiverId: String,
    val trekId: String,
    val bytes: ByteArray,
    val checksum: String
)

sealed class ClassicSendResult {
    data object Success : ClassicSendResult()
    data class Failure(val message: String) : ClassicSendResult()
}

/**
 * Direct phone-to-phone image transport over Bluetooth Classic RFCOMM.
 *
 * This is deliberately separate from the BLE mesh:
 *  - BLE remains responsible for discovery, chat, SOS and multi-hop relays.
 *  - Classic is used only for direct, bulk photo transfers when both phones
 *    are nearby. If it fails the caller falls back to the BLE image path.
 *
 * RFCOMM is a stream, so every transfer is length-framed and SHA-256 checked.
 */
class ClassicImageTransport(
    context: Context,
    private val scope: CoroutineScope,
    private val onImageReceived: suspend (ClassicIncomingImage) -> Boolean,
    private val onLog: (String) -> Unit = {}
) {
    companion object {
        private const val TAG = "ClassicImage"

        // Dedicated SPP-style UUID. Both phones register/listen on this UUID.
        val SERVICE_UUID: UUID = UUID.fromString("544D494D-0000-1000-8000-00805F9B34FB")
        private const val SERVICE_NAME = "TrailMesh Photos"

        private const val CONNECT_TIMEOUT_MS = 8_000L
        private const val ACK_TIMEOUT_MS = 20_000L
        private const val IO_TIMEOUT_MS = 60_000L
        private const val TRANSFER_TIMEOUT_MS = 90_000L
        private const val MAX_IMAGE_BYTES = ClassicImageProtocol.MAX_IMAGE_BYTES
        private const val IO_BUFFER = 8 * 1024
        private const val PROGRESS_STEP = 16 * 1024
    }

    private val appContext = context.applicationContext
    private val adapter: BluetoothAdapter? =
        (appContext.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager)?.adapter

    private var serverSocket: BluetoothServerSocket? = null
    private var acceptJob: Job? = null
    private var started = false

    private val activeSockets = ConcurrentHashMap.newKeySet<BluetoothSocket>()
    private val sendSockets = ConcurrentHashMap<UUID, BluetoothSocket>()
    private val cancelledTransfers = ConcurrentHashMap.newKeySet<UUID>()

    @Synchronized
    fun start(): Boolean {
        if (started) return true
        val bt = adapter
        if (bt == null || !bt.isEnabled) {
            log("Classic server not started: Bluetooth unavailable/disabled")
            return false
        }
        if (!PermissionUtils.hasAllRequiredPermissions(appContext)) {
            log("Classic server not started: missing Bluetooth permissions")
            return false
        }

        val server = try {
            bt.listenUsingInsecureRfcommWithServiceRecord(SERVICE_NAME, SERVICE_UUID)
        } catch (e: Exception) {
            log("Classic server listen failed: ${e.message ?: e.javaClass.simpleName}")
            return false
        }

        serverSocket = server
        started = true
        acceptJob = scope.launch(Dispatchers.IO) { acceptLoop(server) }
        log("Classic photo server listening")
        return true
    }

    @Synchronized
    fun stop() {
        if (!started && serverSocket == null) return
        started = false
        acceptJob?.cancel()
        acceptJob = null
        try { serverSocket?.close() } catch (e: Exception) { /* ignore */ }
        serverSocket = null
        activeSockets.forEach { closeQuietly(it) }
        activeSockets.clear()
        sendSockets.values.forEach { closeQuietly(it) }
        sendSockets.clear()
        cancelledTransfers.clear()
        log("Classic photo server stopped")
    }

    /**
     * Cancel an in-flight Classic send. Closing the socket unblocks both the
     * connect and read/write calls.
     */
    fun cancel(transferId: UUID) {
        cancelledTransfers.add(transferId)
        sendSockets.remove(transferId)?.let { closeQuietly(it) }
    }

    fun isRunning(): Boolean = started

    private suspend fun acceptLoop(server: BluetoothServerSocket) {
        try {
            while (currentCoroutineContext().isActive) {
                val socket = try {
                    server.accept()
                } catch (e: Exception) {
                    if (currentCoroutineContext().isActive) {
                        log("Classic accept stopped: ${e.message ?: e.javaClass.simpleName}")
                    }
                    break
                }
                activeSockets.add(socket)
                scope.launch(Dispatchers.IO) { handleIncoming(socket) }
            }
        } finally {
            // Allow startMeshRadio()/permission refresh to restart a listener
            // that died without an explicit stop().
            synchronized(this@ClassicImageTransport) {
                if (serverSocket === server) {
                    serverSocket = null
                    started = false
                }
            }
        }
    }

    private suspend fun handleIncoming(socket: BluetoothSocket) {
        var transferId: UUID? = null
        // BluetoothSocket has no SO_TIMEOUT; close the socket if the peer
        // stalls so a half-open frame cannot block the accept loop forever.
        val watchdog = scope.launch(Dispatchers.IO) {
            delay(IO_TIMEOUT_MS)
            closeQuietly(socket)
        }
        try {
            val input = DataInputStream(BufferedInputStream(socket.inputStream, IO_BUFFER))
            val header = ClassicImageProtocol.readImageHeader(input)
            if (header == null) {
                log("Rejected malformed Classic image header from ${socket.remoteDevice.address}")
                return
            }
            transferId = header.transferId

            val imageBytes = ByteArray(header.totalBytes)
            input.readFully(imageBytes)
            val actualHash = ClassicImageProtocol.sha256Hex(imageBytes)
            if (!actualHash.equals(header.checksum.trim(), ignoreCase = true)) {
                log("Rejected Classic image ${header.transferId}: SHA-256 mismatch")
                sendAck(socket, header.transferId, success = false)
                return
            }

            val accepted = try {
                onImageReceived(
                    ClassicIncomingImage(
                        transferId = header.transferId,
                        senderId = header.senderId,
                        receiverId = header.receiverId,
                        trekId = header.trekId,
                        bytes = imageBytes,
                        checksum = actualHash
                    )
                )
            } catch (e: Exception) {
                log("Classic image handler failed: ${e.message ?: e.javaClass.simpleName}")
                false
            }

            sendAck(socket, header.transferId, success = accepted)
            log(
                "Classic image ${header.transferId} from ${header.senderId}: " +
                    "${header.totalBytes} bytes, accepted=$accepted"
            )
        } catch (e: Exception) {
            log("Classic receive failed: ${e.message ?: e.javaClass.simpleName}")
            if (transferId != null) {
                try { sendAck(socket, transferId, success = false) } catch (ignored: Exception) { /* ignore */ }
            }
        } finally {
            watchdog.cancel()
            activeSockets.remove(socket)
            closeQuietly(socket)
        }
    }

    /**
     * Connect to [targetAddress] and send one framed JPEG. Returns Success only
     * after the receiver has saved the image and acknowledged it.
     */
    suspend fun sendImage(
        targetAddress: String,
        senderId: String,
        receiverId: String,
        trekId: String,
        transferId: UUID,
        imageBytes: ByteArray,
        checksum: String,
        onProgress: (bytesSent: Long, totalBytes: Long) -> Unit = { _, _ -> }
    ): ClassicSendResult = withContext(Dispatchers.IO) {
        if (cancelledTransfers.contains(transferId)) {
            return@withContext ClassicSendResult.Failure("Photo transfer cancelled")
        }
        if (imageBytes.isEmpty()) return@withContext ClassicSendResult.Failure("Photo is empty")
        if (imageBytes.size > MAX_IMAGE_BYTES) {
            return@withContext ClassicSendResult.Failure("Photo is too large for Classic transfer")
        }
        if (!PermissionUtils.hasAllRequiredPermissions(appContext)) {
            return@withContext ClassicSendResult.Failure("Bluetooth permission is missing")
        }
        val bt = adapter
        if (bt == null || !bt.isEnabled) {
            return@withContext ClassicSendResult.Failure("Bluetooth is turned off")
        }
        if (!BluetoothAdapter.checkBluetoothAddress(targetAddress)) {
            return@withContext ClassicSendResult.Failure("Invalid Bluetooth address")
        }

        val device = try {
            bt.getRemoteDevice(targetAddress)
        } catch (e: Exception) {
            return@withContext ClassicSendResult.Failure("Peer Bluetooth address is unavailable")
        }

        try { bt.cancelDiscovery() } catch (e: Exception) { /* discovery may not be running */ }

        val socket = try {
            device.createInsecureRfcommSocketToServiceRecord(SERVICE_UUID)
        } catch (e: Exception) {
            return@withContext ClassicSendResult.Failure(
                "Could not create Classic socket: ${e.message ?: e.javaClass.simpleName}"
            )
        }

        sendSockets[transferId] = socket
        val connectError = connectWithTimeout(socket)
        if (connectError != null) {
            sendSockets.remove(transferId)
            closeQuietly(socket)
            return@withContext ClassicSendResult.Failure(connectError)
        }

        // A stalled peer must not leave "Sending photo…" on screen forever.
        val transferWatchdog = scope.launch(Dispatchers.IO) {
            delay(TRANSFER_TIMEOUT_MS)
            closeQuietly(socket)
        }
        try {
            if (cancelledTransfers.contains(transferId)) {
                return@withContext ClassicSendResult.Failure("Photo transfer cancelled")
            }
            val output = DataOutputStream(BufferedOutputStream(socket.outputStream, IO_BUFFER))
            ClassicImageProtocol.writeImageHeader(
                output = output,
                transferId = transferId,
                senderId = senderId,
                receiverId = receiverId,
                trekId = trekId,
                totalBytes = imageBytes.size,
                checksum = checksum
            )

            var offset = 0
            var nextProgress = PROGRESS_STEP
            while (offset < imageBytes.size) {
                if (cancelledTransfers.contains(transferId)) {
                    throw IOException("cancelled")
                }
                val length = minOf(IO_BUFFER, imageBytes.size - offset)
                output.write(imageBytes, offset, length)
                offset += length
                if (offset >= nextProgress || offset == imageBytes.size) {
                    output.flush()
                    onProgress(offset.toLong(), imageBytes.size.toLong())
                    nextProgress = offset + PROGRESS_STEP
                }
            }
            output.flush()

            val ackWatchdog = scope.launch(Dispatchers.IO) {
                delay(ACK_TIMEOUT_MS)
                closeQuietly(socket)
            }
            val input = DataInputStream(BufferedInputStream(socket.inputStream, IO_BUFFER))
            val ack = try {
                ClassicImageProtocol.readAck(input)
            } finally {
                ackWatchdog.cancel()
            }
            if (ack == null) {
                return@withContext ClassicSendResult.Failure("Peer returned an invalid acknowledgement")
            }
            if (ack.transferId != transferId) {
                return@withContext ClassicSendResult.Failure("Peer acknowledged a different photo")
            }
            if (!ack.success) {
                return@withContext ClassicSendResult.Failure("Peer could not save the photo")
            }
            ClassicSendResult.Success
        } catch (e: Exception) {
            if (cancelledTransfers.contains(transferId)) {
                ClassicSendResult.Failure("Photo transfer cancelled")
            } else {
                ClassicSendResult.Failure("Classic send failed: ${e.message ?: e.javaClass.simpleName}")
            }
        } finally {
            transferWatchdog.cancel()
            cancelledTransfers.remove(transferId)
            sendSockets.remove(transferId)
            closeQuietly(socket)
        }
    }

    private fun connectWithTimeout(socket: BluetoothSocket): String? {
        val error = arrayOfNulls<Exception>(1)
        val thread = Thread {
            try {
                socket.connect()
            } catch (e: Exception) {
                error[0] = e
            }
        }
        thread.isDaemon = true
        thread.start()
        try {
            thread.join(CONNECT_TIMEOUT_MS)
        } catch (e: InterruptedException) {
            Thread.currentThread().interrupt()
        }
        if (thread.isAlive) {
            closeQuietly(socket)
            try { thread.join(1_000L) } catch (e: InterruptedException) { Thread.currentThread().interrupt() }
            return "Classic connection timed out"
        }
        val failure = error[0]
        if (failure != null || !socket.isConnected) {
            return "Classic connection failed: ${failure?.message ?: "socket not connected"}"
        }
        return null
    }

    private fun sendAck(socket: BluetoothSocket, transferId: UUID, success: Boolean) {
        val output = DataOutputStream(BufferedOutputStream(socket.outputStream, 128))
        ClassicImageProtocol.writeAck(output, transferId, success)
        output.flush()
    }

    private fun closeQuietly(socket: BluetoothSocket) {
        try { socket.close() } catch (e: Exception) { /* ignore */ }
    }

    private fun log(message: String) {
        Log.d(TAG, message)
        try { onLog(message) } catch (e: Exception) { /* logging must never break transfer */ }
    }
}
