package com.example.mini_project.transfer.image

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import java.io.ByteArrayOutputStream

/**
 * ImageCompressor prepares images for low-bandwidth BLE mesh transmission.
 * Downscales images to thumbnail dimensions (default max 400px) and applies
 * aggressive JPEG compression to achieve 10KB - 25KB target payload sizes.
 */
object ImageCompressor {
    const val MAX_DIMENSION = 400
    const val DEFAULT_JPEG_QUALITY = 65

    /**
     * Compress bitmap to JPEG with target quality and dimension.
     */
    fun compressBitmap(
        bitmap: Bitmap,
        quality: Int = DEFAULT_JPEG_QUALITY,
        maxDimension: Int = MAX_DIMENSION
    ): ByteArray {
        val scaled = scaleDown(bitmap, maxDimension)
        val stream = ByteArrayOutputStream()
        scaled.compress(Bitmap.CompressFormat.JPEG, quality, stream)
        return stream.toByteArray()
    }

    /**
     * Safely compress from file path on Android storage.
     */
    fun compressFromFile(filePath: String, quality: Int = DEFAULT_JPEG_QUALITY): ByteArray? {
        return try {
            val options = BitmapFactory.Options().apply {
                inJustDecodeBounds = true
            }
            BitmapFactory.decodeFile(filePath, options)

            options.inSampleSize = calculateInSampleSize(options, MAX_DIMENSION, MAX_DIMENSION)
            options.inJustDecodeBounds = false

            val bitmap = BitmapFactory.decodeFile(filePath, options) ?: return null
            compressBitmap(bitmap, quality)
        } catch (e: Exception) {
            null
        }
    }

    fun scaleDown(realImage: Bitmap, maxDimension: Int): Bitmap {
        val width = realImage.width
        val height = realImage.height
        if (width <= maxDimension && height <= maxDimension) return realImage

        val ratio: Float = width.toFloat() / height.toFloat()
        val targetWidth: Int
        val targetHeight: Int

        if (ratio > 1) {
            targetWidth = maxDimension
            targetHeight = (maxDimension / ratio).toInt()
        } else {
            targetHeight = maxDimension
            targetWidth = (maxDimension * ratio).toInt()
        }

        return Bitmap.createScaledBitmap(realImage, targetWidth, targetHeight, true)
    }

    private fun calculateInSampleSize(
        options: BitmapFactory.Options,
        reqWidth: Int,
        reqHeight: Int
    ): Int {
        val height = options.outHeight
        val width = options.outWidth
        var inSampleSize = 1

        if (height > reqHeight || width > reqWidth) {
            val halfHeight = height / 2
            val halfWidth = width / 2
            while ((halfHeight / inSampleSize) >= reqHeight && (halfWidth / inSampleSize) >= reqWidth) {
                inSampleSize *= 2
            }
        }
        return inSampleSize
    }
}
