package com.honestfamily.dashboard.voice

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.Executor

class PiecesTest {
    private val waiting = ArrayDeque<Runnable>()
    private val put = mutableListOf<Pair<Int, ByteArray>>()
    private var kept = true
    private var open = true

    private fun pieces(worker: Executor? = Executor { waiting.add(it) }) = Pieces("s1", worker, { open }) { number, piece ->
        put.add(number to piece)
        kept
    }

    private fun Pieces.add(from: Int, count: Int) = (from until from + count).forEach { add(frame(it)) }

    private fun frame(at: Int) = ByteArray(200 + at % 7) { (at + it).toByte() }

    private fun frames(from: Int, to: Int): ByteArray = (from until to).fold(ByteArray(0)) { all, at -> all + frame(at) }

    private fun settle() {
        while (waiting.isNotEmpty()) waiting.removeFirst().run()
    }

    @Test
    fun `sound goes up in pieces while words are still coming`() {
        val pieces = pieces()
        pieces.add(0, 30)
        settle()
        assertEquals(listOf(0, 1), put.map { it.first })
        assertArrayEquals(frames(0, 12), put[0].second)
        assertArrayEquals(frames(12, 30), put[1].second)
        pieces.add(30, 5)
        settle()
        val parts = pieces.parts()
        assertEquals("s1", parts.soundId)
        assertEquals(2, parts.count)
        assertArrayEquals(frames(30, 35), parts.rest)
        assertArrayEquals(frames(0, 35), parts.whole())
    }

    @Test
    fun `a piece still on its way is sent again with the rest`() {
        val pieces = pieces()
        pieces.add(0, 12)
        settle()
        pieces.add(12, 14)
        val parts = pieces.parts()
        assertEquals(1, parts.count)
        assertArrayEquals(frames(12, 26), parts.rest)
        settle()
        assertEquals(1, parts.count)
        assertArrayEquals(frames(0, 26), parts.whole())
        pieces.add(26, 1)
        assertArrayEquals(frames(0, 26), parts.whole())
    }

    @Test
    fun `everything is sent at once when nothing went up`() {
        val short = pieces().apply { add(0, 8) }.parts()
        assertNull(short.soundId)
        assertArrayEquals(frames(0, 8), short.rest)
        assertArrayEquals(frames(0, 8), short.whole())
        val none = pieces(null).apply { add(0, 40) }.parts()
        assertNull(none.soundId)
        assertArrayEquals(frames(0, 40), none.rest)
        assertTrue(put.isEmpty())
    }

    @Test
    fun `after one failure no more pieces are tried`() {
        val pieces = pieces()
        pieces.add(0, 12)
        settle()
        kept = false
        pieces.add(12, 12)
        settle()
        pieces.add(24, 30)
        settle()
        assertEquals(listOf(0, 1), put.map { it.first })
        val parts = pieces.parts()
        assertEquals(1, parts.count)
        assertArrayEquals(frames(12, 54), parts.rest)
    }

    @Test
    fun `one piece at a time and none after the end`() {
        val pieces = pieces()
        pieces.add(0, 40)
        assertEquals(1, waiting.size)
        pieces.stop()
        settle()
        pieces.add(40, 40)
        settle()
        assertEquals(listOf(0), put.map { it.first })
        assertEquals(1, pieces.parts().count)
    }

    @Test
    fun `it waits until the server is known to take pieces`() {
        open = false
        val pieces = pieces()
        pieces.add(0, 20)
        assertTrue(waiting.isEmpty())
        open = true
        pieces.add(20, 1)
        settle()
        assertArrayEquals(frames(0, 21), put.single().second)
        val refusing = Pieces("s2", { throw java.util.concurrent.RejectedExecutionException() }) { _, _ -> true }
        refusing.add(0, 40)
        assertNull(refusing.parts().soundId)
    }
}
