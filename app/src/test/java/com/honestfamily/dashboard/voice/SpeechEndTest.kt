package com.honestfamily.dashboard.voice

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SpeechEndTest {
    private fun SpeechEnd.feed(ms: Long, chance: Float): SpeechEnd.Step {
        repeat((ms / SpeechDetector.FRAME_MS).toInt()) { push(chance) }
        return step
    }

    @Test
    fun `silence ends without a word`() {
        Listening.entries.forEach {
            val end = SpeechEnd(it, 8_000)
            assertEquals(SpeechEnd.Step.WAITING, end.feed(7_000, 0.02f))
            assertEquals(SpeechEnd.Step.NOTHING, end.feed(1_500, 0.02f))
        }
    }

    @Test
    fun `sound that comes faster than the clock does not shorten the wait`() {
        var passed = 0L
        val end = SpeechEnd(Listening.REPLY, 8_000) { passed }
        assertEquals(SpeechEnd.Step.WAITING, end.feed(30_000, 0.02f))
        passed = 7_000
        assertEquals(SpeechEnd.Step.WAITING, end.feed(100, 0.02f))
        passed = 7_600
        assertEquals(SpeechEnd.Step.NOTHING, end.feed(100, 0.02f))
    }

    @Test
    fun `only a soft call makes the listening more sensitive`() {
        assertEquals(1f, SpeechDetector.louder(0.0))
        assertEquals(1f, SpeechDetector.louder(400.0))
        assertEquals(1f, SpeechDetector.louder(150.0))
        assertEquals(10f, SpeechDetector.louder(15.0), 0.01f)
        assertEquals(12f, SpeechDetector.louder(3.0), 0.01f)
    }

    @Test
    fun `a click does not count as speech`() {
        Listening.entries.forEach {
            val end = SpeechEnd(it, 8_000)
            end.feed(1_000, 0.05f)
            end.feed(64, 0.9f)
            assertEquals(SpeechEnd.Step.WAITING, end.feed(1_000, 0.05f))
        }
    }

    @Test
    fun `a pause to think does not cut the first words`() {
        val end = SpeechEnd(Listening.FIRST, 8_000)
        end.feed(5_000, 0.95f)
        assertEquals(SpeechEnd.Step.SPEAKING, end.feed(2_000, 0.03f))
        end.feed(2_000, 0.9f)
        assertEquals(SpeechEnd.Step.DONE, end.feed(2_400, 0.03f))
        assertTrue(end.spokenMs in 6_900..7_100)
    }

    @Test
    fun `right after the first word it waits longer`() {
        val end = SpeechEnd(Listening.FIRST, 8_000)
        end.feed(500, 0.95f)
        assertEquals(SpeechEnd.Step.SPEAKING, end.feed(1_800, 0.03f))
        assertEquals(SpeechEnd.Step.DONE, end.feed(200, 0.03f))
    }

    @Test
    fun `a one syllable reply is caught and answered quickly`() {
        val end = SpeechEnd(Listening.REPLY, 8_000)
        end.feed(700, 0.03f)
        end.feed(160, 0.6f)
        assertEquals(SpeechEnd.Step.SPEAKING, end.step)
        assertEquals(SpeechEnd.Step.SPEAKING, end.feed(700, 0.03f))
        assertEquals(SpeechEnd.Step.DONE, end.feed(130, 0.03f))
    }

    @Test
    fun `the same short word is too short for a first sentence`() {
        val end = SpeechEnd(Listening.FIRST, 8_000)
        end.feed(700, 0.03f)
        end.feed(130, 0.6f)
        assertEquals(SpeechEnd.Step.WAITING, end.feed(300, 0.03f))
    }

    @Test
    fun `it tells how long the quiet and the whole speech have been`() {
        val end = SpeechEnd(Listening.CALLED, 8_000)
        end.feed(2_000, 0.03f)
        assertEquals(0L, end.lengthMs)
        end.feed(1_600, 0.95f)
        assertEquals(0L, end.quietMs)
        assertEquals(1_600L, end.lengthMs)
        end.feed(480, 0.03f)
        assertEquals(480L, end.quietMs)
        assertEquals(2_080L, end.lengthMs)
        assertEquals(1_600L, end.spokenMs)
        end.feed(64, 0.95f)
        assertEquals(0L, end.quietMs)
    }

    @Test
    fun `kitchen noise is not taken for words`() {
        val end = SpeechEnd(Listening.COOKING, 180_000)
        repeat(60) {
            end.feed(1_000, 0.2f)
            end.feed(128, 0.7f)
            end.feed(500, 0.45f)
        }
        assertEquals(SpeechEnd.Step.WAITING, end.step)
        end.feed(480, 0.9f)
        assertEquals(SpeechEnd.Step.SPEAKING, end.step)
        assertEquals(SpeechEnd.Step.DONE, end.feed(1_400, 0.2f))
    }

    @Test
    fun `only what the server answers at once goes ahead`() {
        assertEquals(listOf(Listening.FIRST, Listening.CALLED, Listening.MORE, Listening.COOKING), Listening.entries.filter { it.asking })
        assertEquals(listOf(Listening.FIRST, Listening.CALLED), Listening.entries.filter { it.opening })
    }

    @Test
    fun `it stops at the longest length`() {
        listOf(
            Listening.REPLY to 10_000L,
            Listening.MORE to 60_000L,
            Listening.FIRST to 180_000L,
            Listening.CALLED to 180_000L,
            Listening.READ to 20_000L,
            Listening.COOKING to 20_000L,
        ).forEach { (how, most) ->
            val end = SpeechEnd(how, 8_000)
            end.feed(5_000, 0.02f)
            assertEquals(SpeechEnd.Step.SPEAKING, end.feed(most, 0.95f))
            assertEquals(SpeechEnd.Step.DONE, end.feed(300, 0.95f))
        }
    }

    private val syllables = doubleArrayOf(1.0, 0.9, 0.5, 0.25, 0.7, 1.1, 0.4, 0.15, 0.8, 1.2, 0.6, 0.1)
        .let { shape -> DoubleArray(shape.size) { shape[it] / Math.sqrt(shape.map { v -> v * v }.average()) } }

    private class Talk(val end: SpeechEnd) {
        var ms = 0L
        var doneAt = -1L

        fun frame(chance: Float, loudness: Double) {
            if (doneAt >= 0) return
            ms += SpeechDetector.FRAME_MS
            if (end.push(chance, loudness) == SpeechEnd.Step.DONE) doneAt = ms
        }
    }

    private fun Talk.speak(ms: Long, loudness: Double) =
        repeat((ms / SpeechDetector.FRAME_MS).toInt()) { frame(0.9f, loudness * syllables[it % syllables.size]) }

    private fun Talk.quiet(ms: Long) = repeat((ms / SpeechDetector.FRAME_MS).toInt()) { frame(0.03f, 8.0) }

    private fun lower(db: Int): Double = Math.pow(10.0, -db / 20.0)

    @Test
    fun `a minute of one voice with normal pauses is kept whole`() {
        val talk = Talk(SpeechEnd(Listening.FIRST, 8_000, CALL))
        val pauses = longArrayOf(400, 900, 1_900, 600, 2_100, 1_300)
        var at = 0
        while (talk.ms < 60_000) {
            val soft = lower(at % 3 * 3)
            talk.speak(3_000, CALL * soft)
            talk.speak(900, CALL * soft * lower(8))
            talk.quiet(pauses[at++ % pauses.size])
            assertEquals(-1, talk.doneAt)
        }
        talk.speak(2_000, CALL)
        val last = talk.ms
        talk.quiet(5_000)
        assertTrue("${talk.doneAt - last}", talk.doneAt - last in 2_200..2_500)
        assertFalse(talk.end.capped)
    }

    @Test
    fun `a television in the room does not hold the recording`() {
        listOf(15, 18, 24).forEach { db ->
            val talk = Talk(SpeechEnd(Listening.FIRST, 8_000, CALL))
            talk.speak(5_000, CALL * lower(3))
            talk.speak(20_000, CALL * lower(3 + db))
            assertTrue("$db dB: ${talk.doneAt}", talk.doneAt in 7_000..8_000)
            assertFalse(talk.end.capped)
        }
    }

    @Test
    fun `a television from the start ends at the short limit`() {
        listOf(Listening.FIRST to 30_000L, Listening.CALLED to 8_000L, Listening.MORE to 15_000L).forEach { (how, most) ->
            val talk = Talk(SpeechEnd(how, 8_000, CALL))
            talk.speak(60_000, CALL * lower(15))
            assertTrue("$how ${talk.doneAt}", talk.doneAt in most..most + 500)
            assertTrue(talk.end.capped)
        }
    }

    @Test
    fun `the short limit is not for a caller who speaks softer than the call`() {
        val talk = Talk(SpeechEnd(Listening.FIRST, 8_000, CALL))
        talk.speak(60_000, CALL * lower(8))
        assertEquals(-1, talk.doneAt)
    }

    @Test
    fun `without a call to compare with there is no short limit`() {
        val talk = Talk(SpeechEnd(Listening.FIRST, 8_000))
        talk.speak(60_000, 200.0)
        assertEquals(-1, talk.doneAt)
    }

    @Test
    fun `a doubtful call is not held by speech that never pauses`() {
        val talk = Talk(SpeechEnd(Listening.CALLED, 5_000, CALL, stray = { true }))
        talk.speak(60_000, CALL)
        assertTrue("${talk.doneAt}", talk.doneAt in 12_000..12_500)
        assertTrue(talk.end.capped)
    }

    @Test
    fun `a clear call may talk as long as it likes`() {
        var asked = 0
        val talk = Talk(SpeechEnd(Listening.CALLED, 5_000, CALL, stray = { asked++ > 0 }))
        talk.speak(60_000, CALL)
        assertEquals(-1, talk.doneAt)
        assertEquals(1, asked)
    }

    @Test
    fun `it goes on while it is not known yet whose speech it is`() {
        var asked = 0
        val talk = Talk(SpeechEnd(Listening.CALLED, 5_000, CALL, stray = { if (++asked < 20) null else true }))
        talk.speak(60_000, CALL)
        assertEquals(20, asked)
        assertTrue("${talk.doneAt}", talk.doneAt in 12_500..13_200)
    }

    @Test
    fun `a doubtful call with a normal request ends at its pause`() {
        val talk = Talk(SpeechEnd(Listening.CALLED, 5_000, CALL, stray = { true }))
        talk.speak(3_000, CALL)
        talk.quiet(5_000)
        assertTrue("${talk.doneAt}", talk.doneAt in 4_400..4_800)
        assertFalse(talk.end.capped)
    }

    @Test
    fun `a full stop inside a sentence read aloud does not end it`() {
        val end = SpeechEnd(Listening.READ, 15_000)
        end.feed(1_100, 0.95f)
        assertEquals(SpeechEnd.Step.SPEAKING, end.feed(1_900, 0.03f))
        end.feed(2_400, 0.95f)
        assertEquals(SpeechEnd.Step.SPEAKING, end.feed(1_200, 0.03f))
        assertEquals(SpeechEnd.Step.DONE, end.feed(300, 0.03f))
        assertFalse(end.capped)
    }

    @Test
    fun `one loud cough does not make the caller sound far away`() {
        val talk = Talk(SpeechEnd(Listening.FIRST, 8_000, CALL))
        talk.speak(300, CALL * 4)
        talk.speak(8_000, CALL * lower(3))
        assertEquals(-1, talk.doneAt)
    }

    @Test
    fun `a soft yes after a loud request still counts`() {
        val talk = Talk(SpeechEnd(Listening.REPLY, 8_000, CALL))
        talk.quiet(500)
        talk.speak(200, CALL * lower(20))
        talk.quiet(2_000)
        assertTrue(talk.doneAt > 0)
        assertFalse(talk.end.capped)
    }

    companion object {
        private const val CALL = 2_000.0
    }
}
