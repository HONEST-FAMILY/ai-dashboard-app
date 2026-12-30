package com.honestfamily.dashboard.wear.workout

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FlowTest {

    private val wall = Sample.at(Sample.TODAY, 9)
    private fun now(ms: Long = 0) = Moment(wall + ms, 1_000_000 + ms, 1)

    private val interval = Sample.phases(
        "interval",
        Triple("워밍업", 480, false), Triple("강하게 1/2", 240, true), Triple("가볍게 1/2", 180, false),
    ) + WorkoutRow("stretch#1", "stretch", title = "스트레칭")

    private fun open(rows: List<WorkoutRow>) =
        Saved().received(Sample.payload(workout = Sample.workout(Sample.STRENGTH, "근력 A", rows)), wall)

    @Test
    fun checkingStartsTheRest() {
        val step = Flow.check(open(Sample.strength), null, "leg_press#1", now())!!
        assertTrue(step.timer!!.rest)
        assertEquals(120_000, step.timer.left(now()))
        assertEquals("leg_press#1", step.timer.key)
    }

    @Test
    fun lastRowHasNoRest() {
        val step = Flow.check(open(Sample.swim("free", "자유형 25m", 1, 30)), null, "free#1", now())!!
        assertNull(step.timer)
        assertTrue(step.saved.doc!!.board.finished)
    }

    @Test
    fun checkingAnotherRowRestartsTheRestForIt() {
        val first = Flow.check(open(Sample.strength), null, "leg_press#1", now())!!
        val second = Flow.check(first.saved, first.timer, "chest_press#1", now(20_000))!!
        assertEquals("chest_press#1", second.timer!!.key)
        assertEquals(90_000, second.timer.left(now(20_000)))
    }

    @Test
    fun sameRowCannotBeCheckedTwice() {
        val first = Flow.check(open(Sample.strength), null, "leg_press#1", now())!!
        assertNull(Flow.check(first.saved, first.timer, "leg_press#1", now(100)))
    }

    @Test
    fun rowWithoutRestStopsTheOldRest() {
        val first = Flow.check(open(Sample.strength), null, "leg_press#1", now())!!
        val second = Flow.check(first.saved, first.timer, "warmup#1", now(1000))!!
        assertNull(second.timer)
    }

    @Test
    fun holdIsCheckedByItselfThenRests() {
        val saved = open(Sample.strength)
        val work = Flow.work(saved, "plank#1", now())!!
        assertFalse(work.rest)
        assertEquals(45_000, work.left(now()))
        val step = Flow.over(saved, work, now(45_020))
        assertTrue(step.saved.doc!!.live.isOn("plank#1"))
        assertTrue(step.timer!!.rest)
        assertEquals(44_980, step.timer.left(now(45_020)))
        assertEquals(wall + 45_000, step.saved.doc.live.checks["plank#1"]!!.at)
    }

    @Test
    fun phasesRunOnByThemselvesWithoutDrift() {
        val saved = open(interval)
        val first = Flow.work(saved, "interval#1", now())!!
        val second = Flow.over(saved, first, now(480_030))
        assertEquals("interval#2", second.timer!!.key)
        assertEquals(239_970, second.timer.left(now(480_030)))
        val third = Flow.over(second.saved, second.timer, now(720_050))
        assertEquals("interval#3", third.timer!!.key)
        val end = Flow.over(third.saved, third.timer, now(900_010))
        assertNull(end.timer)
        assertTrue(end.stopped)
        assertEquals("stretch#1", end.saved.doc!!.board.next!!.key)
    }

    @Test
    fun doneEarlyMovesOnToTheNextPhase() {
        val saved = open(interval)
        val first = Flow.work(saved, "interval#1", now())
        val step = Flow.check(saved, first, "interval#1", now(60_000))!!
        assertEquals("interval#2", step.timer!!.key)
        assertEquals(240_000, step.timer.left(now(60_000)))
    }

    @Test
    fun checkingAPhaseWithoutItsTimerStartsNothing() {
        assertNull(Flow.check(open(interval), null, "interval#1", now())!!.timer)
    }

    @Test
    fun checkingSomethingElseLeavesTheRunningPhaseAlone() {
        val saved = open(interval)
        val first = Flow.work(saved, "interval#1", now())
        val step = Flow.check(saved, first, "stretch#1", now(5_000))!!
        assertEquals(first, step.timer)
    }

    @Test
    fun catchesUpOverSeveralPhasesAfterTheAppWasKilled() {
        val saved = open(interval)
        val first = Flow.work(saved, "interval#1", now())
        val step = Flow.catchUp(saved, first, now(480_000 + 240_000 + 30_000))
        assertEquals("interval#3", step.timer!!.key)
        assertEquals(150_000, step.timer.left(now(750_000)))
        assertEquals(listOf("interval#2", "interval#1"), step.saved.doc!!.board.done.map { it.key })
    }

    @Test
    fun catchesUpAfterAReboot() {
        val rested = Flow.check(open(Sample.strength), null, "leg_press#1", now())!!
        val rebooted = Moment(wall + 70_000, 9_000, 2)
        val step = Flow.catchUp(rested.saved, rested.timer, rebooted)
        assertEquals(50_000, step.timer!!.left(rebooted))
        assertEquals(2, step.timer.boot)
    }

    @Test
    fun oldRestIsForgottenQuietly() {
        val rested = Flow.check(open(Sample.strength), null, "leg_press#1", now())!!
        val late = Flow.catchUp(rested.saved, rested.timer, now(400_000))
        assertNull(late.timer)
        assertFalse(late.stopped)
        assertTrue(Flow.catchUp(rested.saved, rested.timer, now(121_000)).stopped)
    }

    @Test
    fun timerStopsWhenItsWorkoutIsGone() {
        val rested = Flow.check(open(Sample.strength), null, "leg_press#1", now())!!
        val timer = rested.timer!!
        assertTrue(Flow.stands(rested.saved, timer))
        assertTrue(Flow.stands(rested.saved.checked("chest_press#1", true, wall + 5), timer))
        assertFalse(Flow.stands(rested.saved.finished("ok", "id", wall + 10), timer))
        assertFalse(Flow.stands(rested.saved.copy(doc = null), timer))
        assertFalse(Flow.stands(rested.saved.checked("leg_press#1", false, wall + 10), timer))
        assertFalse(Flow.stands(rested.saved.copy(doc = rested.saved.doc!!.copy(slot = Sample.SWIM)), timer))
        assertNull(Flow.over(rested.saved.checked("leg_press#1", false, wall + 10), timer, now(120_000)).timer)
        assertFalse(Flow.over(rested.saved.checked("leg_press#1", false, wall + 10), timer, now(120_000)).stopped)
    }

    @Test
    fun timerKeepsItsWorkoutWhenThePlanChangedWhileTheAppWasGone() {
        val swim = Sample.payload(workout = Sample.workout(Sample.SWIM, "수영", Sample.swim("free", "자유형 25m", 8, 30)), at = wall + 5_000)
        val before = open(interval)
        val timer = Flow.work(before, "interval#1", now())!!
        val back = Saved.of(before.toJson(), swim)
        val during = now(60_000)
        assertTrue(Flow.stands(Flow.catchUp(back.settled(during.wall, true), timer, during).saved, timer))
        val after = now(500_000)
        val step = Flow.catchUp(back.settled(after.wall, true), timer, after)
        assertTrue(step.saved.doc!!.live.isOn("interval#1"))
        assertEquals("interval#2", step.timer!!.key)
        assertEquals(Sample.STRENGTH, step.saved.settled(after.wall).doc!!.slot)
    }

    @Test
    fun workTimerStandsUntilItsRowIsRemoved() {
        val saved = open(Sample.strength).added("x_abcd", Extra("버티기", 1, 0, 30, false, wall), wall)
        val timer = Flow.work(saved, "x_abcd#1", now())!!
        assertTrue(Flow.stands(saved, timer))
        assertTrue(Flow.stands(saved.checked("x_abcd#1", true, wall + 5), timer))
        assertFalse(Flow.stands(saved.removed("x_abcd", wall + 5), timer))
    }

    @Test
    fun timerOfAFinishedWorkoutIsDropped() {
        val rested = Flow.check(open(Sample.strength), null, "leg_press#1", now())!!
        val closed = rested.saved.finished("ok", "id", wall + 10)
        assertNull(Flow.over(closed, rested.timer!!, now(120_000)).timer)
        assertNull(Flow.check(closed, null, "leg_press#2", now(130_000)))
        assertNotNull(rested.timer)
    }
}
