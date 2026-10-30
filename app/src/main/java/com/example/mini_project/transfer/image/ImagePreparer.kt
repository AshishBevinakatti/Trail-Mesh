package com.example.mini_project.transfer.image

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream

/**
 * User-selectable quality presets. Resolution is capped first (this is what
 * matters for BLE bandwidth), then JPEG quality is used to reach the target
 * payload size.
 */
enum class ImageQualityPreset(
    val displayName: String,
    val maxDimension: Int,
    val jpegQuality: Int,
    val targetMaxBytes: Int
) {
    DATA_SAVER("Data saver", 480, 60, 60_000),
    BALANCED("Balanced", 720, 72, 120_000),
    HIGH("High", 1024, 80, 250_000);

    val description: String
        get() = when (this) {
            DATA_SAVER -> "480 px • smallest, fastest"
            BALANCED -> "720 px • recommended for mesh"
            HIGH -> "1024 px • best quality, slower"
        }
}

data class PreparedImage(
    val bytes: ByteArray,
    val originalBytes: Long,
    val width: Int,
    val height: Int,
    val mimeType: String = "image/jpeg"
)

sealed class ImagePrepareResult {
    data class Success(val image: PreparedImage) : ImagePrepareResult()
    data class Error(val message: String) : ImagePrepareResult()
}

/**
 * Reads, rotates, downscales and JPEG-compresses an image for BLE transfer.
 * The original file is never sent. Input is hard-capped at 5 MB.
 */
object ImagePreparer {
    const val MAX_INPUT_BYTES = 5L * 1024 * 1024
    private const val MAX_SOURCE_PIXELS = 30_000_000L
    private const val MAX_OUTPUT_BYTES = 1_000_000

    fun prepareFromUri(context: Context, uri: Uri, preset: ImageQualityPreset): ImagePrepareResult {
        return try {
            val stream = context.contentResolver.openInputStream(uri)
                ?: return ImagePrepareResult.Error("Could not open the selected image.")
            stream.use { input ->
                val bytes = readLimited(input, MAX_INPUT_BYTES + 1)
                    ?: return ImagePrepareResult.Error(
                        "Image is larger than 5 MB. Please choose a smaller photo."
                    )
                prepare(bytes, preset)
            }
        } catch (e: Exception) {
            ImagePrepareResult.Error("Could not read image: ${e.message ?: "unknown error"}")
        }
    }

    fun prepareFromFile(file: File, preset: ImageQualityPreset): ImagePrepareResult {
        if (!file.exists()) return ImagePrepareResult.Error("Captured image was not found.")
        if (file.length() > MAX_INPUT_BYTES) {
            return ImagePrepareResult.Error("Photo is larger than 5 MB. Please choose a smaller one.")
        }
        return try {
            prepare(file.readBytes(), preset)
        } catch (e: Exception) {
            ImagePrepareResult.Error("Could not read captured photo: ${e.message ?: "unknown error"}")
        }
    }

    fun prepareFromBytes(bytes: ByteArray, preset: ImageQualityPreset): ImagePrepareResult =
        prepare(bytes, preset)

