package com.honestfamily.dashboard.voice

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CalmDownTest {
    private val calm = CalmDown()
    private val start = 1_000_000L

    private fun lasts(from: Long, ms: Long) {
        assertTrue(calm.on(from))
        assertTrue(calm.on(from + ms - 1))
        assertFalse(calm.on(from + ms))
    }

    @Test
    fun `nothing happened yet`() {
        assertFalse(calm.on(0))
        assertFalse(calm.on(start))
    }

    @Test
    fun `wrong calls in a row make it longer`() {
        calm.missed(start)
        lasts(start, 60_000)
        calm.missed(start + 70_000)
        lasts(start + 70_000, 5 * 60_000)
        calm.missed(start + 500_000)
        lasts(start + 500_000, 15 * 60_000)
        calm.missed(start + 1_500_000)
        lasts(start + 1_500_000, 15 * 60_000)
    }

    @Test
    fun `a real talk ends it at once`() {
        calm.missed(start)
        calm.missed(start + 1_000)
        calm.answered()
        assertFalse(calm.on(start + 1_001))
        calm.missed(start + 2_000)
        lasts(start + 2_000, 60_000)
    }

    @Test
    fun `a call repeated soon after it was refused is let in`() {
        assertFalse(calm.calledAgain(start))
        calm.missed(start)
        calm.refused(start + 5_000)
        assertFalse(calm.calledAgain(start + 5_000))
        assertFalse(calm.calledAgain(start + 5_900))
        assertTrue(calm.calledAgain(start + 6_000))
        assertTrue(calm.calledAgain(start + 15_000))
        assertFalse(calm.calledAgain(start + 15_100))
        assertEquals(10_100L, calm.sinceRefused(start + 15_100))
        calm.refused(start + 16_000)
        calm.answered()
        assertFalse(calm.calledAgain(start + 18_000))
        assertNull(calm.sinceRefused(start + 18_000))
    }

    @Test
    fun `an hour later it starts from the beginning`() {
        calm.missed(start)
        calm.missed(start + 60_000)
        val later = start + 60_000 + CalmDown.FORGET_MS
        calm.missed(later)
        lasts(later, 60_000)
    }
}
