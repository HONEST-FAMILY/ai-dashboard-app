package com.honestfamily.dashboard.wear.stretch

import com.honestfamily.dashboard.wear.workout.Moment
import com.honestfamily.dashboard.wear.workout.int
import com.honestfamily.dashboard.wear.workout.long
import com.honestfamily.dashboard.wear.workout.text
import org.json.JSONObject

data class StretchRun(val id: Long, val course: String, val wallStart: Long, val upStart: Long, val boot: Int, val heldAt: Long? = null, val heldSince: Long? = null) {
    val held: Boolean get() = heldAt != null

    fun elapsed(now: Moment): Long = heldAt ?: if (now.boot == boot) now.up - upStart else now.wall - wallStart

    fun hold(now: Moment): StretchRun = if (held) this else copy(heldAt = elapsed(now), heldSince = now.wall)

    fun forgotten(now: Moment): Boolean = heldSince != null && now.wall - heldSince > HOLD_MS

    fun go(now: Moment): StretchRun = if (heldAt == null) this else at(heldAt, now)

    fun jump(elapsed: Long, now: Moment): StretchRun = if (held) copy(heldAt = elapsed) else at(elapsed, now)

    private fun at(elapsed: Long, now: Moment) =
        copy(wallStart = now.wall - elapsed, upStart = now.up - elapsed, boot = now.boot, heldAt = null, heldSince = null)

    fun toJson(): JSONObject = JSONObject()
        .put("id", id)
        .put("course", course)
        .put("wallStart", wallStart)
        .put("upStart", upStart)
        .put("boot", boot)
        .put("heldAt", heldAt ?: JSONObject.NULL)
        .put("heldSince", heldSince ?: JSONObject.NULL)

    companion object {
        const val HOLD_MS = 30L * 60 * 1000

        fun start(course: String, now: Moment): StretchRun = StretchRun(now.wall, course, now.wall, now.up, now.boot)

        fun of(json: JSONObject?): StretchRun? {
            if (json == null) return null
            return StretchRun(
                id = json.long("id") ?: return null,
                course = json.text("course") ?: return null,
                wallStart = json.long("wallStart") ?: return null,
                upStart = json.long("upStart") ?: return null,
                boot = json.int("boot") ?: return null,
                heldAt = json.long("heldAt"),
                heldSince = json.long("heldSince"),
            )
        }
    }
}
