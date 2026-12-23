package com.honestfamily.dashboard.voice

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PhraseCostTest {
    private val sounds = 4

    private fun table(steps: Int, vararg said: Pair<IntRange, Int>, other: Float = -5f, rest: Float = 0f) =
        FloatArray(steps * (sounds + 1)) { i ->
            val step = i / (sounds + 1)
            val sound = i % (sounds + 1)
            val now = said.firstOrNull { step in it.first }?.second
            if (now == null) if (sound == sounds) rest else other else if (sound == now) 0f else other
        }

    @Test
    fun `the phrase in order costs nothing`() {
        val match = PhraseCost(sounds).of(table(30, 10..11 to 0, 13..13 to 1, 14..15 to 2, 18..19 to 3), 30)
        assertEquals(0f, match.cost, 1e-5f)
        assertEquals(10, match.from)
        assertEquals(18, match.to)
    }

    @Test
    fun `one sound missing costs no more than a skip`() {
        val match = PhraseCost(sounds).of(table(30, 10..11 to 0, 14..15 to 2, 18..19 to 3), 30)
        assertEquals(-4f, match.cost, 1e-5f)
    }

    @Test
    fun `the wrong order costs much`() {
        val match = PhraseCost(sounds).of(table(30, 10..11 to 3, 14..15 to 2, 18..19 to 0), 30)
        assertTrue(match.cost <= -8f)
    }

    @Test
    fun `one bad step never costs more than the floor`() {
        val match = PhraseCost(sounds).of(table(30, 10..11 to 0, 13..13 to 1, 14..15 to 2, 18..19 to 3, other = -90f), 30)
        assertEquals(0f, match.cost, 1e-5f)
        val broken = PhraseCost(sounds).of(table(30, 10..11 to 0, 13..13 to 1, 14..15 to 2, other = -90f), 30)
        assertTrue(broken.cost >= -6f)
    }
}
