package com.honestfamily.dashboard.voice

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WakeDeciderTest {
    private val decider = WakeDecider(0.36f, 2, 25)

    private fun push(vararg scores: Float): List<Boolean> = scores.map { decider.push(it) }

    @Test
    fun `two frames over the line are a call and then it rests`() {
        assertEquals(listOf(false, false, true, false), push(0f, 0.2f, 0.6f, 0.9f))
        assertEquals(0, push(*FloatArray(24) { 0.9f }).count { it })
        assertTrue(decider.push(0.9f))
    }
}
