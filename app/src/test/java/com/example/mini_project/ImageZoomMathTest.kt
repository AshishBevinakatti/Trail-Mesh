package com.example.mini_project

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.IntSize
import com.example.mini_project.ui.screens.chat.ImageZoomMath
import com.example.mini_project.ui.screens.chat.ImageZoomTransform
import org.junit.Assert.assertEquals
import org.junit.Test

class ImageZoomMathTest {

    private val viewport = IntSize(1000, 1000)
    private val image = IntSize(1000, 1000)

    @Test
    fun fittedSizePreservesAspectRatio() {
        val fitted = ImageZoomMath.fittedSize(
            viewport = IntSize(1000, 2000),
            image = IntSize(4000, 2000)
        )
        assertEquals(IntSize(1000, 500), fitted)
    }

    @Test
    fun fittedSizeIsZeroWhenViewportHasNoSpace() {
        assertEquals(
            IntSize.Zero,
            ImageZoomMath.fittedSize(IntSize.Zero, image)
        )
    }

    @Test
    fun noZoomOrPanKeepsFitState() {
        val next = ImageZoomMath.onTransform(
            current = ImageZoomTransform(),
            centroid = Offset(500f, 500f),
            pan = Offset(100f, 100f),
            zoom = 1f,
            viewport = viewport,
            image = image
        )
        assertEquals(1f, next.scale, 0.001f)
        assertEquals(Offset.Zero, next.offset)
    }

    @Test
    fun pinchClampsBetweenFitAndMaxZoom() {
        val zoomedIn = ImageZoomMath.onTransform(
            current = ImageZoomTransform(),
            centroid = Offset(500f, 500f),
            pan = Offset.Zero,
            zoom = 100f,
            viewport = viewport,
            image = image
        )
        assertEquals(4f, zoomedIn.scale, 0.001f)

        val zoomedOut = ImageZoomMath.onTransform(
            current = zoomedIn,
            centroid = Offset(500f, 500f),
            pan = Offset.Zero,
            zoom = 0.01f,
            viewport = viewport,
            image = image
        )
        assertEquals(1f, zoomedOut.scale, 0.001f)
        assertEquals(Offset.Zero, zoomedOut.offset)
    }

    @Test
    fun panIsClampedToFittedImageEdges() {
        val next = ImageZoomMath.onTransform(
            current = ImageZoomTransform(scale = 2f),
            centroid = Offset(500f, 500f),
            pan = Offset(10_000f, 10_000f),
            zoom = 1f,
            viewport = viewport,
            image = image
        )
        assertEquals(500f, next.offset.x, 0.001f)
        assertEquals(500f, next.offset.y, 0.001f)
    }

    @Test
    fun zoomKeepsFingerCentroidStable() {
        // The top-left corner should stay under the fingers while zooming in.
        val next = ImageZoomMath.onTransform(
            current = ImageZoomTransform(),
            centroid = Offset.Zero,
            pan = Offset.Zero,
            zoom = 2f,
            viewport = viewport,
            image = image
        )
        assertEquals(2f, next.scale, 0.001f)
        assertEquals(500f, next.offset.x, 0.001f)
        assertEquals(500f, next.offset.y, 0.001f)
    }

    @Test
    fun gesturesAreIgnoredWhenThereIsNoImage() {
        val pinch = ImageZoomMath.onTransform(
            current = ImageZoomTransform(),
            centroid = Offset(500f, 500f),
            pan = Offset.Zero,
            zoom = 2f,
            viewport = viewport,
            image = IntSize.Zero
        )
        assertEquals(1f, pinch.scale, 0.001f)

        val doubleTap = ImageZoomMath.onDoubleTap(
            current = ImageZoomTransform(),
            position = Offset(500f, 500f),
            viewport = viewport,
            image = IntSize.Zero
        )
        assertEquals(1f, doubleTap.scale, 0.001f)
    }

    @Test
    fun doubleTapZoomsThenResets() {
        val zoomed = ImageZoomMath.onDoubleTap(
            current = ImageZoomTransform(),
            position = Offset(500f, 500f),
            viewport = viewport,
            image = image
        )
        assertEquals(2.5f, zoomed.scale, 0.001f)
        assertEquals(Offset.Zero, zoomed.offset)

        val reset = ImageZoomMath.onDoubleTap(
            current = zoomed,
            position = Offset(500f, 500f),
            viewport = viewport,
            image = image
        )
        assertEquals(1f, reset.scale, 0.001f)
        assertEquals(Offset.Zero, reset.offset)
    }
}
