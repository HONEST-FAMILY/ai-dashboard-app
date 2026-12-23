package com.honestfamily.dashboard.voice

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class JoinedRepliesTest {
    private fun sound(ms: Int): VoicedSound = VoicedSound().apply { keep(ShortArray(ms * 16) { 900 }, ms * 16) }

    @Test
    fun `from the second reply on they are joined`() {
        val replies = JoinedReplies()
        assertNull(replies.add(9, sound(320), Mic.PHONE))
        assertEquals(1_600L, replies.add(9, sound(1_280), Mic.PHONE)?.ms)
        assertEquals(1_920L, replies.add(9, sound(320), Mic.PHONE)?.ms)
    }

    @Test
    fun `another question starts from zero`() {
        val replies = JoinedReplies()
        replies.add(9, sound(1_280), Mic.PHONE)
        assertNull(replies.add(10, sound(320), Mic.PHONE))
        assertEquals(640L, replies.add(10, sound(320), Mic.PHONE)?.ms)
    }

    @Test
    fun `another microphone starts from zero`() {
        val replies = JoinedReplies()
        replies.add(9, sound(1_280), Mic.PHONE)
        assertNull(replies.add(9, sound(320), Mic.EARPHONE))
    }

    @Test
    fun `another talk starts from zero`() {
        val replies = JoinedReplies()
        replies.add(9, sound(1_280), Mic.PHONE)
        replies.forget()
        assertNull(replies.add(9, sound(320), Mic.PHONE))
    }
}
