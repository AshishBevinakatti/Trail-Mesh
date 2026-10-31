package com.example.mini_project.ui.common

import android.graphics.Bitmap
import android.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.EncodeHintType
import com.google.zxing.MultiFormatReader
import com.google.zxing.PlanarYUVLuminanceSource
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.common.BitMatrix
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import java.util.EnumMap

/**
 * 100% offline QR Code generator and decoder for TrailMesh trek invitations.
 * Uses ZXing Core with zero network or external service dependencies.
 */
object QrCodeGenerator {

    private const val DEFAULT_QR_SIZE_PX = 512

    /**
     * Encodes [content] into a pure ZXing [BitMatrix].
     * Can be tested in JVM unit tests without Android Bitmap stubs.
     */
    fun encodeToBitMatrix(content: String, sizePx: Int = DEFAULT_QR_SIZE_PX): BitMatrix? {
        if (content.isBlank()) return null
        return try {
            val hints = EnumMap<EncodeHintType, Any>(EncodeHintType::class.java).apply {
                put(EncodeHintType.ERROR_CORRECTION, ErrorCorrectionLevel.Q)
                put(EncodeHintType.CHARACTER_SET, "UTF-8")
                put(EncodeHintType.MARGIN, 2)
            }
            QRCodeWriter().encode(content, BarcodeFormat.QR_CODE, sizePx, sizePx, hints)
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Decodes a QR code payload directly from a ZXing [BitMatrix] using the
     * same YUV luminance pipeline as CameraX. Pure JVM compatible.
     */
    fun decodeFromBitMatrix(bitMatrix: BitMatrix): String? {
        return try {
            val width = bitMatrix.width
            val height = bitMatrix.height
            val yuvBytes = ByteArray(width * height)
            for (y in 0 until height) {
                val offset = y * width
                for (x in 0 until width) {
                    yuvBytes[offset + x] = if (bitMatrix[x, y]) 0.toByte() else 255.toByte()
                }
            }
            val source = PlanarYUVLuminanceSource(
                yuvBytes,
                width,
                height,
                0,
                0,
                width,
                height,
                false
            )
            val binaryBitmap = BinaryBitmap(HybridBinarizer(source))
            val hints = EnumMap<DecodeHintType, Any>(DecodeHintType::class.java).apply {
                put(DecodeHintType.POSSIBLE_FORMATS, listOf(BarcodeFormat.QR_CODE))
                put(DecodeHintType.CHARACTER_SET, "UTF-8")
                put(DecodeHintType.TRY_HARDER, true)
            }
            MultiFormatReader().decode(binaryBitmap, hints)?.text
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Generates an Android [Bitmap] containing the QR code for [content].
     *
     * @param content The text/payload to encode (e.g. `TM1|TRK-XXXXXX|KEY`)
     * @param sizePx Pixel width and height (square)
     * @param foregroundColor ARGB color for QR modules (default black)
     * @param backgroundColor ARGB color for background (default white)
     */
    fun generateQrBitmap(
        content: String,
        sizePx: Int = DEFAULT_QR_SIZE_PX,
        foregroundColor: Int = Color.BLACK,
        backgroundColor: Int = Color.WHITE
    ): Bitmap? {
        val bitMatrix = encodeToBitMatrix(content, sizePx) ?: return null
        return try {
            val width = bitMatrix.width
            val height = bitMatrix.height
            val pixels = IntArray(width * height)
            for (y in 0 until height) {
                val offset = y * width
                for (x in 0 until width) {
                    pixels[offset + x] = if (bitMatrix[x, y]) foregroundColor else backgroundColor
                }
            }
            Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).apply {
                setPixels(pixels, 0, width, 0, 0, width, height)
            }
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Generates a Compose [ImageBitmap] ready for direct display in an Image composable.
     */
    fun generateQrImageBitmap(
        content: String,
        sizePx: Int = DEFAULT_QR_SIZE_PX,
        foregroundColor: Int = Color.BLACK,
        backgroundColor: Int = Color.WHITE
    ): ImageBitmap? {
        return generateQrBitmap(content, sizePx, foregroundColor, backgroundColor)?.asImageBitmap()
    }

    /**
     * Decodes a QR code payload from an in-memory Android [Bitmap].
     * Useful for gallery photo decoding.
     */
    fun decodeQrBitmap(bitmap: Bitmap): String? {
        return try {
            val width = bitmap.width
            val height = bitmap.height
            val pixels = IntArray(width * height)
            bitmap.getPixels(pixels, 0, width, 0, 0, width, height)

            val source = RGBLuminanceSource(width, height, pixels)
            val binaryBitmap = BinaryBitmap(HybridBinarizer(source))
            val hints = EnumMap<DecodeHintType, Any>(DecodeHintType::class.java).apply {
                put(DecodeHintType.POSSIBLE_FORMATS, listOf(BarcodeFormat.QR_CODE))
                put(DecodeHintType.CHARACTER_SET, "UTF-8")
                put(DecodeHintType.TRY_HARDER, true)
            }
            MultiFormatReader().decode(binaryBitmap, hints)?.text
        } catch (_: Exception) {
            null
        }
    }
}
