package com.honestfamily.dashboard.wear.workout

data class Step(val saved: Saved, val timer: WorkoutTimer?, val stopped: Boolean = false)

object Flow {

    fun check(saved: Saved, running: WorkoutTimer?, key: String, now: Moment): Step? {
        val doc = saved.doc ?: return null
        val row = doc.board.row(key) ?: return null
        if (doc.closed || doc.live.isOn(key)) return null
        val next = saved.checked(key, true, now.wall)
        return Step(next, after(next, running, row, now))
    }

    fun work(saved: Saved, key: String, now: Moment): WorkoutTimer? {
        val doc = saved.doc ?: return null
        val row = doc.board.row(key) ?: return null
        if (doc.closed || doc.live.isOn(key) || !row.timed) return null
        return WorkoutTimer.start(false, row, doc.date, doc.slot, now, row.workSec)
    }

    fun stands(saved: Saved, timer: WorkoutTimer): Boolean {
        val doc = saved.doc ?: return false
        if (doc.closed || doc.date != timer.date || doc.slot != timer.slot) return false
        return doc.board.row(timer.key) != null && (!timer.rest || doc.live.isOn(timer.key))
    }

    fun over(saved: Saved, timer: WorkoutTimer, now: Moment): Step {
        val doc = saved.doc
        val row = doc?.board?.row(timer.key)
        if (doc == null || row == null || !stands(saved, timer)) return Step(saved, null)
        if (timer.rest) return Step(saved, null, stopped = true)
        val end = timer.endedAt(now)
        val next = if (doc.live.isOn(row.key)) saved else saved.checked(row.key, true, end.wall)
        val timerAfter = after(next, timer, row, end)
        return Step(next, timerAfter, stopped = timerAfter == null && next.doc?.board?.finished == false)
    }

    fun catchUp(saved: Saved, timer: WorkoutTimer?, now: Moment): Step {
        var step = Step(saved, timer?.rebased(now))
        while (true) {
            val running = step.timer ?: return step
            if (running.left(now) > 0) return step
            val next = over(step.saved, running, now)
            step = next.copy(stopped = next.stopped && -running.left(now) < FRESH_MS)
        }
    }

    private fun after(saved: Saved, running: WorkoutTimer?, row: WorkoutRow, from: Moment): WorkoutTimer? {
        val doc = saved.doc ?: return null
        if (doc.board.finished) return null
        val working = running != null && !running.rest
        if (working && running.key != row.key) return running
        val next = if (working) doc.board.chained(row) else null
        return when {
            next != null -> WorkoutTimer.start(false, next, doc.date, doc.slot, from, next.workSec)
            row.restSec > 0 -> WorkoutTimer.start(true, row, doc.date, doc.slot, from, row.restSec)
            else -> null
        }
    }

    private const val FRESH_MS = 3000L
}
