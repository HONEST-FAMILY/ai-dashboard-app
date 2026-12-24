package com.honestfamily.dashboard.voice

import org.junit.Assert.assertFalse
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
        lasts(start, 5 * 60_000)
        calm.missed(start + 310_000)
        lasts(start + 310_000, 15 * 60_000)
        calm.missed(start + 1_300_000)
        lasts(start + 1_300_000, 30 * 60_000)
        calm.missed(start + 3_200_000)
        lasts(start + 3_200_000, 30 * 60_000)
    }

    @Test
    fun `a real talk ends it at once`() {
        calm.missed(start)
        calm.missed(start + 1_000)
        calm.answered()
        assertFalse(calm.on(start + 1_001))
        calm.missed(start + 2_000)
        lasts(start + 2_000, 5 * 60_000)
    }

    @Test
    fun `an hour later it starts from the beginning`() {
        calm.missed(start)
        calm.missed(start + 60_000)
        val later = start + 60_000 + CalmDown.FORGET_MS
        calm.missed(later)
        lasts(later, 5 * 60_000)
    }
}
