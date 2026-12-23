package com.honestfamily.dashboard.voice

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LinePulseTest {
    private val pulse = LinePulse()

    private fun reopened(from: Long, to: Long, alive: (Long) -> Boolean = { false }): List<Long> =
        (from..to step 80).filter { now -> pulse.gone(alive(now), now).also { if (it) pulse.opened(now) } }

    @Test
    fun `a line without any sound is opened anew, less and less often`() {
        pulse.opened(0)
        assertEquals(listOf(15L, 45L, 105L, 405L, 705L), reopened(0, 720_000).map { it / 1_000 })
    }

    @Test
    fun `a line with sound is left alone`() {
        pulse.opened(0)
        assertTrue(reopened(0, 600_000) { true }.isEmpty())
        assertTrue(reopened(600_000, 900_000) { it % 14_000 < 80 }.isEmpty())
    }

    @Test
    fun `sound coming back starts the count again`() {
        pulse.opened(0)
        assertEquals(2, reopened(0, 50_000).size)
        assertFalse(pulse.gone(true, 60_000))
        assertFalse(pulse.gone(false, 74_900))
        assertTrue(pulse.gone(false, 75_000))
    }
}
