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
    private val meter = FakeMeter(
        mapOf(ME to voice(1f, 0f), FRIEND to voice(0f, 1f), MIXED to voice(0.6f, 0.8f), CLOSE to voice(0.8f, 0.6f), ALMOST to voice(0.68f, 0.7332f))
    )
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

    private fun ask(change: Long, sound: VoicedSound, by: Mic = Mic.PHONE) {
        match.heard(by) { sound }
        match.asked(change)
    }

    @Test
    fun `every sentence is measured against the learned voice at once`() {
        owner = voice(1f, 0f)
        val own = match.heard(Mic.EARPHONE) { said(CLOSE, 2_400) }!!.get()!!
        assertEquals(0.8f, own.match, 0.0001f)
        assertEquals(2_400L, own.ms)
        assertEquals(mapOf("own_match" to own.match.toString(), "match_ms" to "2400", "mic" to "earphone"), own.fields)
        assertNull(match.heard(Mic.PHONE) { said(ME, 900) }!!.get())
        assertEquals(listOf(CLOSE), meter.measured)
    }

    @Test
    fun `a sentence measured ahead is not measured again`() {
        owner = voice(1f, 0f)
        val ahead = match.ahead(Mic.PHONE, said(CLOSE, 2_000))!!
        assertEquals(0.8f, ahead.own.get()!!.match, 0.0001f)
        assertTrue(ahead.fits(said(CLOSE, 2_000)))
        assertTrue(ahead.fits(said(CLOSE, 2_090)))
        assertFalse(ahead.fits(said(CLOSE, 2_200)))
        assertFalse(ahead.fits(said(CLOSE, 1_900)))
        assertEquals(2_000L, match.heard(Mic.PHONE, ahead) { said(CLOSE, 2_090) }!!.get()!!.ms)
        match.asked(9)
        assertEquals(1f, match.measure(said(ME, 1_300), Mic.PHONE).own!!, 0.0001f)
        assertEquals(listOf(CLOSE, ME), meter.measured)
    }

    @Test
    fun `measuring ahead leaves nothing behind when the words went on`() {
        owner = voice(1f, 0f)
        match.ahead(Mic.PHONE, said(ME, 2_000))!!.own.get()
        ask(9, said(FRIEND, 1_200))
        assertEquals(1_200L, match.measure(said(ME, 1_300), Mic.PHONE).askerMs)
    }

    @Test
    fun `without a learned voice nothing is measured ahead`() {
        assertNull(match.ahead(Mic.PHONE, said(ME)))
        assertEquals(0, loads)
    }

    @Test
    fun `without a learned voice a sentence is not measured`() {
        assertNull(match.heard(Mic.PHONE) { said(ME) })
        assertEquals(0, loads)
    }

    @Test
    fun `without a learned voice the reply is measured against the question only`() {
        ask(9, said(ME))
        val got = match.measure(said(MIXED), Mic.PHONE)
        assertEquals(0.6f, got.match!!, 0.0001f)
        assertEquals(2_000, got.ms)
        assertNull(got.own)
        assertNull(got.asker)
        assertEquals(2_000L, got.askerMs)
        assertFalse(got.learned)
    }

    @Test
    fun `without a learned voice earlier words are not looked at`() {
        match.heard(Mic.PHONE) { said(ME, 5_000) }
        ask(9, said(FRIEND))
        assertEquals(0f, match.measure(said(ME), Mic.PHONE).match!!, 0.0001f)
        assertEquals(listOf(FRIEND, ME), meter.measured)
    }

    @Test
    fun `a learned voice is added to the question`() {
        owner = voice(1f, 0f)
        ask(9, said(MIXED))
        val got = match.measure(said(ME), Mic.PHONE)
        assertEquals(1.6f / sqrt(1.6f * 1.6f + 0.8f * 0.8f), got.match!!, 0.0001f)
        assertEquals(0.6f, got.asker!!, 0.0001f)
        assertTrue(got.learned)
    }

    @Test
    fun `the reply is also measured against the learned voice alone`() {
        owner = voice(1f, 0f)
        ask(9, said(CLOSE, 3_000))
        val got = match.measure(said(MIXED, 1_300), Mic.PHONE)
        assertEquals(0.6f, got.own!!, 0.0001f)
        assertEquals((1.8f * 0.6f + 0.6f * 0.8f) / sqrt(1.8f * 1.8f + 0.6f * 0.6f), got.match!!, 0.0001f)
        assertEquals(listOf(CLOSE, MIXED), meter.measured)
    }

    @Test
    fun `asking the same thing again keeps the words that asked for it`() {
        ask(9, said(ME))
        ask(9, said(FRIEND))
        assertEquals(1f, match.measure(said(ME), Mic.PHONE).match!!, 0.0001f)
        ask(10, said(FRIEND))
        assertEquals(0f, match.measure(said(ME), Mic.PHONE).match!!, 0.0001f)
    }

    @Test
    fun `a reply through another microphone stands against the learned voice alone`() {
        owner = voice(1f, 0f)
        ask(9, said(ME), Mic.EARPHONE)
        val got = match.measure(said(ME, 1_200), Mic.PHONE)
        assertNull(got.match)
        assertNull(got.loud)
        assertNull(got.asker)
        assertNull(got.askerMs)
        assertEquals(1_200, got.ms)
        assertEquals(1f, got.own!!, 0.0001f)
    }

    @Test
    fun `less than a second of question is not measured and the reply stands against the learned voice alone`() {
        owner = voice(1f, 0f)
        ask(9, said(ME, 960))
        val short = match.measure(said(MIXED, 900), Mic.PHONE)
        assertNull(short.match)
        assertEquals(0.6f, short.own!!, 0.0001f)
        assertNull(short.asker)
        assertEquals(960L, short.askerMs)
        ask(10, said(ME, 1_000))
        assertNotNull(match.measure(said(ME), Mic.PHONE).asker)
        match.forget()
        owner = null
        ask(9, said(ME, 960))
        assertNull(match.measure(said(ME, 900), Mic.PHONE).match)
    }

    @Test
    fun `a short order after a clear call is backed by the call`() {
        owner = voice(1f, 0f)
        match.heard(Mic.PHONE) { said(ME, 1_056) }
        ask(9, said(ME, 700))
        val got = match.measure(said(ME, 1_300), Mic.PHONE)
        assertEquals(1f, got.match!!, 0.0001f)
        assertEquals(1f, got.asker!!, 0.0001f)
        assertEquals(1_056L, got.askerMs)
    }

    @Test
    fun `someone who speaks in between does not lock the owner out`() {
        owner = voice(1f, 0f)
        match.heard(Mic.PHONE) { said(ME, 2_400) }
        ask(9, said(FRIEND, 4_000))
        val got = match.measure(said(ME, 1_300), Mic.PHONE)
        assertEquals(1f, got.match!!, 0.0001f)
        assertEquals(1f, got.asker!!, 0.0001f)
        assertEquals(2_400L, got.askerMs)
    }

    @Test
    fun `someone who orders and agrees fails, with or without the owner's call before`() {
        owner = voice(1f, 0f)
        ask(9, said(FRIEND, 3_000))
        val alone = match.measure(said(FRIEND, 1_300), Mic.PHONE)
        assertEquals(0f, alone.asker!!, 0.0001f)
        match.forget()
        match.heard(Mic.PHONE) { said(ME, 1_100) }
        ask(9, said(FRIEND, 3_000))
        val called = match.measure(said(FRIEND, 1_300), Mic.PHONE)
        assertEquals(1f, called.asker!!, 0.0001f)
        assertEquals(0f, called.match!!, 0.0001f)
    }

    @Test
    fun `the longest of the owner's own words is used and nothing is joined`() {
        owner = voice(1f, 0f)
        match.heard(Mic.PHONE) { said(ME, 1_100) }
        match.heard(Mic.PHONE) { said(CLOSE, 3_000) }
        match.heard(Mic.PHONE) { said(ME, 1_800) }
        ask(9, said(MIXED, 6_000))
        val got = match.measure(said(ME, 1_300), Mic.PHONE)
        assertEquals(3_000L, got.askerMs)
        assertEquals(0.8f, got.asker!!, 0.0001f)
    }

    @Test
    fun `each length has its own limit`() {
        owner = voice(1f, 0f)
        for ((ms, who, kept) in listOf(Triple(1_000, ALMOST, true), Triple(1_600, ALMOST, false), Triple(2_600, ALMOST, false), Triple(990, ME, false))) {
            match.heard(Mic.PHONE) { said(who, ms) }
            ask(9, said(FRIEND, 1_200))
            val got = match.measure(said(ME, 1_300), Mic.PHONE)
            assertEquals("$ms", if (kept) ms.toLong() else 1_200L, got.askerMs)
            match.forget()
        }
    }

    @Test
    fun `words heard by the other microphone do not count`() {
        owner = voice(1f, 0f)
        match.heard(Mic.EARPHONE) { said(ME, 3_000) }
        ask(9, said(FRIEND, 2_000))
        val got = match.measure(said(ME, 1_300), Mic.PHONE)
        assertEquals(2_000L, got.askerMs)
        assertEquals(0f, got.asker!!, 0.0001f)
        match.forget()
        match.heard(Mic.PHONE) { said(ME, 1_200) }
        ask(9, said(ME, 3_000), Mic.EARPHONE)
        val back = match.measure(said(ME, 1_300), Mic.PHONE)
        assertEquals(1_200L, back.askerMs)
        assertEquals(1f, back.match!!, 0.0001f)
    }

    @Test
    fun `with nothing usable the last order is used as before`() {
        owner = voice(1f, 0f)
        match.heard(Mic.PHONE) { said(ME, 800) }
        match.heard(Mic.PHONE) { said(MIXED, 4_000) }
        ask(9, said(MIXED, 1_500))
        val got = match.measure(said(ME, 1_300), Mic.PHONE)
        assertEquals(1_500L, got.askerMs)
        assertEquals(0.6f, got.asker!!, 0.0001f)
        assertNotNull(got.match)
    }

    @Test
    fun `an earlier reply can back the next one but never itself`() {
        owner = voice(1f, 0f)
        ask(9, said(ME, 700))
        val first = match.measure(said(ME, 1_300), Mic.PHONE)
        assertNull(first.match)
        assertEquals(1f, first.own!!, 0.0001f)
        assertNull(first.asker)
        assertEquals(700L, first.askerMs)
        val second = match.measure(said(ME, 1_100), Mic.PHONE)
        assertEquals(1f, second.match!!, 0.0001f)
        assertEquals(1_300L, second.askerMs)
    }

    @Test
    fun `someone else's reply backs nobody`() {
        owner = voice(1f, 0f)
        ask(9, said(ME, 700))
        assertEquals(0f, match.measure(said(FRIEND, 1_300), Mic.PHONE).own!!, 0.0001f)
        val second = match.measure(said(ME, 1_100), Mic.PHONE)
        assertNull(second.match)
        assertNull(second.asker)
        assertEquals(1f, second.own!!, 0.0001f)
    }

    @Test
    fun `replies are measured one by one`() {
        ask(9, said(ME))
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
        empty.heard(Mic.PHONE) { said(ME) }
        empty.asked(9)
        val got = empty.measure(said(ME), Mic.PHONE)
        assertNull(got.match)
        assertNull(got.own)
        assertNull(got.asker)
        assertEquals(2_000, got.ms)
    }

    @Test
    fun `the end of a talk forgets the voice and frees the model`() {
        owner = voice(1f, 0f)
        ask(9, said(ME, 3_000))
        assertEquals(1f, match.measure(said(ME), Mic.PHONE).match!!, 0.0001f)
        match.forget()
        assertNull(match.measure(said(ME), Mic.PHONE).match)
        worker.submit {}.get()
        assertEquals(1, meter.closed)
        match.forget()
        ask(9, said(FRIEND))
        assertEquals(2_000L, match.measure(said(FRIEND), Mic.PHONE).askerMs)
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
        private const val CLOSE: Short = 400
        private const val ALMOST: Short = 500
    }
}
