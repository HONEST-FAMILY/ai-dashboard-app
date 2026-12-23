package com.honestfamily.dashboard.voice

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WakeDeciderTest {
    private val decider = WakeDecider(0.36f, 2, 25)

    private fun push(vararg scores: Float): List<Boolean> = scores.map { decider.push(it) }

    private fun missed(scores: List<Float>): List<Float> = scores.mapNotNull {
        assertFalse(decider.push(it))
        decider.missed.takeIf { peak -> peak > 0 }
    }

    @Test
    fun `two frames over the line are a call and then it rests`() {
        assertEquals(listOf(false, false, true, false), push(0f, 0.2f, 0.6f, 0.9f))
        assertEquals(0, push(*FloatArray(24) { 0.9f }).count { it })
        assertTrue(decider.push(0.9f))
    }

    @Test
    fun `a strict ear lets a weak call go and tells how strong it was`() {
        decider.strict = true
        assertEquals(listOf(0.55f), missed(listOf(0f, 0.4f, 0.5f, 0.6f, 0.3f, 0.1f) + List(20) { 0f }))
    }

    @Test
    fun `a strict ear still answers a clear call`() {
        decider.strict = true
        val heard = push(0f, 0.4f, 0.5f, 0.8f, 0.95f, 0.9f)
        assertEquals(listOf(false, false, false, false, true, false), heard)
        assertEquals(emptyList<Float>(), missed(List(24) { 0.2f }))
    }

    @Test
    fun `without the strict ear nothing is told as missed`() {
        assertEquals(emptyList<Float>(), missed(List(20) { 0.3f }))
        decider.reset()
        assertTrue(push(0.5f, 0.5f).last())
        assertEquals(0f, decider.missed)
    }

    @Test
    fun `it can never be laxer than the chosen line`() {
        val low = WakeDecider(0.8f, 1, 25)
        low.strict = true
        assertFalse(low.push(0.75f))
        assertTrue(low.push(0.85f))
    }
}
