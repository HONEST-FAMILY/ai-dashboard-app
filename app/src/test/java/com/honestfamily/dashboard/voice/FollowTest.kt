package com.honestfamily.dashboard.voice

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FollowTest {
    private fun Follow.feed(frames: Int, chance: Float, loudness: Double = 1_000.0): Boolean? {
        repeat(frames) { push(chance, loudness) }
        return joined
    }

    @Test
    fun `words said in one breath with the call are joined`() {
        val follow = Follow(500.0)
        assertNull(follow.feed(10, 0.9f))
        assertEquals(true, follow.feed(1, 0.9f))
        assertFalse(follow.paused)
    }

    @Test
    fun `words that come within half a second are joined from where the call ended`() {
        val follow = Follow(500.0)
        assertNull(follow.feed(4, 0.9f))
        assertNull(follow.feed(12, 0.03f))
        assertEquals(true, follow.feed(4, 0.95f))
        assertTrue(follow.paused)
        assertEquals(128L, follow.endedMs)
    }

    @Test
    fun `words that begin just before the half second are waited for`() {
        val follow = Follow(500.0)
        follow.feed(4, 0.9f)
        assertNull(follow.feed(15, 0.03f))
        assertNull(follow.feed(3, 0.9f))
        assertEquals(true, follow.feed(1, 0.9f))
    }

    @Test
    fun `half a second of quiet after the call is enough to know`() {
        val follow = Follow(500.0)
        follow.feed(4, 0.9f)
        assertNull(follow.feed(15, 0.03f))
        assertEquals(false, follow.feed(1, 0.03f))
        assertEquals(false, Follow().also { it.feed(16, 0.03f) }.joined)
    }

    @Test
    fun `the end of the call itself and a click are not words`() {
        val end = Follow(500.0)
        end.feed(6, 0.9f)
        assertEquals(false, end.feed(16, 0.03f))
        val click = Follow(500.0)
        click.feed(6, 0.03f)
        click.feed(3, 0.9f)
        assertEquals(false, click.feed(7, 0.03f))
    }

    @Test
    fun `a television behind the caller is not the caller`() {
        val follow = Follow(500.0)
        follow.feed(4, 0.9f)
        assertEquals(false, follow.feed(23, 0.95f, 250.0))
        assertEquals(true, Follow(0.0).also { it.feed(11, 0.95f, 250.0) }.joined)
    }

    @Test
    fun `it never waits longer than a second and does not change its mind`() {
        val slow = Follow(500.0)
        slow.feed(15, 0.03f)
        repeat(3) {
            slow.feed(1, 0.9f)
            slow.feed(3, 0.1f)
        }
        assertNull(slow.joined)
        assertEquals(false, slow.feed(2, 0.1f))
        assertEquals(false, slow.feed(60, 0.95f))
    }
}
