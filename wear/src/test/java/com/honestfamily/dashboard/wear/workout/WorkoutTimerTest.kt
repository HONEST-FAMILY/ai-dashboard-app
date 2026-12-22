package com.honestfamily.dashboard.wear.workout

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Test

class WorkoutTimerTest {

    private val start = Moment(wall = 1_000_000, up = 50_000, boot = 3)
    private val timer = WorkoutTimer.start(true, Sample.strength[1], Sample.TODAY, Sample.STRENGTH, start, 120)

    private fun later(ms: Long, wallJump: Long = 0) = Moment(start.wall + ms + wallJump, start.up + ms, start.boot)

    @Test
    fun countsDown() {
        assertEquals(120_000, timer.left(start))
        assertEquals(90_000, timer.left(later(30_000)))
        assertEquals("1:30", Countdown.clock(timer.left(later(30_000))))
        assertEquals(0.75f, timer.share(90_000), 0.001f)
        assertEquals(1f, timer.share(125_000), 0.001f)
        assertEquals(0f, timer.share(-500), 0.001f)
    }

    @Test
    fun changingTheClockDoesNotMoveTheTimer() {
        assertEquals(90_000, timer.left(later(30_000, wallJump = 3_600_000)))
    }

    @Test
    fun fiveSecondsMoreAndLess() {
        val now = later(30_000)
        assertEquals(95_000, timer.shifted(5000, now).left(now))
        assertEquals(85_000, timer.shifted(-5000, now).left(now))
        assertEquals(120_000, timer.shifted(5000, now).span)
        assertEquals(125_000, timer.shifted(5000, start).span)
    }

    @Test
    fun neverBelowZeroOrPastTheLimit() {
        val now = later(117_000)
        assertEquals(0, timer.shifted(-5000, now).left(now))
        var long = timer
        repeat(2000) { long = long.shifted(5000, start) }
        assertEquals(WorkoutTimer.MAX_LEFT, long.left(start))
    }

    @Test
    fun keepsGoingAfterARestart() {
        val saved = WorkoutTimer.of(JSONObject(timer.toJson().toString()))!!
        assertEquals(timer, saved)
        val rebooted = Moment(wall = start.wall + 40_000, up = 12_000, boot = 4)
        assertEquals(80_000, saved.left(rebooted))
        val again = saved.rebased(rebooted)
        assertEquals(80_000, again.left(rebooted))
        assertEquals(70_000, again.left(Moment(rebooted.wall + 10_000, rebooted.up + 10_000, 4)))
    }

    @Test
    fun knowsWhenItEndedWhileAsleep() {
        val now = later(125_500)
        assertEquals(-5_500, timer.left(now))
        assertEquals(start.wall + 120_000, timer.endedAt(now).wall)
        assertEquals(start.up + 120_000, timer.endedAt(now).up)
    }

    private fun marks(from: Long, change: Map<Long, Long> = emptyMap()): List<Pair<Long, Int>> {
        var now = later(0)
        var running = timer.shifted(from - 120_000, now)
        var last = Countdown.MARKS + 1
        val fired = ArrayList<Pair<Long, Int>>()
        val jumps = change.toSortedMap()
        while (true) {
            val mark = Countdown.mark(running.left(now), last)
            val at = now.up + Countdown.wait(running.left(now), mark)
            val jump = jumps.keys.firstOrNull { start.up + it in now.up..at && start.up + it < at }
            if (jump != null) {
                now = later(jump)
                running = running.shifted(jumps.remove(jump)!!, now)
                last = Countdown.MARKS + 1
                continue
            }
            now = later(at - start.up)
            fired += (now.up - start.up) to mark
            if (mark == 0) return fired
            last = mark
        }
    }

    @Test
    fun beepsOnTheLastFiveSecondsAndAtZero() {
        assertEquals(
            listOf(5_000L to 5, 6_000L to 4, 7_000L to 3, 8_000L to 2, 9_000L to 1, 10_000L to 0),
            marks(10_000),
        )
    }

    @Test
    fun beepsAgainAfterFiveMoreSeconds() {
        val fired = marks(6_000, mapOf(3_500L to 5_000L))
        assertEquals(listOf(5, 4, 3, 5, 4, 3, 2, 1, 0), fired.map { it.second })
        assertEquals(11_000, fired.last().first)
    }

    @Test
    fun jumpsStraightIntoTheCountdown() {
        val fired = marks(20_000, mapOf(12_600L to -5_000L))
        assertEquals(listOf(2, 1, 0), fired.map { it.second })
        assertEquals(15_000, fired.last().first)
    }

    @Test
    fun shortRestStartsBeepingAtOnce() {
        assertEquals(listOf(0L to 5, 1_000L to 4), marks(5_000).take(2))
        assertEquals(listOf(3, 2, 1, 0), marks(3_000).map { it.second })
    }

    @Test
    fun clockTexts() {
        assertEquals("2:00", Countdown.clock(120_000))
        assertEquals("2:00", Countdown.clock(119_001))
        assertEquals("1:59", Countdown.clock(119_000))
        assertEquals("59", Countdown.clock(59_000))
        assertEquals("1", Countdown.clock(1))
        assertEquals("0", Countdown.clock(0))
        assertEquals("0", Countdown.clock(-300))
        assertEquals("20:00", Countdown.clock(1_200_000))
    }
}
