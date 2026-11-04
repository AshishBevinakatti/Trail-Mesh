package com.example.mini_project.ui.screens.chat

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.IntSize
import kotlin.math.min
import kotlin.math.roundToInt

internal const val IMAGE_MIN_SCALE = 1f
internal const val IMAGE_MAX_SCALE = 4f
internal const val IMAGE_DOUBLE_TAP_SCALE = 2.5f

/**
 * Immutable zoom/pan state for the full-screen chat image viewer.
 *
 * Keeping the math in a plain data class makes the gesture behaviour easy to
 * unit test without an emulator.
 */
internal data class ImageZoomTransform(
    val scale: Float = IMAGE_MIN_SCALE,
    val offset: Offset = Offset.Zero
) {
    val isAtFitScale: Boolean get() = scale <= IMAGE_MIN_SCALE + 0.001f
}

internal object ImageZoomMath {

    /** Size the image occupies when fitted inside [viewport] without cropping. */
    fun fittedSize(viewport: IntSize, image: IntSize): IntSize {
        if (viewport.width <= 0 || viewport.height <= 0 ||
            image.width <= 0 || image.height <= 0
        ) {
            return IntSize.Zero
        }
        val fit = min(
            viewport.width.toFloat() / image.width,
            viewport.height.toFloat() / image.height
        )
        return IntSize(
            width = (image.width * fit).roundToInt().coerceAtLeast(1),
            height = (image.height * fit).roundToInt().coerceAtLeast(1)
        )
    }

    /**
     * Applies a pinch/pan gesture. The point under [centroid] stays under the
     * user's fingers while the offset is clamped so the image cannot be
     * dragged off screen.
     */
    fun onTransform(
        current: ImageZoomTransform,
        centroid: Offset,
        pan: Offset,
        zoom: Float,
        viewport: IntSize,
        image: IntSize
    ): ImageZoomTransform {
        if (viewport.width <= 0 || viewport.height <= 0) return current
        if (image.width <= 0 || image.height <= 0) return current

        val newScale = (current.scale * zoom).coerceIn(IMAGE_MIN_SCALE, IMAGE_MAX_SCALE)
        if (newScale <= IMAGE_MIN_SCALE) return ImageZoomTransform()

        val center = Offset(viewport.width / 2f, viewport.height / 2f)
        val focus = (centroid - center - current.offset) / current.scale
        val nextOffset = centroid - center - focus * newScale + pan

        return ImageZoomTransform(
            scale = newScale,
            offset = clampOffset(nextOffset, newScale, viewport, image)
        )
    }

    /** Double-tap toggles between fit and [IMAGE_DOUBLE_TAP_SCALE]. */
    fun onDoubleTap(
        current: ImageZoomTransform,
        position: Offset,
        viewport: IntSize,
        image: IntSize
    ): ImageZoomTransform {
        if (!current.isAtFitScale) return ImageZoomTransform()
        if (viewport.width <= 0 || viewport.height <= 0) return current
        if (image.width <= 0 || image.height <= 0) return current

        val targetScale = IMAGE_DOUBLE_TAP_SCALE.coerceAtMost(IMAGE_MAX_SCALE)
        val center = Offset(viewport.width / 2f, viewport.height / 2f)
        val focus = (position - center) / current.scale
        val nextOffset = position - center - focus * targetScale

        return ImageZoomTransform(
            scale = targetScale,
            offset = clampOffset(nextOffset, targetScale, viewport, image)
        )
    }

    /**
     * Limits translation to the extra space created by zooming, so the image
     * always covers its fitted area and can never be lost off screen.
     */
    fun clampOffset(
        offset: Offset,
        scale: Float,
        viewport: IntSize,
        image: IntSize
    ): Offset {
        val fitted = fittedSize(viewport, image)
        if (fitted == IntSize.Zero || scale <= IMAGE_MIN_SCALE) return Offset.Zero

        val maxX = (scale - IMAGE_MIN_SCALE) * fitted.width / 2f
        val maxY = (scale - IMAGE_MIN_SCALE) * fitted.height / 2f
        return Offset(
            x = offset.x.coerceIn(-maxX, maxX),
            y = offset.y.coerceIn(-maxY, maxY)
        )
    }
}
