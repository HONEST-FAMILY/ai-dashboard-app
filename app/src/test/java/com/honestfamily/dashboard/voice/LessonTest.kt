package com.honestfamily.dashboard.voice

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.CompletableFuture

class LessonTest {
    private fun voice(who: Short): FloatArray? = when (who) {
        ME -> FloatArray(VoicePrint.SIZE).also { it[0] = 1f }
        OTHER -> FloatArray(VoicePrint.SIZE).also { it[1] = 1f }
        else -> null
    }

    private fun lesson(vararg parts: Lesson.Part) =
        Lesson(parts.toList()) { sound -> CompletableFuture.completedFuture(voice(sound.pcm[0])) }

    private fun said(who: Short, ms: Int = 3_000) = VoicedSound().apply { keep(ShortArray(ms * 16) { who }, ms * 16) }

    @Test
    fun `six sentences of one person make a voice`() {
        val lesson = lesson(Lesson.Part(6))
        (0..5).forEach {
            assertEquals(it, lesson.line)
            lesson.hear(said(ME))
            assertEquals(Lesson.Note.NONE, lesson.note)
        }
        assertNull(lesson.line)
        assertNull(lesson.voices)
        lesson.check()
        assertArrayEquals(voice(ME), lesson.voices!!.single(), 0.0001f)
        assertEquals(6, lesson.tries)
        assertFalse(lesson.hopeless)
    }

    @Test
    fun `a short sentence is read again`() {
        val lesson = lesson(Lesson.Part(6))
        lesson.hear(said(ME, 1_984))
        assertEquals(0, lesson.line)
        assertEquals(Lesson.Note.SHORT, lesson.note)
        lesson.hear(said(ME, 2_000))
        assertEquals(1, lesson.line)
        assertEquals(Lesson.Note.NONE, lesson.note)
    }

    @Test
    fun `a sentence that did not end is read again`() {
        val lesson = lesson(Lesson.Part(6))
        lesson.hear(said(ME, 20_000), false)
        assertEquals(0, lesson.line)
        assertEquals(Lesson.Note.MIXED, lesson.note)
    }

    @Test
    fun `only the sentence of another voice is read again`() {
        val lesson = lesson(Lesson.Part(6))
        listOf(ME, ME, OTHER, ME, ME, ME).forEach { lesson.hear(said(it)) }
        lesson.check()
        assertNull(lesson.voices)
        assertEquals(2, lesson.line)
        assertEquals(Lesson.Note.MIXED, lesson.note)
        lesson.hear(said(ME))
        lesson.check()
        assertArrayEquals(voice(ME), lesson.voices!!.single(), 0.0001f)
        assertEquals(7, lesson.tries)
    }

    @Test
    fun `two wrong sentences are read one after the other`() {
        val lesson = lesson(Lesson.Part(6))
        listOf(ME, OTHER, ME, ME, 7, ME).forEach { lesson.hear(said(it.toShort())) }
        lesson.check()
        assertEquals(1, lesson.line)
        lesson.hear(said(ME))
        assertEquals(4, lesson.line)
        assertEquals(Lesson.Note.MIXED, lesson.note)
        lesson.hear(said(ME))
        assertEquals(Lesson.Note.NONE, lesson.note)
        lesson.check()
        assertEquals(1, lesson.voices!!.size)
    }

    @Test
    fun `three times nothing ends it`() {
        val lesson = lesson(Lesson.Part(6))
        repeat(2) { lesson.hear(null) }
        assertEquals(Lesson.Note.SILENT, lesson.note)
        assertFalse(lesson.hopeless)
        lesson.hear(said(ME))
        repeat(2) { lesson.hear(null) }
        assertFalse(lesson.hopeless)
        lesson.hear(null)
        assertTrue(lesson.hopeless)
    }

    @Test
    fun `without a model it ends instead of asking forever`() {
        val lesson = lesson(Lesson.Part(6))
        repeat(6) { lesson.hear(said(7)) }
        lesson.check()
        assertTrue(lesson.hopeless)
        assertNull(lesson.voices)
    }

    @Test
    fun `it does not go on forever`() {
        val lesson = lesson(Lesson.Part(6))
        repeat(30) { lesson.hear(said(ME, 500)) }
        assertTrue(lesson.hopeless)
    }

    @Test
    fun `a second part has its own lengths and its own voice`() {
        val lesson = lesson(Lesson.Part(2), Lesson.Part(3, 600, 0.4f))
        lesson.hear(said(ME))
        lesson.hear(said(ME))
        repeat(2) { lesson.hear(said(OTHER, 700)) }
        lesson.hear(said(OTHER, 500))
        assertEquals(4, lesson.line)
        assertEquals(Lesson.Note.SHORT, lesson.note)
        lesson.hear(said(OTHER, 700))
        lesson.check()
        assertArrayEquals(voice(ME), lesson.voices!![0], 0.0001f)
        assertArrayEquals(voice(OTHER), lesson.voices!![1], 0.0001f)
    }

    companion object {
        private const val ME: Short = 1
        private const val OTHER: Short = 2
    }
}
