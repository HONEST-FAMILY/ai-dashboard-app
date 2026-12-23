package com.honestfamily.dashboard.voice

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.concurrent.thread

class SpeechFeedTest {
    private val sound = ShortArray(5_000) { (it * 37 % 65_536 - 32_768).toShort() }

    private val bytes = ByteArray(sound.size * 2) { at ->
        val value = sound[at / 2].toInt()
        if (at % 2 == 0) value.toByte() else (value shr 8).toByte()
    }

    private fun SpeechFeed.everything(): ShortArray {
        val part = ShortArray(333)
        var all = ShortArray(0)
        while (true) {
            val count = take(part)
            if (count == 0) return all
            all += part.copyOf(count)
        }
    }

    @Test
    fun `pieces of any size become the same sound`() {
        listOf(1, 3, 7, 1_000, 1_001, 10_000).forEach { size ->
            val feed = SpeechFeed()
            bytes.toList().chunked(size).forEach { feed.put(it.toByteArray(), it.size) }
            feed.end(true)
            assertTrue(feed.whole)
            assertEquals(sound.size, feed.total)
            assertArrayEquals(sound, feed.everything())
        }
    }

    @Test
    fun `long answers grow`() {
        val feed = SpeechFeed(rate = 100)
        repeat(50) { feed.put(bytes, bytes.size) }
        assertEquals(sound.size * 50, feed.total)
    }

    @Test
    fun `it is ready with enough sound or at the end`() {
        val feed = SpeechFeed(rate = 1_000)
        assertFalse(feed.ready(100))
        feed.put(bytes, 198)
        assertFalse(feed.ready(100))
        feed.put(bytes, 2)
        assertTrue(feed.ready(100))
        assertFalse(feed.ready(200))
        feed.end(false)
        assertTrue(feed.ready(200))
        assertFalse(feed.whole)
        assertTrue(feed.ended)
    }

    @Test
    fun `an empty answer is not a whole one`() {
        val feed = SpeechFeed()
        feed.end(true)
        assertFalse(feed.whole)
        assertEquals(0, feed.total)
    }

    @Test
    fun `waiting ends when sound arrives`() {
        val feed = SpeechFeed(rate = 1_000)
        val began = System.nanoTime()
        thread {
            Thread.sleep(80)
            feed.put(bytes, 400)
        }
        feed.await(100, 5_000)
        assertTrue(feed.ready(100))
        assertTrue((System.nanoTime() - began) / 1_000_000 < 2_000)
        val again = System.nanoTime()
        feed.await(5_000, 60)
        assertTrue((System.nanoTime() - again) / 1_000_000 in 40..1_000)
    }
}
