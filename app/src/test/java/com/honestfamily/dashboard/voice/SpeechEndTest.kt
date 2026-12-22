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
    fun `silence ends without an order`() {
        val end = SpeechEnd(8_000, 2_300)
        assertEquals(SpeechEnd.Step.WAITING, end.feed(7_000, 0.02f))
        assertEquals(SpeechEnd.Step.NOTHING, end.feed(1_500, 0.02f))
    }

    @Test
    fun `a short noise does not count as speech`() {
        val end = SpeechEnd(8_000, 2_300)
        end.feed(1_000, 0.05f)
        end.feed(96, 0.9f)
        assertEquals(SpeechEnd.Step.WAITING, end.feed(1_000, 0.05f))
    }

    @Test
    fun `a pause to think does not cut the order`() {
        val end = SpeechEnd(8_000, 2_300)
        end.feed(3_000, 0.95f)
        assertEquals(SpeechEnd.Step.SPEAKING, end.feed(2_000, 0.03f))
        end.feed(2_000, 0.9f)
        assertEquals(SpeechEnd.Step.DONE, end.feed(2_400, 0.03f))
        assertTrue(end.spokenMs in 4_900..5_100)
    }

    @Test
    fun `right after the first word it waits longer`() {
        val end = SpeechEnd(8_000, 2_300)
        end.feed(500, 0.95f)
        assertEquals(SpeechEnd.Step.SPEAKING, end.feed(2_600, 0.03f))
        assertEquals(SpeechEnd.Step.DONE, end.feed(600, 0.03f))
    }

    @Test
    fun `it stops at the longest length`() {
        val end = SpeechEnd(8_000, 2_300, maxMs = 10_000)
        assertEquals(SpeechEnd.Step.DONE, end.feed(11_000, 0.95f))
    }
}
