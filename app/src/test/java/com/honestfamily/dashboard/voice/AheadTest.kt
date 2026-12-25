package com.honestfamily.dashboard.voice

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AheadTest {
    private class Ears(how: Listening = Listening.CALLED, wary: Boolean = false) {
        val end = SpeechEnd(how, 8_000)
        val ahead = Ahead(wary)
        val steps = mutableListOf<Pair<Ahead.Step, Long>>()
        var ms = 0L

        fun hear(length: Long, chance: Float) = apply {
            repeat((length / SpeechDetector.FRAME_MS).toInt()) {
                ms += SpeechDetector.FRAME_MS
                end.push(chance)
                ahead.push(end, chance)?.let { steps.add(it to end.quietMs) }
            }
        }

        fun talk(length: Long) = hear(length, 0.95f)

        fun quiet(length: Long) = hear(length, 0.03f)

        fun took(): List<Ahead.Step> = steps.map { it.first }.also { steps.clear() }
    }

    private val send = listOf(Ahead.Step.SEND)
    private val on = listOf(Ahead.Step.ON)

    @Test
    fun `the first short rest sends it ahead, long before the talk is over`() {
        val ears = Ears().talk(1_500).quiet(400)
        assertEquals(listOf(Ahead.Step.SEND to 320L), ears.steps)
        assertEquals(SpeechEnd.Step.SPEAKING, ears.end.step)
        assertEquals(1, ears.ahead.sent)
        ears.quiet(5_000)
        assertEquals(send, ears.took())
        assertEquals(SpeechEnd.Step.DONE, ears.end.step)
    }

    @Test
    fun `words that go on throw it away and the next rest sends it again`() {
        val ears = Ears().talk(1_500).quiet(400).talk(1_000).quiet(400)
        assertEquals(send + on + send, ears.took())
        assertEquals(2, ears.ahead.sent)
        assertEquals(1, ears.ahead.dropped)
    }

    @Test
    fun `a breath in the pause does not throw it away`() {
        val ears = Ears().talk(1_500).quiet(400).talk(64).quiet(600)
        assertEquals(send, ears.took())
        assertEquals(0, ears.ahead.dropped)
    }

    @Test
    fun `gaps between words are too short to send`() {
        val ears = Ears().talk(900)
        repeat(8) { ears.quiet(256).talk(400) }
        assertTrue(ears.took().isEmpty())
    }

    @Test
    fun `after being wrong twice it waits longer and at last stops trying`() {
        val ears = Ears(Listening.MORE)
        val waited = mutableListOf<Long>()
        repeat(9) {
            ears.talk(1_600).quiet(1_150)
            ears.steps.filter { it.first == Ahead.Step.SEND }.forEach { waited.add(it.second) }
            ears.steps.clear()
        }
        assertEquals(listOf(320L, 320L, 512L, 704L, 1_024L, 1_024L), waited)
        assertEquals(6, ears.ahead.sent)
        assertEquals(6, ears.ahead.dropped)
    }

    @Test
    fun `a word or two is only looked at by the phone itself`() {
        val ears = Ears().talk(420).quiet(1_800)
        assertEquals(listOf(Ahead.Step.REST), ears.took())
        assertEquals(0, ears.ahead.sent)
        assertEquals(on, ears.talk(100).took())
        assertEquals(send, ears.talk(500).quiet(400).took())
    }

    @Test
    fun `a cough or a door is not sent`() {
        assertTrue(Ears().talk(96).quiet(1_500).took().isEmpty())
        val rough = Ears()
        repeat(4) { rough.hear(192, 0.6f).quiet(160) }
        rough.quiet(1_500)
        assertEquals(0, rough.ahead.sent)
    }

    @Test
    fun `sound that is mostly not speech is not sent`() {
        val ears = Ears().talk(400)
        repeat(6) { ears.quiet(700).talk(64) }
        ears.quiet(1_000)
        assertEquals(0, ears.ahead.sent)
    }

    @Test
    fun `after a doubtful call it waits longer and tries once`() {
        val ears = Ears(wary = true).talk(1_500).quiet(500)
        assertEquals(listOf(Ahead.Step.REST), ears.took())
        ears.quiet(200)
        assertEquals(send, ears.took())
        ears.talk(1_500).quiet(1_300)
        assertEquals(on + listOf(Ahead.Step.REST), ears.took())
        assertEquals(1, ears.ahead.sent)
    }

    @Test
    fun `nothing is sent before anyone speaks or after the end`() {
        val ears = Ears().quiet(3_000)
        assertTrue(ears.took().isEmpty())
        ears.talk(500).quiet(2_500).took()
        assertEquals(SpeechEnd.Step.DONE, ears.end.step)
        assertNull(ears.ahead.push(ears.end, 0.95f))
    }
}
