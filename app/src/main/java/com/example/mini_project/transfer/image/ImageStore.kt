package com.example.mini_project.transfer.image

import android.content.Context
import java.io.File
import java.util.UUID

/**
 * Local storage for compressed chat images. Incoming and outgoing files live
 * in the app's private files directory so message paths survive restarts.
 */
object ImageStore {
    private const val DIR = "images"

    fun saveOutgoing(context: Context, transferId: UUID, bytes: ByteArray): String =
        save(context, "out_${transferId}.jpg", bytes)

    fun saveIncoming(context: Context, transferId: String, bytes: ByteArray): String =
        save(context, "in_${transferId}.jpg", bytes)

    private fun save(context: Context, name: String, bytes: ByteArray): String {
        val dir = File(context.filesDir, DIR)
        if (!dir.exists()) dir.mkdirs()
        val file = File(dir, name)
        file.writeBytes(bytes)
        return file.absolutePath
    }

    fun exists(path: String?): Boolean = path != null && File(path).isFile

    fun delete(path: String?) {
        if (path == null) return
        try {
            File(path).delete()
        } catch (e: Exception) {
            // Ignore cleanup failures.
        }
    }
}
