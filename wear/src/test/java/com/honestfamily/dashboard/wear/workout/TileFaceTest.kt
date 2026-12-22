package com.honestfamily.dashboard.wear.workout

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TileFaceTest {
    private val today = "2026-12-22"

    @Test
    fun workoutShowsTitleAndLeftCount() {
        val doc = Doc(today, Sample.STRENGTH, "근력 A", Sample.strength)
        val face = TileFace.of(Home.Work(doc), today)
        assertEquals("오늘 운동", face.top)
        assertEquals(doc.title, face.title)
        assertEquals("남은 ${doc.board.left.size}개", face.line)
        assertEquals(0f, face.share)
        assertEquals("시작하기", face.button)
    }

    @Test
    fun startedWorkoutSaysGoOn() {
        val doc = Doc(today, Sample.STRENGTH, "근력 A", Sample.strength)
        val live = LiveState(checks = mapOf(doc.board.next!!.key to Check(true, 10)))
        val face = TileFace.of(Home.Work(doc.copy(live = live)), today)
        assertEquals("이어서 하기", face.button)
        assertTrue(face.share!! > 0f)
    }

    @Test
    fun restDayShowsNextWorkout() {
        val face = TileFace.of(Home.Rest(NextDay("2026-12-23", "weekday_cardio", "심폐"), false), today)
        assertEquals("쉬는 날", face.title)
        assertEquals("다음 내일 12/23(수)\n심폐", face.line)
        assertNull(face.share)
    }

    @Test
    fun nextMidnightIsKorean() {
        val noon = 1766372400000L
        assertEquals("2025-12-22", Day.of(noon))
        assertEquals(12 * 3600_000L + 2000, Day.untilNext(noon))
        assertEquals("2025-12-23", Day.of(noon + Day.untilNext(noon)))
    }
}
