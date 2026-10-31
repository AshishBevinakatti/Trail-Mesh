package com.example.mini_project

import com.example.mini_project.security.TrekInvites
import com.example.mini_project.ui.common.QrCodeGenerator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class QrCodeRoundTripUnitTest {

    @Test
    fun encodeAndDecodeValidTrekInviteRoundTrip() {
        val key = TrekInvites.generateKey()
        val originalInvite = TrekInvites.createInvite("TRK-ALPINE", key)

        val bitMatrix = QrCodeGenerator.encodeToBitMatrix(originalInvite, sizePx = 400)
        assertNotNull("Generated BitMatrix should not be null", bitMatrix)
        assertEquals(400, bitMatrix!!.width)
        assertEquals(400, bitMatrix.height)

        val decodedText = QrCodeGenerator.decodeFromBitMatrix(bitMatrix)
        assertNotNull("Decoded text should not be null", decodedText)
        assertEquals(originalInvite, decodedText)

        val parsed = TrekInvites.parse(decodedText!!)
        assertNotNull(parsed)
        assertEquals("TRK-ALPINE", parsed!!.trekId)
        assertEquals(key, parsed.key)
    }

    @Test
    fun encodeAndDecodeBareTrekIdRoundTrip() {
        val bareId = "TRK-OPEN88"
        val bitMatrix = QrCodeGenerator.encodeToBitMatrix(bareId, sizePx = 300)
        assertNotNull(bitMatrix)

        val decodedText = QrCodeGenerator.decodeFromBitMatrix(bitMatrix!!)
        assertEquals(bareId, decodedText)

        val parsed = TrekInvites.parse(decodedText!!)
        assertNotNull(parsed)
        assertEquals("TRK-OPEN88", parsed!!.trekId)
        assertTrue(parsed.key.isBlank())
    }

    @Test
    fun blankOrEmptyContentProducesNull() {
        assertNull(QrCodeGenerator.encodeToBitMatrix(""))
        assertNull(QrCodeGenerator.encodeToBitMatrix("   "))
    }

    @Test
    fun nonTrekPayloadIsSafelyRejectedByInviteParser() {
        val randomUrl = "https://trailmesh.org/about"
        val bitMatrix = QrCodeGenerator.encodeToBitMatrix(randomUrl, sizePx = 300)
        assertNotNull(bitMatrix)

        val decoded = QrCodeGenerator.decodeFromBitMatrix(bitMatrix!!)
        assertEquals(randomUrl, decoded)

        // TrekInvites codec must reject the non-trek payload
        val parsed = TrekInvites.parse(decoded!!)
        assertNull("Invalid QR payload must not parse as valid trek invite", parsed)
    }
}
