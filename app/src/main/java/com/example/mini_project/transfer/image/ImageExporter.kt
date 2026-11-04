package com.example.mini_project.transfer.image

import android.content.ContentValues
import android.content.Context
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.annotation.RequiresApi
import java.io.File
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Copies a locally stored chat photo into the device's public gallery.
 *
 * Android 10+ writes through scoped MediaStore (no storage permission).
 * Android 8-9 writes to Pictures/TrailMesh and asks the media scanner to
 * index the file; the caller is responsible for the legacy runtime permission.
 */
object ImageExporter {
    private const val ALBUM_NAME = "TrailMesh"
    private const val MIME_TYPE = "image/jpeg"

    fun buildFileName(timestamp: Long): String {
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss_SSS", Locale.US).format(Date(timestamp))
        return "TrailMesh_$stamp.jpg"
    }

    fun saveToGallery(
        context: Context,
        sourcePath: String,
        timestamp: Long = System.currentTimeMillis()
    ): Result<Uri> {
        val source = File(sourcePath)
        if (!source.isFile) {
            return Result.failure(IOException("Photo file not found"))
        }
        val fileName = buildFileName(timestamp)
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                saveWithMediaStore(context, source, fileName)
            } else {
                saveToPublicPictures(context, source, fileName)
            }
        } catch (error: Exception) {
            Result.failure(error)
        }
    }

    @RequiresApi(Build.VERSION_CODES.Q)
    private fun saveWithMediaStore(
        context: Context,
        source: File,
        fileName: String
    ): Result<Uri> {
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
            put(MediaStore.Images.Media.MIME_TYPE, MIME_TYPE)
            put(
                MediaStore.Images.Media.RELATIVE_PATH,
                "${Environment.DIRECTORY_PICTURES}/$ALBUM_NAME"
            )
            put(MediaStore.Images.Media.IS_PENDING, 1)
        }

        val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
            ?: return Result.failure(IOException("Could not create a gallery entry"))

        return try {
            resolver.openOutputStream(uri)?.use { output ->
                source.inputStream().use { input -> input.copyTo(output) }
            } ?: throw IOException("Could not open the gallery file")

            values.clear()
            values.put(MediaStore.Images.Media.IS_PENDING, 0)
            if (resolver.update(uri, values, null, null) <= 0) {
                throw IOException("Could not finalize the gallery file")
            }
            Result.success(uri)
        } catch (error: Exception) {
            // Do not leave a half-written pending row in the gallery.
            runCatching { resolver.delete(uri, null, null) }
            Result.failure(error)
        }
    }

    @Suppress("DEPRECATION")
    private fun saveToPublicPictures(
        context: Context,
        source: File,
        fileName: String
    ): Result<Uri> {
        val pictures = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES)
        val album = File(pictures, ALBUM_NAME)
        if (!album.exists() && !album.mkdirs()) {
            return Result.failure(IOException("Could not create the TrailMesh album"))
        }

        val destination = File(album, fileName)
        return try {
            source.inputStream().use { input ->
                destination.outputStream().use { output -> input.copyTo(output) }
            }
            MediaScannerConnection.scanFile(
                context,
                arrayOf(destination.absolutePath),
                arrayOf(MIME_TYPE),
                null
            )
            Result.success(Uri.fromFile(destination))
        } catch (error: Exception) {
            runCatching { destination.delete() }
            Result.failure(error)
        }
    }
}
