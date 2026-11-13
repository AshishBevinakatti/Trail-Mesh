package com.example.mini_project

import com.example.mini_project.transfer.image.ImageExporter
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ImageExporterTest {

    @Test
    fun buildFileNameUsesJpegExtensionAndTimestamp() {
        val name = ImageExporter.buildFileName(1_700_000_000_000L)
        assertTrue(
            "Unexpected gallery file name: $name",
            name.matches(Regex("""TrailMesh_\d{8}_\d{6}_\d{3}\.jpg"""))
        )
    }

    @Test
    fun buildFileNameIsUniquePerMillisecond() {
        assertNotEquals(
            ImageExporter.buildFileName(1_700_000_000_000L),
            ImageExporter.buildFileName(1_700_000_000_001L)
        )
    }
}
