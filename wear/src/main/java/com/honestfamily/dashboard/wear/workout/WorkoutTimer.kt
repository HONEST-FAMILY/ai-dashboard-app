package com.honestfamily.dashboard.wear.workout

import org.json.JSONObject

data class Moment(val wall: Long, val up: Long, val boot: Int)

data class WorkoutTimer(
    val id: Long,
    val rest: Boolean,
    val key: String,
    val date: String,
    val slot: String,
    val wallEnd: Long,
    val upEnd: Long,
    val boot: Int,
    val span: Long,
) {
    fun left(now: Moment): Long = if (now.boot == boot) upEnd - now.up else wallEnd - now.wall

    fun share(now: Moment): Float {
        val left = left(now).coerceAtLeast(0)
        val whole = maxOf(span, left, 1)
        return left.toFloat() / whole
    }

    fun shifted(ms: Long, now: Moment): WorkoutTimer {
        val left = left(now).coerceAtLeast(0)
        val target = (left + ms).coerceIn(0, MAX_LEFT)
        return copy(
            wallEnd = now.wall + target,
            upEnd = now.up + target,
            boot = now.boot,
            span = maxOf(span, target),
        )
    }

    fun rebased(now: Moment): WorkoutTimer =
        if (now.boot == boot) copy(wallEnd = now.wall + (upEnd - now.up))
        else copy(upEnd = now.up + (wallEnd - now.wall), boot = now.boot)

    fun endedAt(now: Moment): Moment {
        val late = (-left(now)).coerceAtLeast(0)
        return Moment(now.wall - late, now.up - late, now.boot)
    }

    fun toJson(): JSONObject = JSONObject()
        .put("id", id)
        .put("rest", rest)
        .put("key", key)
        .put("date", date)
        .put("slot", slot)
        .put("wallEnd", wallEnd)
        .put("upEnd", upEnd)
        .put("boot", boot)
        .put("span", span)

    companion object {
        const val MAX_LEFT = 99L * 60 * 1000

        fun start(rest: Boolean, row: WorkoutRow, date: String, slot: String, from: Moment, seconds: Int): WorkoutTimer {
            val span = seconds * 1000L
            return WorkoutTimer(
                id = from.wall,
                rest = rest,
                key = row.key,
                date = date,
                slot = slot,
                wallEnd = from.wall + span,
                upEnd = from.up + span,
                boot = from.boot,
                span = span,
            )
        }

        fun of(json: JSONObject?): WorkoutTimer? {
            if (json == null) return null
            return WorkoutTimer(
                id = json.long("id") ?: return null,
                rest = json.flag("rest"),
                key = json.text("key") ?: return null,
                date = json.text("date") ?: return null,
                slot = json.text("slot") ?: return null,
                wallEnd = json.long("wallEnd") ?: return null,
                upEnd = json.long("upEnd") ?: return null,
                boot = json.int("boot") ?: 0,
                span = json.long("span") ?: 0,
            )
        }
    }
}

object Countdown {
    const val MARKS = 5

    fun mark(left: Long, last: Int = MARKS + 1): Int {
        if (left <= 0) return 0
        return minOf(MARKS, (left / 1000).toInt(), last - 1).coerceAtLeast(0)
    }

    fun wait(left: Long, mark: Int): Long = (left - mark * 1000L).coerceAtLeast(0)

    fun seconds(left: Long): Int = if (left <= 0) 0 else ((left + 999) / 1000).toInt()

    fun clock(left: Long): String {
        val s = seconds(left)
        return if (s < 60) s.toString() else "${s / 60}:${(s % 60).toString().padStart(2, '0')}"
    }
}
