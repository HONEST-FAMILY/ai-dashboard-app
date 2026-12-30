package com.honestfamily.dashboard.wear.workout

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SavedTest {

    private val morning = Sample.at(Sample.TODAY, 9)

    private fun open(payload: Payload = Sample.payload(), now: Long = morning) = Saved().received(payload, now)

    private fun swim(at: Long, mark: String? = null) =
        Sample.payload(workout = Sample.workout(Sample.SWIM, "수영", Sample.swim("free", "자유형 25m", 8, 30)), at = at, mark = mark)

    private fun Saved.sendHead(server: LiveState): Pair<Saved, LiveState> {
        val op = outbox.head as LiveOp
        val merged = mergeLive(server, op.state)
        val answer = ServerLive(op.date, op.slot, false, merged, emptyList(), emptyList())
        return copy(outbox = outbox.sent(op.id)).received(answer) to merged
    }

    @Test
    fun todaysWorkoutOpensByItself() {
        val saved = open()
        assertEquals(Sample.STRENGTH, saved.doc!!.slot)
        assertEquals("warmup#1", saved.doc.board.next!!.key)
        assertTrue(saved.outbox.empty)
    }

    @Test
    fun checkIsKeptAndQueued() {
        val saved = open().checked("warmup#1", true, morning)
        assertTrue(saved.doc!!.live.isOn("warmup#1"))
        assertEquals(setOf("warmup#1"), saved.outbox.pending(Sample.TODAY, Sample.STRENGTH).checks.keys)
    }

    @Test
    fun undoneCheckAlwaysBeatsTheCheckEvenWithABadClock() {
        val saved = open().checked("warmup#1", true, morning + 5_000).checked("warmup#1", false, morning)
        assertFalse(saved.doc!!.live.isOn("warmup#1"))
        assertEquals(morning + 5_001, saved.doc.live.checks["warmup#1"]!!.at)
    }

    @Test
    fun everythingSurvivesARestart() {
        val payload = Sample.payload()
        val saved = open(payload)
            .checked("warmup#1", true, morning)
            .weighed("leg_press", 110.0, morning + 1)
            .added("x_abcd", Extra("스쿼트", 2, 60, 0, false, morning + 2), morning + 2)
        val back = Saved.of(JSONObject(saved.toJson().toString()), payload)
        assertEquals(saved, back)
        assertEquals("110kg × 10회", back.doc!!.board.row("leg_press#1")!!.amount)
        assertEquals("x_abcd#2", back.doc.board.all.last().key)
    }

    @Test
    fun checksFromThePhoneAppearAndMineStay() {
        val phone = Sample.checks("warmup#1" to morning + 10)
        val saved = open()
            .checked("leg_press#1", true, morning + 20)
            .received(Sample.payload(live = Sample.live(Sample.STRENGTH, phone), at = morning + 30), morning + 30)
        assertEquals(setOf("warmup#1", "leg_press#1"), saved.doc!!.board.done.map { it.key }.toSet())
    }

    @Test
    fun answerToAnOlderSendDoesNotUndoANewerCheck() {
        var saved = open().checked("warmup#1", true, morning)
        saved = saved.copy(outbox = saved.outbox.start(saved.outbox.head!!.id)).checked("leg_press#1", true, morning + 100)
        val (after, server) = saved.sendHead(LiveState())
        assertEquals(setOf("warmup#1"), server.checks.keys)
        assertTrue(after.doc!!.live.isOn("leg_press#1"))
        assertEquals(setOf("leg_press#1"), after.outbox.pending(Sample.TODAY, Sample.STRENGTH).checks.keys)
    }

    @Test
    fun wholeWorkoutOfflineArrivesOnceAndInOrder() {
        var saved = open()
        var now = morning
        while (saved.doc!!.board.next != null) {
            now += 60_000
            saved = saved.checked(saved.doc.board.next!!.key, true, now)
        }
        saved = saved.finished("ok", "id-1", now)
        saved = Saved.of(JSONObject(saved.toJson().toString()), saved.payload)
        assertEquals(2, saved.outbox.ops.size)
        val live = saved.outbox.ops[0] as LiveOp
        assertEquals(Sample.strength.map { it.key }.toSet(), live.state.checks.keys)
        val finish = saved.outbox.ops[1] as FinishOp
        assertEquals("id-1" to "ok", finish.clientId to finish.rating)
        assertTrue(saved.doc!!.closed)
        assertFalse(saved.outcome!!.sent)
    }

    @Test
    fun finishedWorkoutDoesNotOpenAgainFromAnOldAnswer() {
        val saved = open().finished("ok", "id-1", morning + 1000)
        assertTrue(saved.received(Sample.payload(at = morning + 2000), morning + 2000).doc!!.closed)
        val sent = saved.copy(outbox = Outbox())
        assertTrue(sent.received(Sample.payload(at = morning + 500), morning + 2000).doc!!.closed)
    }

    @Test
    fun resultOfTheFinishedWorkoutIsShown() {
        val saved = open().finished("easy", "id-1", morning + 1000)
        val completed = JSONObject().put("id", 1).put("slot", Sample.STRENGTH).put("title", "근력 A")
            .put("rating_label", "쉬웠다").put("adjustments", JSONArray(listOf("레그프레스 105kg → 110kg")))
        val done = Sample.payload(
            mode = "done", workout = null, completed = completed,
            next = Sample.next(Sample.TOMORROW, Sample.INTERVAL, "심폐 인터벌"), at = morning + 3000,
        )
        val after = saved.copy(outbox = Outbox()).received(done, morning + 3000)
        assertTrue(after.outcome!!.sent)
        assertEquals(listOf("레그프레스 105kg → 110kg"), after.outcome.lines)
        assertEquals("심폐 인터벌", after.outcome.next!!.title)
    }

    @Test
    fun resultIsFoundEvenWhenTheAnswerGotLost() {
        val saved = open().finished("easy", "id-1", morning + 1000)
        val session = JSONObject().put("slot", Sample.STRENGTH).put("title", "근력 A").put("rating_label", "쉬웠다")
            .put("adjustments", JSONArray(listOf("레그프레스 105kg → 110kg")))
        val done = Sample.payload(mode = "done", workout = null, done = JSONArray().put(session), at = morning + 3000)
        assertFalse(saved.received(done, morning + 3000).outcome!!.sent)
        val after = saved.copy(outbox = Outbox()).received(done, morning + 3000)
        assertTrue(after.outcome!!.sent)
        assertEquals(1, after.outcome.lines.size)
    }

    @Test
    fun pullingTheSameWorkoutAgainStartsFresh() {
        val saved = open().checked("warmup#1", true, morning).finished("ok", "id-1", morning + 1000).copy(outbox = Outbox())
        val fresh = saved.received(Sample.payload(at = morning + 5000), morning + 5000)
        assertFalse(fresh.doc!!.closed)
        assertEquals(0, fresh.doc.board.done.size)
    }

    @Test
    fun restDayTurnsIntoTomorrowsWorkoutWithoutInternet() {
        val rest = Sample.payload(
            mode = "rest", workout = null,
            preview = Sample.workout(Sample.SWIM, "수영", Sample.swim("free", "자유형 25m", 8, 30)),
            next = Sample.next(Sample.TOMORROW, Sample.SWIM, "수영"),
        )
        val today = Saved().received(rest, morning)
        assertNull(today.doc)
        val tomorrow = today.settled(Sample.at(Sample.TOMORROW, 7))
        assertEquals(Sample.TOMORROW, tomorrow.doc!!.date)
        assertEquals(Sample.SWIM, tomorrow.doc.slot)
        assertEquals(8, tomorrow.doc.board.left.size)
        assertNull(today.settled(Sample.at("2026-12-24", 7)).doc)
    }

    @Test
    fun workoutPastMidnightStaysOpen() {
        val night = Sample.at(Sample.TODAY, 23, 50)
        val saved = open(now = night).checked("warmup#1", true, night)
        val after = saved.settled(Sample.at(Sample.TOMORROW, 0, 20))
        assertEquals(Sample.TODAY, after.doc!!.date)
        val next = after.checked("leg_press#1", true, Sample.at(Sample.TOMORROW, 0, 21))
        assertEquals(Sample.TODAY, next.outbox.head!!.date)
    }

    @Test
    fun resultStaysForAWhileWhenFinishedAfterMidnight() {
        val night = Sample.at(Sample.TODAY, 23, 50)
        val end = Sample.at(Sample.TOMORROW, 0, 10)
        val saved = open(now = night).checked("warmup#1", true, night).finished("ok", "id-1", end)
        assertEquals(Sample.TODAY, saved.outbox.ops.last().date)
        val completed = JSONObject().put("id", 1).put("slot", Sample.STRENGTH).put("title", "근력 A")
            .put("rating_label", "딱 좋았다").put("adjustments", JSONArray(listOf("레그프레스 105kg → 110kg")))
        val interval = Sample.workout(Sample.INTERVAL, "심폐 인터벌", Sample.phases("i", Triple("워밍업", 60, false)))
        val fresh = Sample.payload(
            date = Sample.TOMORROW, workout = interval, completed = completed,
            next = Sample.next("2026-12-26", Sample.SWIM, "수영"), at = end + 1000,
        )
        val after = saved.copy(outbox = Outbox()).received(fresh, end + 1000)
        assertTrue(after.doc!!.closed)
        assertEquals(listOf("레그프레스 105kg → 110kg"), after.outcome!!.lines)
        assertEquals(NextDay(Sample.TOMORROW, Sample.INTERVAL, "심폐 인터벌"), after.outcome.next)
        assertTrue(after.settled(end + 29 * 60_000).doc!!.closed)
        val later = after.settled(end + 31 * 60_000)
        assertEquals(Sample.INTERVAL, later.doc!!.slot)
        assertFalse(later.doc.closed)
        assertNull(later.outcome)
    }

    @Test
    fun refusedFinishIsToldAndNotSentAgain() {
        val saved = open().checked("warmup#1", true, morning).finished("ok", "id-1", morning + 1000)
        val op = saved.outbox.ops.last() as FinishOp
        val told = saved.answered(op, "그날은 이미 완료 기록이 있어요.")
        assertTrue(told.outbox.ops.none { it is FinishOp })
        assertFalse(told.outcome!!.sent)
        assertEquals("그날은 이미 완료 기록이 있어요.", told.outcome.refusal)
        assertEquals(told, Saved.of(JSONObject(told.toJson().toString()), told.payload))
        val session = JSONObject().put("slot", Sample.STRENGTH).put("title", "근력 A").put("adjustments", JSONArray())
        val listed = told.copy(outbox = Outbox())
            .received(Sample.payload(mode = "done", workout = null, done = JSONArray().put(session), at = morning + 3000), morning + 3000)
        assertTrue(listed.outcome!!.sent)
        assertNull(listed.outcome.refusal)
    }

    @Test
    fun finishTheServerAlreadyHasCountsAsSent() {
        val saved = open().finished("ok", "id-1", morning + 1000)
        val done = saved.answered(saved.outbox.ops.last() as FinishOp)
        assertTrue(done.outbox.empty)
        assertTrue(done.outcome!!.sent)
        assertNull(done.outcome.refusal)
    }

    @Test
    fun answerForAnOlderWorkoutLeavesTodaysResultAlone() {
        val old = FinishOp(90, "2026-12-20", Sample.SWIM, null, "id-0")
        val saved = open().finished("ok", "id-1", morning + 1000)
        assertEquals(saved.outcome, saved.answered(old, "늦었어요").outcome)
    }

    @Test
    fun resultDoesNotGetStuckAfterTheClockMovedBack() {
        val saved = open(now = morning).finished("ok", "id-1", morning).copy(outbox = Outbox())
        assertNull(saved.settled(Sample.at("2026-12-20", 9)).doc)
    }

    @Test
    fun finishedWorkoutMakesRoomTheNextMorning() {
        val saved = open().finished("ok", "id-1", morning + 1000).copy(outbox = Outbox())
        val next = saved.settled(Sample.at(Sample.TOMORROW, 7))
        assertNull(next.doc)
        assertNull(next.outcome)
    }

    @Test
    fun nextWorkoutIsNeverTheOneJustDone() {
        val rest = Sample.payload(
            mode = "rest", workout = null,
            preview = Sample.workout(Sample.SWIM, "수영", Sample.swim("free", "자유형 25m", 8, 30)),
            next = Sample.next(Sample.TOMORROW, Sample.SWIM, "수영"),
        )
        val noon = Sample.at(Sample.TOMORROW, 12)
        val done = Saved().received(rest, morning).settled(noon).finished("ok", "id-1", noon)
        assertEquals(Sample.SWIM, done.doc!!.slot)
        assertNull(done.outcome!!.next)
    }

    @Test
    fun halfDoneWorkoutIsAskedAboutTheNextMorning() {
        val saved = open().checked("warmup#1", true, morning)
        val next = saved.settled(Sample.at(Sample.TOMORROW, 7))
        assertNull(next.doc)
        assertEquals(Sample.TODAY, next.late!!.date)
        val kept = next.lateFinished("id-9")
        assertNull(kept.late)
        assertEquals("id-9", (kept.outbox.ops.last() as FinishOp).clientId)
        assertEquals(Sample.TODAY, kept.outbox.ops.last().date)
    }

    @Test
    fun fullyCheckedWorkoutIsSavedByItselfTheNextMorning() {
        var saved = open()
        Sample.strength.forEachIndexed { i, row -> saved = saved.checked(row.key, true, morning + i) }
        val next = saved.settled(Sample.at(Sample.TOMORROW, 7))
        assertNull(next.late)
        assertTrue(next.outbox.ops.last() is FinishOp)
        assertEquals(Sample.TODAY, next.outbox.ops.last().date)
    }

    @Test
    fun untouchedWorkoutIsDroppedTheNextDay() {
        val next = open().settled(Sample.at(Sample.TOMORROW, 7))
        assertNull(next.doc)
        assertNull(next.late)
        assertTrue(next.outbox.empty)
    }

    @Test
    fun workoutPulledForwardOffline() {
        val rest = Sample.payload(
            mode = "rest", workout = null,
            preview = Sample.workout(Sample.INTERVAL, "심폐 인터벌", Sample.phases("interval", Triple("워밍업", 480, false))),
            next = Sample.next("2026-12-24", Sample.INTERVAL, "심폐 인터벌"),
        )
        val pulled = Saved().received(rest, morning).pulled(Sample.TODAY)
        assertEquals(Sample.TODAY, pulled.doc!!.date)
        assertTrue(pulled.outbox.head is PullOp)
        val checked = pulled.checked("interval#1", true, morning + 5)
        assertTrue(checked.received(rest.copy(at = morning + 10), morning + 10).doc!!.live.isOn("interval#1"))
        assertNotNull(checked.outbox.ops.filterIsInstance<LiveOp>().single())
    }

    @Test
    fun finishedOnThePhoneClosesTheWatchList() {
        val saved = open().checked("warmup#1", true, morning).copy(outbox = Outbox())
        val session = JSONObject().put("slot", Sample.STRENGTH).put("title", "근력 A").put("rating_label", "딱 좋았다")
            .put("adjustments", JSONArray())
        val after = saved.received(
            Sample.payload(mode = "done", workout = null, done = JSONArray().put(session), at = morning + 99),
            morning + 99,
        )
        assertNull(after.doc)
    }

    @Test
    fun changedPlanReplacesAnUntouchedListOnly() {
        val other = Sample.payload(workout = Sample.workout(Sample.INTERVAL, "심폐 인터벌", Sample.phases("i", Triple("워밍업", 60, false))), at = morning + 9)
        assertEquals(Sample.INTERVAL, open().received(other, morning + 9).doc!!.slot)
        val busy = open().checked("warmup#1", true, morning)
        assertEquals(Sample.STRENGTH, busy.received(other, morning + 9).doc!!.slot)
    }

    @Test
    fun workoutStartedOnlyOnThePhoneFollowsTheChange() {
        val phone = Sample.payload(live = Sample.live(Sample.STRENGTH, Sample.checks("warmup#1" to morning)))
        val saved = open(phone)
        assertTrue(saved.doc!!.started)
        assertEquals(Sample.SWIM, saved.received(swim(morning + 9), morning + 9).doc!!.slot)
        val mine = saved.checked("leg_press#1", true, morning + 5)
        assertEquals(Sample.STRENGTH, mine.received(swim(morning + 9), morning + 9).doc!!.slot)
    }

    @Test
    fun workoutDoneOnlyOnThePhoneIsNotAskedAboutTheNextMorning() {
        for (keys in listOf(listOf("warmup#1"), Sample.strength.map { it.key })) {
            val live = Sample.checks(*keys.map { it to morning }.toTypedArray())
            val saved = open(Sample.payload(live = Sample.live(Sample.STRENGTH, live)))
            assertEquals(keys.size, saved.doc!!.board.done.size)
            val next = saved.settled(Sample.at(Sample.TOMORROW, 7))
            assertNull(next.doc)
            assertNull(next.late)
            assertTrue(next.outbox.empty)
        }
    }

    @Test
    fun changedPlanWaitsForTheRunningTimer() {
        val held = open().received(swim(morning + 9), morning + 9, busy = true)
        assertEquals(Sample.STRENGTH, held.doc!!.slot)
        assertEquals(Sample.SWIM, held.payload!!.workout!!.slot)
        assertEquals(Sample.STRENGTH, held.settled(morning + 20, busy = true).doc!!.slot)
        assertEquals(Sample.SWIM, held.settled(morning + 20).doc!!.slot)
        assertEquals(Sample.STRENGTH, held.checked("warmup#1", true, morning + 15).settled(morning + 20).doc!!.slot)
    }

    @Test
    fun restDayTurnedIntoASwimOpensTheSwim() {
        val rest = Sample.payload(
            mode = "rest", workout = null,
            preview = Sample.workout(Sample.INTERVAL, "심폐 인터벌", Sample.phases("i", Triple("워밍업", 60, false))),
            next = Sample.next(Sample.TOMORROW, Sample.INTERVAL, "심폐 인터벌"),
            at = Sample.at(Sample.TODAY, 4, 28), mark = "a1",
        )
        val before = Saved().received(rest, morning)
        assertNull(before.doc)
        assertEquals("a1", before.payload!!.mark)
        val after = before.received(swim(morning + 9, "b2"), morning + 9)
        assertEquals(Sample.SWIM, after.doc!!.slot)
        assertEquals(8, after.doc.board.left.size)
        assertEquals("b2", after.payload!!.mark)
        assertNull(after.received(rest.copy(at = morning + 99, mark = "c3"), morning + 99).doc)
    }

    @Test
    fun setupNeededHasNoWorkout() {
        val payload = Payload.of(JSONObject("""{"setup_needed":true,"today":{"setup_needed":true}}"""), morning)!!
        val saved = Saved().received(payload, morning)
        assertTrue(saved.payload!!.setupNeeded)
        assertNull(saved.doc)
    }

    @Test
    fun removingOwnRowsKeepsTheRest() {
        val saved = open().added("x_abcd", Extra("스쿼트", 2, 60, 0, false, morning), morning).removed("x_abcd", morning)
        assertEquals(Sample.strength.size, saved.doc!!.board.total)
        assertTrue((saved.outbox.head as LiveOp).state.extra["x_abcd"]!!.off)
    }
}
