package com.example.mini_project

import com.example.mini_project.security.TrekInvites
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TrekInvitesUnitTest {

    @Test
    fun generatedKeyIsUrlSafeAndLongEnough() {
        val key = TrekInvites.generateKey()

        assertEquals(32, key.length)
        assertTrue(TrekInvites.isValidKey(key))
        assertFalse(key.contains("="))
    }

    @Test
    fun roundTripsInvite() {
        val key = TrekInvites.generateKey()
        val invite = TrekInvites.createInvite("trk-abc123", key)

        assertEquals("TM1|TRK-ABC123|$key", invite)
        val parsed = TrekInvites.parse(invite)
        assertEquals("TRK-ABC123", parsed?.trekId)
        assertEquals(key, parsed?.key)
    }

    @Test
    fun acceptsBareOpenTrekId() {
        val parsed = TrekInvites.parse("  trk-open1 ")

        assertEquals("TRK-OPEN1", parsed?.trekId)
        assertEquals("", parsed?.key)
        assertNull(TrekInvites.parseInvite("TRK-OPEN1"))
    }

    @Test
    fun rejectsLegacyPlaceholderAndBadIds() {
        assertNull(TrekInvites.parse("TM1|TRK-ABC123|INVITE"))
        assertTrue(TrekInvites.isLegacyPlaceholder(" invite "))
        assertFalse(TrekInvites.isValidKey("INVITE"))
        assertNull(TrekInvites.parse("TM1|TRK-ABC123|short"))
        assertNull(TrekInvites.parse("x"))
        assertNull(TrekInvites.parse("TRK WITH SPACES"))
        assertNotNull(TrekInvites.parse("TRK-ABC123"))
    }

    @Test
    fun normalizesAndTruncatesTrekIds() {
        assertEquals("ABCDEFGHIJKL", TrekInvites.normalizeTrekId("abcdefghijklmnop"))
        assertTrue(TrekInvites.isValidTrekId("TRK-ABC123"))
        assertFalse(TrekInvites.isValidTrekId("TR"))
        assertFalse(TrekInvites.isValidTrekId("-TRK"))
    }
}
