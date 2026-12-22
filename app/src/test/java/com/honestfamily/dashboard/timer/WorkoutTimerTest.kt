package com.honestfamily.dashboard.timer

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class WorkoutTimerTest {
    private val t = 1_000_000L
    private val queue = """[{"key":"leg_press#2","text":"레그프레스 2/3 · 105kg × 10회","rest_sec":120},{"key":"leg_press#3","text":"레그프레스 3/3 · 105kg × 10회","rest_sec":90},{"key":"stretch#1","text":"정리 스트레칭","rest_sec":0}]"""
    private val rest = WorkoutTimer.parse("""{"id":"a","kind":"rest","startedAt":$t,"endsAt":${t + 60000},"next":"레그프레스 2/3 · 105kg × 10회","key":"leg_press#1","date":"2026-12-22","slot":"weekday_strength","queue":$queue}""")!!
    private val parts = WorkoutTimer.parse("""{"id":"b","kind":"phases","startedAt":$t,"name":"계단 인터벌","next":"정리","phases":[{"key":"s#1","label":"강하게","seconds":240,"level":8,"heart":"158~177"},{"key":"s#2","label":"가볍게","seconds":180,"level":null,"heart":null}]}""")!!

    @Test
    fun restIsKeptByItsEndTime() {
        assertEquals(t + 60000, rest.endsAt)
        assertEquals("쉬는 시간", rest.view(t + 100).title)
        assertEquals("다음: 레그프레스 2/3 · 105kg × 10회", rest.view(t + 100).detail)
        assertTrue(rest.view(t + 60000).finished)
        assertEquals("쉬는 시간 끝, 시작하세요", rest.view(t + 60000).title)
    }

    @Test
    fun fiveSecondsEitherWayNeverGoesBeforeNow() {
        assertEquals(t + 65000, rest.adjusted(5, t).endsAt)
        assertEquals(t + 55000, rest.adjusted(-5, t).endsAt)
        assertEquals(t + 58000, rest.adjusted(-5, t + 58000).endsAt)
        assertSame(rest, rest.adjusted(5, t + 60000))
        assertSame(parts, parts.adjusted(5, t))
        assertEquals(t + 65000, WorkoutTimer.parse(rest.adjusted(5, t).json().toString())!!.endsAt)
    }

    @Test
    fun partsFollowEachOther() {
        assertEquals(listOf(t + 240000, t + 420000), parts.ends)
        val first = parts.view(t + 1000)
        assertEquals("강하게 · 레벨 8", first.title)
        assertEquals("심박 158~177 · 다음: 가볍게", first.detail)
        val second = parts.view(t + 240000)
        assertEquals(1, second.part)
        assertEquals("가볍게", second.title)
        assertEquals("다음: 정리", second.detail)
        assertEquals("계단 인터벌 끝", parts.view(t + 420000).title)
    }

    @Test
    fun doneFromTheNoticeStartsTheNextRest() {
        val next = WorkoutTimer.afterSet(rest.queue, rest.date, rest.slot, t)!!
        assertEquals(t + 120000, next.endsAt)
        assertEquals("레그프레스 3/3 · 105kg × 10회", next.next)
        assertEquals(listOf("leg_press#3", "stretch#1"), next.queue.map { it.key })
        assertEquals("2026-12-22", next.date)
        val last = WorkoutTimer.afterSet(next.queue, next.date, next.slot, t)!!
        assertEquals(listOf("stretch#1"), last.queue.map { it.key })
        assertNull(WorkoutTimer.afterSet(last.queue, last.date, last.slot, t))
        assertNull(WorkoutTimer.afterSet(emptyList(), null, null, t))
    }

    @Test
    fun oneTapChecksOneSetOnly() {
        val turn = Turn("2026-12-22", "weekday_strength", rest.queue)
        assertTrue(turn.accepts("leg_press#2", 60_000))
        assertTrue(turn.accepts(null, 60_000))
        assertFalse(turn.accepts("leg_press#1", 60_000))
        assertFalse(turn.accepts("leg_press#2", 300))
        assertFalse(turn.copy(queue = emptyList()).accepts("leg_press#2", 60_000))
    }

    @Test
    fun brokenTextIsIgnored() {
        assertNull(WorkoutTimer.parse(null))
        assertNull(WorkoutTimer.parse("{}"))
        assertNull(WorkoutTimer.parse("""{"id":"x","kind":"phases","startedAt":1,"phases":[]}"""))
        assertEquals("a", JSONObject(rest.json().toString()).getString("id"))
    }

    @Test
    fun beepsSitExactlyOnTheLastFiveSeconds() {
        val samples = CountdownTone.samples()
        val loud = { ms: Int -> (0 until CountdownTone.frames(20)).maxOf { abs(samples[CountdownTone.frames(ms) + it].toInt()) } }
        assertEquals(0, loud(0))
        for (i in 0 until 5) {
            assertTrue(loud(CountdownTone.LEAD_MS + i * 1000 + 30) > 15000)
            assertEquals(0, loud(CountdownTone.LEAD_MS + i * 1000 + 400))
        }
        assertTrue(loud(CountdownTone.BEFORE_END_MS + 300) > 15000)
        assertEquals(0, CountdownTone.skipFrames(9000))
        assertEquals(CountdownTone.frames(CountdownTone.BEFORE_END_MS - 3000), CountdownTone.skipFrames(3000))
        assertEquals(CountdownTone.frames(CountdownTone.BEFORE_END_MS), CountdownTone.skipFrames(0))
    }
}
