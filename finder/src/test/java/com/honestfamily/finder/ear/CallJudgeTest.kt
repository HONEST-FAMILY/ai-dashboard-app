package com.honestfamily.finder.ear

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CallJudgeTest {
    private val judge = CallJudge(JSONObject("""{"base": -1, "lead": 2, "weights": {"spot": 0.5}, "clear": 5, "weak": 2, "withinMs": 8000}"""))

    @Test
    fun `facts are weighed into one score`() {
        assertEquals(4f, judge.score(FloatArray(CallProof.NAMES.size) { if (it == 0) 10f else 99f }), 0.001f)
    }

    @Test
    fun `a sentence that fits the other list as well never rings`() {
        val rival = CallProof.NAMES.indexOf("rival")
        assertNull(judge.judge(judge.score(FloatArray(CallProof.NAMES.size) { if (it == rival) 1.9f else 99f }), 0, 10, 0))
        assertEquals(Kind.CLEAR, judge.judge(judge.score(FloatArray(CallProof.NAMES.size) { if (it == rival) 2f else 99f }), 0, 10, 0))
    }

    @Test
    fun `a clear call rings at once`() = assertEquals(Kind.CLEAR, judge.judge(5f, 0, 10, 0))

    @Test
    fun `one call rings once even when it is looked at twice`() {
        assertEquals(Kind.CLEAR, judge.judge(6f, 0, 100, 1_000))
        assertNull(judge.judge(7f, 10, 110, 2_000))
        assertEquals(Kind.CLEAR, judge.judge(6f, 200, 300, 3_000))
    }

    @Test
    fun `two weak calls close together ring`() {
        assertNull(judge.judge(3f, 0, 100, 1_000))
        assertEquals(Kind.AGAIN, judge.judge(2f, 200, 300, 6_000))
        assertNull(judge.judge(3f, 400, 500, 7_000))
    }

    @Test
    fun `the same call looked at twice counts once`() {
        assertNull(judge.judge(3f, 0, 100, 1_000))
        assertNull(judge.judge(3f, 50, 120, 2_000))
    }

    @Test
    fun `weak calls far apart do not ring`() {
        assertNull(judge.judge(3f, 0, 100, 1_000))
        assertNull(judge.judge(3f, 200, 300, 9_500))
        assertEquals(Kind.AGAIN, judge.judge(3f, 400, 500, 12_000))
    }

    @Test
    fun `a pause in the microphone forgets the weak call`() {
        assertNull(judge.judge(3f, 0, 100, 1_000))
        judge.reset()
        assertNull(judge.judge(3f, 200, 300, 2_000))
    }
}
