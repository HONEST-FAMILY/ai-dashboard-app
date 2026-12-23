package com.honestfamily.dashboard.voice

import org.junit.Assert.assertEquals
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
    fun `it stops at the longest length`() {
        listOf(Listening.REPLY to 10_000L, Listening.MORE to 60_000L, Listening.FIRST to 180_000L).forEach { (how, most) ->
            val end = SpeechEnd(how, 8_000)
            end.feed(5_000, 0.02f)
            assertEquals(SpeechEnd.Step.SPEAKING, end.feed(most, 0.95f))
            assertEquals(SpeechEnd.Step.DONE, end.feed(300, 0.95f))
        }
    }
}
