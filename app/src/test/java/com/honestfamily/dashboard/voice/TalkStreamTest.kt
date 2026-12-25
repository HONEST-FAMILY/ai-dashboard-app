package com.honestfamily.dashboard.voice

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.IOException
import java.io.InputStream

class TalkStreamTest {
    private class Drops(private val bytes: ByteArray, private val size: Int, private val breaksAt: Int = Int.MAX_VALUE) : InputStream() {
        private var at = 0

        override fun read(): Int = if (at < bytes.size) bytes[at++].toInt() and 0xFF else -1

        override fun read(into: ByteArray, from: Int, length: Int): Int {
            if (at >= breaksAt) throw IOException("gone")
            if (at >= bytes.size) return -1
            val count = minOf(size, length, bytes.size - at)
            System.arraycopy(bytes, at, into, from, count)
            at += count
            return count
        }
    }

    private val words = """{"data":{"id":7,"say":"오늘은 2개예요.","voice":true}}"""
    private val sound = ShortArray(9_000) { (it * 37 % 65_536 - 32_768).toShort() }
    private val pcm = ByteArray(sound.size * 2) { at -> (if (at % 2 == 0) sound[at / 2].toInt() else sound[at / 2].toInt() shr 8).toByte() }

    private fun SpeechFeed.all(): ShortArray = ShortArray(total).also { take(it) }

    @Test
    fun `the first line is the answer and the rest is its sound`() {
        listOf(1, 3, 61, 1_000, 4_096, 100_000).forEach { size ->
            val stream = TalkStream(Drops("$words\n".toByteArray() + pcm, size))
            assertEquals(words, stream.line())
            val feed = SpeechFeed()
            stream.pour(feed)
            assertTrue(feed.whole)
            assertArrayEquals(sound, feed.all())
        }
    }

    @Test
    fun `an answer without a sound ends empty`() {
        listOf("$words\n", words).forEach {
            val stream = TalkStream(ByteArrayInputStream(it.toByteArray()))
            assertEquals(words, stream.line())
            val feed = SpeechFeed()
            stream.pour(feed)
            assertTrue(feed.ended)
            assertFalse(feed.whole)
            assertEquals(0, feed.total)
        }
    }

    @Test
    fun `a sound that breaks off is not a whole one`() {
        val stream = TalkStream(Drops("$words\n".toByteArray() + pcm, 1_000, 8_000))
        assertEquals(words, stream.line())
        val feed = SpeechFeed()
        val broken = runCatching { stream.pour(feed) }
        assertTrue(broken.exceptionOrNull() is IOException)
        assertTrue(feed.ended)
        assertFalse(feed.whole)
        assertTrue(feed.total in 3_000..4_000)
    }

    @Test
    fun `a sound nobody wants any more is not read to the end`() {
        val stream = TalkStream(Drops(pcm, 100))
        val feed = SpeechFeed().apply { leave() }
        stream.pour(feed)
        assertTrue(feed.ended)
        assertFalse(feed.whole)
        assertEquals(0, feed.total)
    }
}
