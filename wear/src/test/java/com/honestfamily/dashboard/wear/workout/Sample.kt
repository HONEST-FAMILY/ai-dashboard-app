package com.honestfamily.dashboard.wear.workout

import org.json.JSONArray
import org.json.JSONObject

object Sample {
    const val TODAY = "2026-12-22"
    const val TOMORROW = "2026-12-23"
    const val STRENGTH = "weekday_strength"
    const val INTERVAL = "weekday_interval"
    const val SWIM = "weekend_swim"

    fun at(date: String, hour: Int, minute: Int = 0): Long =
        java.time.LocalDate.parse(date).atTime(hour, minute).atZone(java.time.ZoneId.of("Asia/Seoul")).toInstant().toEpochMilli()

    fun lift(block: String, title: String, kg: Double, reps: Int, sets: Int, rest: Int, increment: Double, unit: String = "kg", hand: String = "") =
        (1..sets).map {
            WorkoutRow(
                key = "$block#$it", block = block, n = it, of = sets, kind = WorkoutRow.SET, title = title,
                amount = hand + RowText.kg(kg) + " × ${reps}회", restSec = rest, weight = kg, unit = unit,
                increment = increment, reps = reps,
            )
        }

    fun phases(block: String, vararg parts: Triple<String, Int, Boolean>) = parts.mapIndexed { i, (title, sec, hard) ->
        WorkoutRow(
            key = "$block#${i + 1}", block = block, n = i + 1, of = parts.size, kind = WorkoutRow.PHASE,
            title = title, amount = RowText.span(sec), workSec = sec, chain = i + 1 < parts.size, hard = hard,
        )
    }

    fun swim(block: String, title: String, count: Int, rest: Int) = (1..count).map {
        WorkoutRow(key = "$block#$it", block = block, n = it, of = count, kind = WorkoutRow.SWIM, title = title, restSec = rest)
    }

    val strength: List<WorkoutRow> =
        phases("warmup", Triple("워밍업 · 천국의 계단", 300, false)) +
            lift("leg_press", "레그프레스", 105.0, 10, 3, 120, 5.0) +
            lift("chest_press", "체스트프레스 머신", 60.0, 10, 3, 90, 2.5) +
            (1..3).map {
                WorkoutRow("plank#$it", "plank", it, 3, WorkoutRow.TIMED, "플랭크", "45초", 45, 45)
            }

    fun workout(slot: String, title: String, rows: List<WorkoutRow>): JSONObject = JSONObject()
        .put("slot", slot).put("title", title)
        .put("rows", JSONArray().also { all -> rows.forEach { all.put(it.toJson()) } })

    fun payload(
        date: String = TODAY,
        mode: String = "workout",
        workout: JSONObject? = workout(STRENGTH, "근력 A", strength),
        preview: JSONObject? = null,
        next: JSONObject? = null,
        live: JSONObject? = null,
        done: JSONArray = JSONArray(),
        completed: JSONObject? = null,
        at: Long = at(date, 9),
        mark: String? = null,
    ): Payload {
        val today = JSONObject()
            .put("date", date).put("mode", mode)
            .put("workout", workout ?: JSONObject.NULL)
            .put("preview", preview ?: JSONObject.NULL)
            .put("next", next ?: JSONObject.NULL)
            .put("live", live ?: JSONObject.NULL)
            .put("done", done)
        val data = JSONObject().put("today", today)
        if (completed != null) data.put("completed", completed)
        if (mark != null) data.put("fitness_mark", mark)
        return Payload.of(JSONObject(data.toString()), at)!!
    }

    fun next(date: String, slot: String, title: String): JSONObject =
        JSONObject().put("date", date).put("slot", slot).put("title", title).put("label", "")

    fun live(slot: String, state: LiveState, date: String = TODAY, finished: Boolean = false): JSONObject = JSONObject()
        .put("date", date).put("slot", slot).put("rev", 1).put("finished", finished).put("state", state.toJson())

    fun checks(vararg keys: Pair<String, Long>): LiveState =
        LiveState(checks = keys.associate { (key, at) -> key to Check(true, at) })
}
