package com.honestfamily.dashboard.voice

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class CheckedGuardTest {
    private val rule = """{
        "again": 8,
        "agreeMs": 400,
        "trust": 0.85,
        "mix": {"phrase": 0.5, "call": 1.0, "score": 0.0, "bias": 0.0},
        "limits": {"low": 4.0, "normal": 2.0, "high": 1.0},
        "shift": {"aloud": 0.5, "calm": 1.5},
        "soon": {"lower": 1.0, "near": 1.5, "fromMs": 1000, "toMs": 10000},
        "sure": 5.0,
        "alone": {"low": 0.6, "normal": 0.36, "high": 0.22, "calm": 0.7},
        "voice": {"from": 0.3, "to": 0.5, "most": 1.0, "aloud": 2.0}
    }"""

    private class Reader(var phrase: Float, var call: Float, var broken: Boolean = false) : WakeReader {
        var closed = false

        override fun read(sound: ShortArray): WakeReading {
            if (broken) error("broken")
            return WakeReading(phrase, call, 1.8f, 2.7f)
        }

        override fun close() {
            closed = true
        }
    }

    private var asked = 0
    private var now = 50_000L

    private fun call(
        score: Float = 0.1f,
        calm: Boolean = false,
        playing: Playing = Playing(),
        owner: Profile? = null,
        voice: FloatArray? = null,
        mic: Mic = Mic.PHONE,
    ) = WakeCall(mic, ShortArray(48_000), score, calm, playing, owner) {
        asked++
        assertEquals(16_000, it.size)
        voice
    }

    private fun guard(reader: WakeReader?, sensitivity: String = "normal") = CheckedGuard(CheckRule.of(JSONObject(rule)), { reader }, { now }) { sensitivity }

    private fun CheckedGuard.hear(call: WakeCall): WakeVerdict {
        val first = judge(call)
        now += 80
        return if (first.pass) first else judge(call)
    }

    @Test
    fun `a real call passes even when the detector is hardly sure`() {
        val verdict = guard(Reader(0f, 5.5f)).hear(call(score = 0.02f))
        assertTrue(verdict.pass)
        assertEquals(true, verdict.sure)
        assertEquals(2.7f, verdict.to!!, 0.001f)
        assertTrue(verdict.check!! > 0.95f)
    }

    @Test
    fun `other words are refused even when the detector is sure`() {
        val verdict = guard(Reader(-12f, -1f)).hear(call(score = 0.8f))
        assertEquals(SkipWhy.STRICT, verdict.why)
        assertEquals(false, verdict.sure)
        assertNull(verdict.to)
        assertTrue(verdict.check!! < 0.01f)
    }

    @Test
    fun `a detector that is very sure is trusted at once`() {
        val verdict = guard(Reader(-12f, -1f)).judge(call(score = 0.86f, calm = true))
        assertTrue(verdict.pass)
        assertEquals(true, verdict.sure)
        assertTrue(verdict.check!! < 0.01f)
        assertFalse(guard(Reader(-12f, -1f)).hear(call(score = 0.84f)).pass)
    }

    @Test
    fun `one look alone never decides`() {
        val guard = guard(Reader(0f, 9f))
        val first = guard.judge(call())
        assertFalse(first.pass)
        assertEquals(0f, first.check!!, 1e-6f)
        now += 80
        assertTrue(guard.judge(call()).pass)
        now += 80
        assertFalse(guard.judge(call()).pass)
    }

    @Test
    fun `both looks have to agree`() {
        val reader = Reader(0f, 9f)
        val guard = guard(reader)
        assertFalse(guard.judge(call()).pass)
        now += 80
        reader.call = 1f
        assertFalse(guard.judge(call()).pass)
        now += 80
        reader.call = 9f
        assertFalse(guard.judge(call()).pass)
        now += 160
        assertTrue(guard.judge(call()).pass)
    }

    @Test
    fun `looks far apart or from another microphone do not count together`() {
        val guard = guard(Reader(0f, 9f))
        assertFalse(guard.judge(call()).pass)
        now += 500
        assertFalse(guard.judge(call()).pass)
        now += 40
        assertFalse(guard.judge(call(mic = Mic.EARPHONE)).pass)
        now += 40
        assertTrue(guard.judge(call()).pass)
    }

    @Test
    fun `one look is enough when the rule says so`() {
        val guard = CheckedGuard(CheckRule.of(JSONObject(rule).put("agreeMs", 0)), { Reader(0f, 9f) }, { now }) { "normal" }
        assertTrue(guard.judge(call()).pass)
    }

    @Test
    fun `half means exactly at the usual limit`() {
        assertEquals(0.5f, guard(Reader(0f, 2f)).hear(call()).check!!, 1e-4f)
        assertEquals(0.5f, guard(Reader(0f, 2f), "low").hear(call()).check!!, 1e-4f)
    }

    @Test
    fun `the chosen sensitivity moves the limit`() {
        val between = Reader(0f, 1.5f)
        assertTrue(guard(between, "high").hear(call()).pass)
        assertFalse(guard(between, "normal").hear(call()).pass)
        val stronger = Reader(0f, 3f)
        assertTrue(guard(stronger, "normal").hear(call()).pass)
        assertFalse(guard(stronger, "low").hear(call()).pass)
        assertTrue(guard(stronger, "something else").hear(call()).pass)
    }

    @Test
    fun `sound from the phone itself needs a little more`() {
        val reader = Reader(0f, 2.2f)
        assertTrue(guard(reader).hear(call()).pass)
        assertFalse(guard(reader).hear(call(playing = Playing("media", Outlet.SPEAKER, 60))).pass)
        assertTrue(guard(reader).hear(call(playing = Playing("media", Outlet.EARPHONE, 60))).pass)
    }

    @Test
    fun `after a wrong wake it asks for more`() {
        val refused = guard(Reader(0f, 3f)).hear(call(calm = true))
        assertEquals(SkipWhy.CALM_DOWN, refused.why)
        assertTrue(guard(Reader(0f, 6f)).hear(call(calm = true)).pass)
    }

    @Test
    fun `a call that nearly passed is let in more easily when it is repeated`() {
        val reader = Reader(0f, 1.2f)
        val guard = guard(reader)
        repeat(9) {
            assertFalse(guard.judge(call()).pass)
            now += 80
        }
        now += 1_500
        assertTrue(guard.hear(call()).pass)
        now += 1_500
        assertFalse(guard.hear(call()).pass)
        now += 11_000
        assertFalse(guard.hear(call()).pass)
    }

    @Test
    fun `sounds that were nowhere near do not open the door`() {
        val reader = Reader(-12f, 0f)
        val guard = guard(reader)
        assertFalse(guard.hear(call()).pass)
        now += 2_000
        reader.phrase = 0f
        reader.call = 1.2f
        assertFalse(guard.hear(call()).pass)
    }

    @Test
    fun `without the check the old levels hold`() {
        val guard = guard(null)
        assertEquals(8, guard.again)
        assertFalse(guard.ready())
        assertTrue(guard.hear(call(score = 0.4f)).pass)
        assertFalse(guard.hear(call(score = 0.3f)).pass)
        assertFalse(guard.hear(call(score = 0.6f, calm = true)).pass)
        assertTrue(guard.hear(call(score = 0.7f, calm = true)).pass)
        assertNull(guard.hear(call(score = 0.4f)).check)
        assertNull(guard.hear(call(score = 0.4f)).sure)
        assertTrue(guard(null, "high").hear(call(score = 0.25f)).pass)
        assertFalse(guard(null, "low").hear(call(score = 0.5f)).pass)
    }

    @Test
    fun `a broken check falls back to the old levels`() {
        val guard = guard(Reader(0f, 9f, broken = true))
        assertTrue(guard.hear(call(score = 0.4f)).pass)
        assertFalse(guard.hear(call(score = 0.05f)).pass)
    }

    @Test
    fun `a model that cannot be loaded leaves the old levels`() {
        val guard = CheckedGuard.of(rule, { error("no file") }) { "normal" }
        assertFalse(guard.ready())
        assertTrue(guard.hear(call(score = 0.4f)).pass)
        assertFalse(guard.hear(call(score = 0.05f)).pass)
    }

    @Test
    fun `the learned voice only helps a call that nearly passed`() {
        val mine = FloatArray(4) { 1f }
        val other = floatArrayOf(1f, -1f, 1f, -1f)
        val owner = Profile(mine)
        val near = guard(Reader(0f, 1.2f))
        assertFalse(near.hear(call()).pass)
        now += 60_000
        val helped = near.hear(call(owner = owner, voice = mine))
        assertTrue(helped.pass)
        assertEquals(1f, helped.voice!!, 1e-4f)
        now += 60_000
        assertFalse(near.hear(call(owner = owner, voice = other)).pass)
        now += 60_000
        assertFalse(near.hear(call(owner = owner, voice = null)).pass)
        asked = 0
        assertFalse(guard(Reader(0f, 0.8f)).hear(call(owner = owner, voice = mine)).pass)
        assertEquals(0, asked)
        assertTrue(guard(Reader(0f, 4f)).hear(call(owner = owner, voice = other)).pass)
        assertEquals(0, asked)
    }

    @Test
    fun `a voice that cannot be measured does not open the door`() {
        val broken = WakeCall(Mic.PHONE, ShortArray(48_000), 0.1f, false, Playing(), Profile(FloatArray(4) { 1f })) { error("broken") }
        val verdict = guard(Reader(0f, 1.2f)).hear(broken)
        assertFalse(verdict.pass)
        assertNull(verdict.voice)
    }

    @Test
    fun `the learned call counts before the learned sentences`() {
        val mine = FloatArray(4) { 1f }
        val other = floatArrayOf(1f, -1f, 1f, -1f)
        assertTrue(guard(Reader(0f, 1.2f)).hear(call(owner = Profile(other, mine), voice = mine)).pass)
        assertFalse(guard(Reader(0f, 1.2f)).hear(call(owner = Profile(mine, other), voice = mine)).pass)
    }

    @Test
    fun `the learned voice helps more while the phone itself is playing`() {
        val mine = FloatArray(4) { 1f }
        val owner = Profile(mine)
        val aloud = Playing("media", Outlet.SPEAKER, 60)
        assertFalse(guard(Reader(0f, 0.8f)).hear(call(owner = owner, voice = mine)).pass)
        assertTrue(guard(Reader(0f, 0.8f)).hear(call(owner = owner, voice = mine, playing = aloud)).pass)
        assertFalse(guard(Reader(0f, 0.8f)).hear(call(playing = aloud)).pass)
    }

    @Test
    fun `half a likeness helps half as much`() {
        val owner = Profile(floatArrayOf(1f, 0f))
        val half = floatArrayOf(0.4f, 0.9165151f)
        assertTrue(guard(Reader(0f, 1.6f)).hear(call(owner = owner, voice = half)).pass)
        assertFalse(guard(Reader(0f, 1.4f)).hear(call(owner = owner, voice = half)).pass)
    }

    @Test
    fun `the rule in the app can be read`() {
        val guard = CheckedGuard.of(File("src/main/assets/voice/wake/check.json").readText(), { error("no file") }) { "normal" }
        assertEquals(8, guard.again)
        assertTrue(guard.hear(call(score = 0.36f)).pass)
        assertFalse(guard.hear(call(score = 0.35f)).pass)
        assertFalse(guard.hear(call(score = 0.6f, calm = true)).pass)
    }

    @Test
    fun `the model is loaded once and only when needed`() {
        var loaded = 0
        val reader = Reader(0f, 5f)
        val guard = CheckedGuard(CheckRule.of(JSONObject(rule)), { loaded++; reader }, { now }) { "normal" }
        assertEquals(8, guard.again)
        assertEquals(0, loaded)
        assertTrue(guard.ready())
        guard.hear(call())
        guard.hear(call())
        assertEquals(1, loaded)
    }

    @Test
    fun `closing closes the model`() {
        val reader = Reader(0f, 5f)
        val used = guard(reader)
        used.hear(call())
        used.close()
        assertTrue(reader.closed)
        val unused = Reader(0f, 5f)
        guard(unused).close()
        assertFalse(unused.closed)
    }
}
