package com.honestfamily.dashboard.voice

import org.junit.Assert.assertEquals
import org.junit.Test

class SentTest {
    private val day = 24 * 60 * 60_000L

    @Test
    fun `what the server said decides whether a file is sent again`() {
        assertEquals(Sent.DONE, Sent.of(200, 1, 0))
        assertEquals(listOf(Sent.DROPPED, Sent.DROPPED), listOf(409, 410).map { Sent.of(it, 1, 0) })
        assertEquals(listOf(Sent.FAILED, Sent.FAILED, Sent.FAILED), listOf(404, 413, 422).map { Sent.of(it, 1, 0) })
        assertEquals(List(4) { Sent.AGAIN }, listOf(-1, 401, 500, 503).map { Sent.of(it, 30, day - 1) })
    }

    @Test
    fun `it is given up after a day`() {
        assertEquals(Sent.FAILED, Sent.of(503, 2, day))
        assertEquals(Sent.FAILED, Sent.of(-1, 60, day + 1))
        assertEquals(Sent.DONE, Sent.of(200, 60, day + 1))
        assertEquals(Sent.DROPPED, Sent.of(410, 60, day + 1))
    }

    @Test
    fun `a file that is not in the phone is looked for three times`() {
        assertEquals(listOf(Sent.AGAIN, Sent.AGAIN, Sent.FAILED), (1..3).map { Sent.of(VoiceApi.NO_FILE, it, 0) })
    }

    @Test
    fun `a call may be longer than a picture`() {
        assertEquals(200L * 1024 * 1024, Sent.most("recording"))
        assertEquals(50L * 1024 * 1024, Sent.most("photo"))
        assertEquals(50L * 1024 * 1024, Sent.most("file"))
    }
}