    private fun prepare(original: ByteArray, preset: ImageQualityPreset): ImagePrepareResult {
        if (original.isEmpty()) return ImagePrepareResult.Error("The selected image is empty.")
        if (original.size > MAX_INPUT_BYTES) {
            return ImagePrepareResult.Error("Image is larger than 5 MB. Please choose a smaller photo.")
        }

        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(original, 0, original.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
            return ImagePrepareResult.Error("Unsupported image format.")
        }
        if (bounds.outWidth.toLong() * bounds.outHeight > MAX_SOURCE_PIXELS) {
            return ImagePrepareResult.Error("Image resolution is too large. Please choose another photo.")
        }

        val decodeOptions = BitmapFactory.Options().apply {
            // Decode close to the preset size: decoding a 30 MP phone photo at
            // full resolution can allocate ~120 MB and crash the app.
            inSampleSize = calculateInSampleSize(bounds, preset.maxDimension)
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val decoded = BitmapFactory.decodeByteArray(original, 0, original.size, decodeOptions)
            ?: return ImagePrepareResult.Error("Could not decode image.")

        var working = applyExifOrientation(decoded, readOrientation(original))
        var dimension = preset.maxDimension
        var quality = preset.jpegQuality
        var output = ByteArray(0)
        var outputWidth = working.width
        var outputHeight = working.height

        try {
            repeat(8) {
                val scaled = scaleToMax(working, dimension)
                if (scaled !== working) {
                    working.recycle()
                    working = scaled
                }
                output = compressJpeg(working, quality)
                outputWidth = working.width
                outputHeight = working.height
                if (output.size <= preset.targetMaxBytes) {
                    return ImagePrepareResult.Success(
                        PreparedImage(
                            bytes = output,
                            originalBytes = original.size.toLong(),
                            width = working.width,
                            height = working.height
                        )
                    )
                }
                if (quality > 45) {
                    quality -= 8
                } else {
                    dimension = (dimension * 4 / 5).coerceAtLeast(240)
                    quality = minOf(preset.jpegQuality, 70)
                }
            }
        } finally {
            if (!working.isRecycled) working.recycle()
        }

        if (output.isEmpty()) {
            return ImagePrepareResult.Error("Could not compress image.")
        }
        if (output.size > MAX_OUTPUT_BYTES) {
            return ImagePrepareResult.Error("Compressed image is still too large for BLE.")
        }
        return ImagePrepareResult.Success(
            PreparedImage(
                bytes = output,
                originalBytes = original.size.toLong(),
                width = outputWidth,
                height = outputHeight
            )
        )
    }

    private fun compressJpeg(bitmap: Bitmap, quality: Int): ByteArray {
        val stream = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.JPEG, quality.coerceIn(40, 85), stream)
        return stream.toByteArray()
    }

    private fun scaleToMax(source: Bitmap, maxDimension: Int): Bitmap {
        val width = source.width
        val height = source.height
        if (width <= maxDimension && height <= maxDimension) return source
        val ratio = width.toFloat() / height.toFloat()
        val targetWidth: Int
        val targetHeight: Int
        if (ratio > 1f) {
            targetWidth = maxDimension
            targetHeight = (maxDimension / ratio).toInt().coerceAtLeast(1)
        } else {
            targetHeight = maxDimension
            targetWidth = (maxDimension * ratio).toInt().coerceAtLeast(1)
        }
        return Bitmap.createScaledBitmap(source, targetWidth, targetHeight, true)
    }

    private fun calculateInSampleSize(options: BitmapFactory.Options, reqSize: Int): Int {
        val height = options.outHeight
        val width = options.outWidth
        var sample = 1
        if (height > reqSize || width > reqSize) {
            val halfHeight = height / 2
            val halfWidth = width / 2
            while ((halfHeight / sample) >= reqSize && (halfWidth / sample) >= reqSize) {
                sample *= 2
            }
        }
        return sample.coerceAtLeast(1)
    }

    private fun readOrientation(bytes: ByteArray): Int {
        return try {
            ExifInterface(ByteArrayInputStream(bytes)).getAttributeInt(
                ExifInterface.TAG_ORIENTATION,
                ExifInterface.ORIENTATION_NORMAL
            )
        } catch (e: Exception) {
            ExifInterface.ORIENTATION_NORMAL
        }
    }

    private fun applyExifOrientation(bitmap: Bitmap, orientation: Int): Bitmap {
        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.postScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.postScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> {
                matrix.postRotate(90f)
                matrix.postScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_TRANSVERSE -> {
                matrix.postRotate(270f)
                matrix.postScale(-1f, 1f)
            }
            else -> return bitmap
        }
        return try {
            val rotated = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
            if (rotated !== bitmap) bitmap.recycle()
            rotated
        } catch (e: Exception) {
            bitmap
        }
    }

    private fun readLimited(input: InputStream, maxBytes: Long): ByteArray? {
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(64 * 1024)
        var total = 0L
        while (true) {
            val read = input.read(buffer)
            if (read < 0) break
            total += read
            if (total > maxBytes) return null
            out.write(buffer, 0, read)
        }
        return out.toByteArray()
    }
}
