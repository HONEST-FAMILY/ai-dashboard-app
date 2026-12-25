package com.honestfamily.dashboard.act

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MoveLimitsTest {
    private val limits = MoveLimits(JSONObject("""{"least": 8, "sure": {"cost": 10, "share": 0.2, "gap": 3, "beside": -1}, "near": {"cost": 15, "share": 0.3, "gap": 2, "beside": 2}}"""))

    private fun chosen(silence: Float, vararg costs: Float, other: Float = -1e9f, beside: List<Float> = costs.map { -9f }) = limits.choose(costs.toList(), beside, other, silence)?.let { it.index to it.sure }

    @Test
    fun `the clear best is sure`() {
        assertEquals(1 to true, chosen(-60f, -30f, -2f, -20f))
        assertEquals(0 to true, chosen(-60f, 0f))
    }

    @Test
    fun `a line shared by two moves goes to the first one`() = assertEquals(0 to true, chosen(-60f, -1f, -1f, -20f))

    @Test
    fun `two different moves that sound alike are not chosen`() = assertNull(chosen(-60f, -1f, -2.5f))

    @Test
    fun `something else that sounds alike wins`() {
        assertNull(chosen(-60f, -2f, -30f, other = -1f))
        assertNull(chosen(-60f, -2f, -30f, other = -3f))
        assertEquals(0 to true, chosen(-60f, -2f, -30f, other = -8f))
    }

    @Test
    fun `other words around the line make it less sure`() {
        assertEquals(1 to true, chosen(-60f, -30f, -2f, beside = listOf(9f, -2f)))
        assertEquals(1 to false, chosen(-60f, -30f, -2f, beside = listOf(-9f, 0f)))
        assertNull(chosen(-60f, -30f, -2f, beside = listOf(-9f, 3f)))
    }

    @Test
    fun `a little off is told as not sure`() {
        assertEquals(0 to false, chosen(-60f, -12f, -30f))
        assertEquals(0 to false, chosen(-30f, -8f, -30f))
        assertEquals(0 to false, chosen(-60f, -1f, -3.5f))
    }

    @Test
    fun `far off is nothing`() {
        assertNull(chosen(-60f, -16f, -30f))
        assertNull(chosen(-20f, -8f, -30f))
        assertNull(chosen(0f, -6f, -12f))
    }

    @Test
    fun `next to no sound is no word`() {
        assertNull(chosen(-7f, 0f, -30f))
        assertEquals(0 to true, chosen(-9f, 0f, -30f))
    }
}
