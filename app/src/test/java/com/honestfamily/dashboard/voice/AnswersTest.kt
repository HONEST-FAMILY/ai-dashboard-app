package com.honestfamily.dashboard.voice

import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.locks.LockSupport

class AnswersTest {
    private val worker = Executors.newCachedThreadPool()
    private val early = Early("c1")
    private val plains = AtomicInteger()
    private val closed = AtomicInteger()

    private fun turn(status: String) = VoiceTurn.parse(JSONObject().put("id", 5).put("status", status).put("say", "두 개예요."))!!

    private val good = VoiceApi.Reply(200, turn("done"))
    private val again = VoiceApi.Reply(200, turn("done"))
    private val thinking = VoiceApi.Reply(202, turn("thinking"))
    private val gone = VoiceApi.Reply(409, null, reason = "dropped")
    private val lost = VoiceApi.Reply(VoiceApi.OFFLINE, null)

    private fun later(ms: Long, work: () -> Unit) = worker.execute {
        Thread.sleep(ms)
        work()
    }

    private fun answer(sure: Boolean = true, hungMs: Long = 2_000, plain: () -> VoiceApi.Reply = { again }): VoiceApi.Reply {
        early.closeBy { closed.incrementAndGet() }
        return Answers({ work -> worker.execute(work) }, hungMs, 3_000).of(early, { sure }) {
            plains.incrementAndGet()
            plain()
        }
    }

    @After
    fun stop() {
        worker.shutdownNow()
    }

    @Test
    fun `the answer comes by the request that went ahead`() {
        later(60) { early.come(good) }
        assertSame(good, answer())
        assertEquals(0, plains.get())
        assertFalse(early.over)
    }

    @Test
    fun `words the server could not read or a full limit are answers too`() {
        listOf(VoiceApi.Reply(422, null), VoiceApi.Reply(401, null), VoiceApi.Reply(429, null, Limit("한도"))).forEach { reply ->
            val line = Early("c2").apply { come(reply) }
            assertSame(reply, Answers({ work -> worker.execute(work) }, 500, 500).of(line, { true }) { again })
        }
    }

    @Test
    fun `a request that broke is sent again in the old way`() {
        listOf(gone, lost, VoiceApi.Reply(502, null)).forEach { reply ->
            val line = Early("c3").apply { come(reply) }
            assertTrue(line.broken)
            assertSame(again, Answers({ work -> worker.execute(work) }, 500, 500).of(line, { true }) { again })
        }
    }

    @Test
    fun `when the server did not take the go-ahead the same words are sent again at once`() {
        val began = System.nanoTime()
        assertSame(again, answer(sure = false))
        assertTrue((System.nanoTime() - began) / 1_000_000 < 1_500)
        assertEquals(1, plains.get())
        assertEquals(1, closed.get())
    }

    @Test
    fun `when nothing comes both are waited for and the first good one wins`() {
        later(400) { early.come(good) }
        assertSame(good, answer(hungMs = 150) { LockSupport.parkNanos(2_000_000_000); again })
        assertEquals(1, plains.get())
        assertEquals(0, closed.get())
    }

    @Test
    fun `an answer still being made is taken from the first request`() {
        later(600) { early.come(good) }
        assertSame(good, answer(hungMs = 400) { thinking })
    }

    @Test
    fun `an answer still being made is waited for by asking when the first request is gone`() {
        assertSame(thinking, answer(hungMs = 150) { thinking })
        val line = Early("c4").apply { come(lost) }
        assertSame(thinking, Answers({ work -> worker.execute(work) }, 150, 500).of(line, { true }) { thinking })
    }

    @Test
    fun `without internet it ends as offline`() {
        later(30) { early.come(lost) }
        assertTrue(answer { lost }.offline)
        assertEquals(1, plains.get())
    }

    @Test
    fun `the go-ahead waits until the words are sent`() {
        val line = Early("c5")
        assertFalse(line.awaitSent(30))
        later(50) { line.sent() }
        assertTrue(line.awaitSent(2_000))
        assertTrue(Early("c6").apply { come(lost) }.awaitSent(10))
    }
}
