package com.honestfamily.finder

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NumbersTest {
    @Test
    fun `the same phone in every way it can be written`() {
        listOf("010-1234-5678", "010 1234 5678", "+82 10-1234-5678", "+821012345678", "00821012345678", "821012345678", "+82 010-1234-5678").forEach {
            assertEquals(it, "01012345678", Numbers.plain(it))
            assertTrue(it, Numbers.same("010-1234-5678", it))
        }
    }

    @Test
    fun `a home phone with and without the country number`() {
        assertTrue(Numbers.same("02-123-4567", "+82 2 123 4567"))
        assertTrue(Numbers.same("033-123-4567", "+82331234567"))
    }

    @Test
    fun `other phones and hidden numbers never match`() {
        assertFalse(Numbers.same("010-1234-5678", "010-1234-5679"))
        assertFalse(Numbers.same("010-1234-5678", "+1 010 1234 5678"))
        listOf(null, "", "   ", "unknown", "114", "1588").forEach { assertFalse("$it", Numbers.same(it, it)) }
    }

    @Test
    fun `numbers too short to dial are turned away`() {
        assertFalse(Numbers.dialable("010-12"))
        assertFalse(Numbers.dialable("아들"))
        assertTrue(Numbers.dialable("1588-1234"))
    }

    @Test
    fun `numbers are shown the way people write them`() {
        assertEquals("010-1234-5678", Numbers.pretty("+821012345678"))
        assertEquals("02-123-4567", Numbers.pretty("021234567"))
        assertEquals("02-1234-5678", Numbers.pretty("0212345678"))
        assertEquals("033-123-4567", Numbers.pretty("0331234567"))
        assertEquals("1588-1234", Numbers.pretty("15881234"))
        assertEquals("0011234567890", Numbers.pretty("+11234567890"))
    }
}
