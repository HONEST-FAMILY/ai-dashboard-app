package com.honestfamily.finder

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.cos
import kotlin.math.sin

class TiltTest {
    private val tilt = Tilt()
    private var now = 0L
    private val turns = mutableListOf<Pair<Long, Boolean>>()

    private fun lie(degrees: Double, ms: Long, shake: Double = 0.0) {
        val end = now + ms
        while (now < end) {
            val wobble = if ((now / 20) % 2 == 0L) shake else -shake
            val angle = Math.toRadians(degrees)
            if (tilt.feel((9.81 * sin(angle) + wobble).toFloat(), 0f, (9.81 * cos(angle) - wobble).toFloat(), now)) turns += now to tilt.held
            now += 20
        }
    }

    @Test
    fun `a phone shaking on the table from its own ringing is not in a hand`() {
        lie(0.0, 30_000, 2.5)
        assertTrue(turns.isEmpty())
        assertFalse(tilt.held)
    }

    @Test
    fun `picking it up is noticed within a second`() {
        lie(0.0, 3_000)
        val lifted = now
        lie(55.0, 1_500)
        assertEquals(1, turns.size)
        assertTrue(tilt.held)
        assertTrue(turns.first().first - lifted < 1_000)
    }

    @Test
    fun `a short knock is not picking up`() {
        lie(0.0, 2_000)
        lie(60.0, 120)
        lie(0.0, 3_000)
        assertTrue(turns.isEmpty())
    }

    @Test
    fun `put down again it gets loud again after five seconds`() {
        lie(0.0, 2_000)
        lie(70.0, 1_000)
        lie(10.0, 800)
        lie(0.0, 4_000)
        assertTrue(tilt.held)
        lie(0.0, 3_000)
        assertFalse(tilt.held)
        assertEquals(listOf(true, false), turns.map { it.second })
    }

    @Test
    fun `leaning in a bag from the start is its resting place`() {
        lie(80.0, 10_000)
        assertTrue(turns.isEmpty())
    }
}
