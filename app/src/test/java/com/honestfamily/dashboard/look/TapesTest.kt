package com.honestfamily.dashboard.look

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.text.SimpleDateFormat
import java.util.Locale

class TapesTest {
    private fun time(text: String): Long = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).parse("2026-12-24 $text")!!.time

    private fun call(id: Long, at: String, sec: Long, phone: String = "01012345678", name: String? = null, way: String = Ask.IN, ringing: Long = 0) =
        Call(id, phone, name, way, time(at), sec, time(at) + (sec + ringing) * 1000)

    private fun tape(id: Long, file: String, sec: Long = 60, saved: String = "23:00:00") =
        Tape(id, file, Tape.startOf(file, time(saved), sec * 1000), sec, 1_000, time(saved))

    @Test
    fun `the name of the file says who and when`() {
        val named = tape(1, "통화 녹음 김휘균 대리_261224_140312.m4a")
        assertEquals("김휘균 대리", named.name)
        assertNull(named.phone)
        assertEquals(time("14:03:12"), named.at)
        val numbered = tape(2, "통화 녹음 010-1234-5678_261224_140312.m4a")
        assertEquals("01012345678", numbered.phone)
        assertNull(numbered.name)
        assertEquals(time("22:59:00"), tape(3, "녹음.m4a").at)
    }

    @Test
    fun `a recording goes with the call it was made in`() {
        val calls = listOf(call(1, "14:00:00", 300), call(2, "14:03:00", 230, ringing = 12), call(3, "15:00:00", 40, phone = "0212345678"))
        val tapes = listOf(tape(10, "통화 녹음 01012345678_261224_140312.m4a", 228), tape(11, "통화 녹음 0212345678_261224_150003.m4a", 38))
        val pairs = Tapes.pair(tapes, calls)
        assertEquals(2L, pairs[10]?.id)
        assertEquals(3L, pairs[11]?.id)
        val byCall = Tapes.byCall(tapes, calls)
        assertEquals(setOf(2L, 3L), byCall.keys)
        assertEquals(10L, byCall[2]?.id)
    }

    @Test
    fun `the name wins over the nearest call`() {
        val calls = listOf(call(1, "14:00:00", 600, name = "박소율"), call(2, "14:03:10", 60, phone = "01099990000", name = "김휘균 대리"))
        assertEquals(1L, Tapes.pair(listOf(tape(5, "통화 녹음 박소율_261224_140312.m4a")), calls)[5]?.id)
        assertEquals(2L, Tapes.pair(listOf(tape(6, "통화 녹음 김휘균_261224_140312.m4a")), calls)[6]?.id)
    }

    @Test
    fun `missed calls and faraway calls have no recording`() {
        val calls = listOf(call(1, "14:00:00", 0, way = Ask.MISSED), call(2, "09:00:00", 60), call(3, "14:03:00", 0, way = Ask.OUT))
        assertTrue(Tapes.pair(listOf(tape(5, "통화 녹음 01012345678_261224_140312.m4a")), calls).isEmpty())
        assertTrue(Tapes.byCall(emptyList(), calls).isEmpty())
    }

    @Test
    fun `two recordings of one call give the longer one`() {
        val calls = listOf(call(1, "14:00:00", 600))
        val tapes = listOf(tape(5, "통화 녹음 01012345678_261224_140005.m4a", 20), tape(6, "통화 녹음 01012345678_261224_140100.m4a", 500))
        assertEquals(6L, Tapes.byCall(tapes, calls)[1]?.id)
    }

    @Test
    fun `a call and its recording tell the company`() {
        val one = call(1, "14:00:00", 60, name = "정민수")
        val made = tape(5, "통화 녹음 정민수_261224_140002.m4a")
        assertEquals("가온테크 과장", Answers.call(one, "정민수", "가온테크 과장", null, made).getString("org"))
        assertEquals("가온테크 과장", Answers.tape(made, one, "정민수", "가온테크 과장", null).getString("org"))
        assertTrue(Answers.call(one, null, null, null, null).let { it.has("org") && it.isNull("org") })
        assertTrue(Answers.tape(made, null, null, null, null).let { it.has("org") && it.isNull("org") })
    }

    @Test
    fun `why there is no recording`() {
        val now = time("14:10:00")
        val just = call(1, "14:05:00", 280)
        val old = call(2, "10:00:00", 280)
        assertEquals(Tapes.WRITING, Tapes.why(just, now, 5, 3))
        assertEquals(Tapes.WRITING, Tapes.why(just, now, 1, 0))
        assertEquals(Tapes.OFF, Tapes.why(just, now, 3, 0))
        assertEquals(Tapes.OFF, Tapes.why(old, now, 9, 0))
        assertEquals(Tapes.NONE, Tapes.why(old, now, 9, 1))
        assertEquals(Tapes.NONE, Tapes.why(old, now, 2, 0))
        assertEquals(Tapes.NONE, Tapes.why(null, now, 0, 0))
        assertEquals(Tapes.OFF, Tapes.why(null, now, 4, 0))
        assertTrue(Tapes.fresh(just, now))
        assertFalse(Tapes.fresh(old, now))
    }
}
