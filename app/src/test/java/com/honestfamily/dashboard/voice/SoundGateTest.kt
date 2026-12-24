package com.honestfamily.dashboard.voice

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Random

class SoundGateTest {
    private fun SoundGate.hear(seconds: Int, loudness: () -> Double): Int = (0 until seconds * 1_000 / 80).count { opens(loudness()) }

    @Test
    fun `a soft voice in a quiet room opens it`() {
        val gate = SoundGate()
        assertEquals(0, gate.hear(10) { 4.0 })
        assertTrue(gate.opens(14.0))
        assertFalse(gate.opens(6.0))
    }

    @Test
    fun `steady noise does not keep it open`() {
        val dice = Random(1)
        val gate = SoundGate()
        gate.hear(10) { 15.0 + dice.nextGaussian() }
        assertEquals(0, gate.hear(60) { 15.0 + dice.nextGaussian() })
        assertTrue(gate.opens(26.0))
    }

    @Test
    fun `in a loud room it never asks for more than before`() {
        val gate = SoundGate()
        gate.hear(60) { 300.0 }
        assertEquals(40.0, gate.limit, 0.01)
        assertTrue(gate.opens(41.0))
    }

    @Test
    fun `it is ready for a soft voice soon after a loud time`() {
        val gate = SoundGate()
        gate.hear(60) { 300.0 }
        gate.hear(2) { 4.0 }
        assertTrue(gate.opens(12.0))
    }

    @Test
    fun `a line without any sound does not open it`() {
        val gate = SoundGate()
        assertEquals(0, gate.hear(60) { 0.0 })
        assertFalse(gate.opens(9.0))
    }
}
