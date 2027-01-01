package com.honestfamily.finder.ear

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CallJudgeTest {
    private val judge = CallJudge(JSONObject("""{"base": -1, "lead": 2, "weights": {"spot": 0.5}, "limit": 3, "withinMs": 10000}"""))

    @Test
    fun `facts are weighed into one score`() {
        assertEquals(4f, judge.score(FloatArray(CallProof.NAMES.size) { if (it == 0) 10f else 99f }), 0.001f)
    }

    @Test
    fun `a sentence that fits the other list as well never counts`() {
        val rival = CallProof.NAMES.indexOf("rival")
        assertEquals(CallLattice.NEVER, judge.score(FloatArray(CallProof.NAMES.size) { if (it == rival) 1.9f else 99f }), 0f)
        assertTrue(judge.score(FloatArray(CallProof.NAMES.size) { if (it == rival) 2f else 99f }) > 3)
    }

    @Test
    fun `one call never rings, however clear it is`() = assertFalse(judge.twice(99f, 0, 100, 1_000))

    @Test
    fun `the second call rings and the third one starts over`() {
        assertFalse(judge.twice(3f, 0, 100, 1_000))
        assertTrue(judge.twice(3f, 200, 300, 11_000))
        assertFalse(judge.twice(3f, 400, 500, 12_000))
        assertTrue(judge.twice(3f, 600, 700, 13_000))
    }

    @Test
    fun `both calls must be good enough`() {
        assertFalse(judge.twice(3f, 0, 100, 1_000))
        assertFalse(judge.twice(2.9f, 200, 300, 3_000))
        assertTrue(judge.twice(3f, 400, 500, 5_000))
    }

    @Test
    fun `the same call looked at twice counts once`() {
        assertFalse(judge.twice(3f, 0, 100, 1_000))
        assertFalse(judge.twice(9f, 50, 120, 2_000))
        assertTrue(judge.twice(3f, 200, 300, 3_000))
        assertFalse(judge.twice(9f, 250, 320, 4_000))
    }

    @Test
    fun `calls too far apart do not ring`() {
        assertFalse(judge.twice(3f, 0, 100, 1_000))
        assertFalse(judge.twice(3f, 200, 300, 11_001))
        assertTrue(judge.twice(3f, 400, 500, 20_000))
    }

    @Test
    fun `a pause in the microphone forgets the first call`() {
        assertFalse(judge.twice(3f, 0, 100, 1_000))
        judge.reset()
        assertFalse(judge.twice(3f, 200, 300, 2_000))
    }
}
