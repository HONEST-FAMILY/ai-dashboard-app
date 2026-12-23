package com.honestfamily.dashboard.voice

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.Executors
import kotlin.math.sqrt

class VoiceMatchTest {
    private class FakeMeter(private val voices: Map<Short, FloatArray>) : VoiceMeter {
        val measured = mutableListOf<Short>()
        var closed = 0

        override fun of(pcm: ShortArray, length: Int): FloatArray? {
            measured.add(pcm[0])
            return voices[pcm[0]]
        }

        override fun close() {
            closed++
        }
    }

    private val worker = Executors.newSingleThreadExecutor()
    private val meter = FakeMeter(mapOf(ME to voice(1f, 0f), FRIEND to voice(0f, 1f), MIXED to voice(0.6f, 0.8f)))
    private var owner: FloatArray? = null
    private var loads = 0
    private val match = VoiceMatch(worker, { owner }) {
        loads++
        meter
    }

    private fun voice(a: Float, b: Float) = FloatArray(VoicePrint.SIZE).also {
        it[0] = a
        it[1] = b
    }

    private fun said(who: Short, ms: Int = 2_000) = VoicedSound().apply { keep(ShortArray(ms * 16) { who }, ms * 16) }

    @After
    fun stop() {
        worker.shutdownNow()
    }

    @Test
    fun `without a learned voice the reply is measured against the question only`() {
        match.asked(9, said(ME), Mic.PHONE)
        val got = match.measure(said(MIXED), Mic.PHONE)
        assertEquals(0.6f, got.match!!, 0.0001f)
        assertEquals(2_000, got.ms)
        assertNull(got.asker)
        assertEquals(2_000L, got.askerMs)
        assertFalse(got.learned)
    }

    @Test
    fun `a learned voice is added to the question`() {
        owner = voice(1f, 0f)
        match.asked(9, said(MIXED), Mic.PHONE)
        val got = match.measure(said(ME), Mic.PHONE)
        assertEquals(1.6f / sqrt(1.6f * 1.6f + 0.8f * 0.8f), got.match!!, 0.0001f)
        assertEquals(0.6f, got.asker!!, 0.0001f)
        assertTrue(got.learned)
    }

    @Test
    fun `asking the same thing again keeps the words that asked for it`() {
        match.asked(9, said(ME), Mic.PHONE)
        match.asked(9, said(FRIEND), Mic.PHONE)
        assertEquals(1f, match.measure(said(ME), Mic.PHONE).match!!, 0.0001f)
        match.asked(10, said(FRIEND), Mic.PHONE)
        assertEquals(0f, match.measure(said(ME), Mic.PHONE).match!!, 0.0001f)
    }

    @Test
    fun `a reply through another microphone is not compared but the asker is`() {
        owner = voice(1f, 0f)
        match.asked(9, said(ME), Mic.EARPHONE)
        val got = match.measure(said(ME, 1_200), Mic.PHONE)
        assertNull(got.match)
        assertNull(got.loud)
        assertEquals(1_200, got.ms)
        assertEquals(1f, got.asker!!, 0.0001f)
    }

    @Test
    fun `less than a second of question is not measured`() {
        owner = voice(1f, 0f)
        match.asked(9, said(ME, 960), Mic.PHONE)
        val short = match.measure(said(ME), Mic.PHONE)
        assertNull(short.match)
        assertNull(short.asker)
        assertEquals(960L, short.askerMs)
        match.asked(10, said(ME, 1_000), Mic.PHONE)
        assertNotNull(match.measure(said(ME), Mic.PHONE).match)
    }

    @Test
    fun `replies are measured one by one`() {
        match.asked(9, said(ME), Mic.PHONE)
        assertEquals(0f, match.measure(said(FRIEND, 1_300), Mic.PHONE).match!!, 0.0001f)
        val second = match.measure(said(ME, 900), Mic.PHONE)
        assertEquals(900, second.ms)
        assertEquals(1f, second.match!!, 0.0001f)
        assertEquals(listOf(ME, FRIEND, ME), meter.measured)
    }

    @Test
    fun `nothing is measured without a question or a model`() {
        assertNull(match.measure(said(ME), Mic.PHONE).match)
        val empty = VoiceMatch(worker, { voice(1f, 0f) }) { null }
        empty.asked(9, said(ME), Mic.PHONE)
        val got = empty.measure(said(ME), Mic.PHONE)
        assertNull(got.match)
        assertNull(got.asker)
        assertEquals(2_000, got.ms)
    }

    @Test
    fun `the end of a talk forgets the voice and frees the model`() {
        match.asked(9, said(ME), Mic.PHONE)
        assertEquals(1f, match.measure(said(ME), Mic.PHONE).match!!, 0.0001f)
        match.forget()
        assertNull(match.measure(said(ME), Mic.PHONE).match)
        worker.submit {}.get()
        assertEquals(1, meter.closed)
        match.asked(9, said(FRIEND), Mic.PHONE)
        assertEquals(1f, match.measure(said(FRIEND), Mic.PHONE).match!!, 0.0001f)
        assertEquals(2, loads)
    }

    @Test
    fun `it can be asked from the thread that measures`() {
        assertNotNull(worker.submit<FloatArray?> { match.print(ShortArray(32_000) { ME }) }.get())
    }

    companion object {
        private const val ME: Short = 100
        private const val FRIEND: Short = 200
        private const val MIXED: Short = 300
    }
}
