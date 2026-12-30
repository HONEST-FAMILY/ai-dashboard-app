package com.honestfamily.dashboard.wear.workout

import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

object Day {
    private val zone: ZoneId = ZoneId.of("Asia/Seoul")
    private val names = listOf("월", "화", "수", "목", "금", "토", "일")

    fun of(ms: Long): String = Instant.ofEpochMilli(ms).atZone(zone).toLocalDate().toString()

    fun untilNext(ms: Long): Long =
        LocalDate.parse(of(ms)).plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli() - ms + 2000

    fun label(date: String): String = try {
        val day = LocalDate.parse(date)
        "${day.monthValue}/${day.dayOfMonth}(${names[day.dayOfWeek.value - 1]})"
    } catch (e: Exception) {
        date
    }

    fun near(date: String, today: String): String = try {
        when (LocalDate.parse(date).toEpochDay() - LocalDate.parse(today).toEpochDay()) {
            0L -> "오늘"
            1L -> "내일 ${label(date)}"
            -1L -> "어제 ${label(date)}"
            else -> label(date)
        }
    } catch (e: Exception) {
        date
    }
}

data class NextDay(val date: String, val slot: String, val title: String) {
    fun toJson(): JSONObject = JSONObject().put("date", date).put("slot", slot).put("title", title)

    companion object {
        fun of(json: JSONObject?): NextDay? {
            if (json == null) return null
            return NextDay(
                date = json.text("date") ?: return null,
                slot = json.text("slot") ?: return null,
                title = json.text("title") ?: "",
            )
        }
    }
}

data class Workout(val slot: String, val title: String, val rows: List<WorkoutRow>) {
    companion object {
        fun of(json: JSONObject?): Workout? {
            if (json == null) return null
            val rows = WorkoutRow.list(json.optJSONArray("rows"))
            val slot = json.text("slot") ?: return null
            if (rows.isEmpty()) return null
            return Workout(slot, json.text("title") ?: "", rows)
        }
    }
}

data class ServerLive(
    val date: String,
    val slot: String,
    val finished: Boolean,
    val state: LiveState,
    val rows: List<WorkoutRow>,
    val added: List<String>,
) {
    companion object {
        fun of(data: JSONObject?): ServerLive? {
            if (data == null) return null
            val live = data.optJSONObject("live") ?: data
            val rows = data.optJSONArray("rows") ?: live.optJSONArray("rows")
            val added = data.optJSONArray("added").texts().ifEmpty { listOfNotNull(data.text("added")) }
            return ServerLive(
                date = live.text("date") ?: return null,
                slot = live.text("slot") ?: return null,
                finished = live.flag("finished"),
                state = LiveState.of(live.optJSONObject("state")),
                rows = WorkoutRow.list(rows),
                added = added,
            )
        }
    }
}

data class Session(val slot: String, val title: String, val rating: String?, val lines: List<String>) {
    companion object {
        fun of(json: JSONObject?): Session? {
            if (json == null) return null
            return Session(
                slot = json.text("slot") ?: "",
                title = json.text("title") ?: "",
                rating = json.text("rating_label"),
                lines = json.optJSONArray("adjustments").texts(),
            )
        }
    }
}

data class Payload(
    val setupNeeded: Boolean,
    val date: String,
    val mode: String,
    val workout: Workout?,
    val preview: Workout?,
    val next: NextDay?,
    val live: ServerLive?,
    val done: List<Session>,
    val completed: Session?,
    val at: Long,
    val mark: String? = null,
) {
    fun after(day: String): NextDay? =
        if (workout != null && date > day) NextDay(date, workout.slot, workout.title) else next?.takeIf { it.date > day }

    companion object {
        const val WORKOUT = "workout"
        const val DONE = "done"
        const val REST = "rest"

        fun of(data: JSONObject?, at: Long): Payload? {
            if (data == null) return null
            val today = data.optJSONObject("today")
            if (data.flag("setup_needed") || today?.flag("setup_needed") == true) {
                return Payload(true, "", "", null, null, null, null, emptyList(), null, at)
            }
            if (today == null) return null
            return Payload(
                setupNeeded = false,
                date = today.text("date") ?: return null,
                mode = today.text("mode") ?: REST,
                workout = Workout.of(today.optJSONObject("workout")),
                preview = Workout.of(today.optJSONObject("preview")),
                next = NextDay.of(today.optJSONObject("next")),
                live = ServerLive.of(today.optJSONObject("live")),
                done = today.optJSONArray("done").objects().mapNotNull { Session.of(it) },
                completed = Session.of(data.optJSONObject("completed")),
                at = at,
                mark = data.text("fitness_mark"),
            )
        }
    }
}

data class Doc(
    val date: String,
    val slot: String,
    val title: String,
    val rows: List<WorkoutRow>,
    val live: LiveState = LiveState(),
    val closedAt: Long = 0,
    val touchedAt: Long = 0,
) {
    val board: Board by lazy { Board(rows, live) }

    val closed: Boolean get() = closedAt > 0

    val started: Boolean get() = live.checks.values.any { it.on }

    fun toJson(): JSONObject = JSONObject()
        .put("date", date)
        .put("slot", slot)
        .put("title", title)
        .put("rows", JSONArray().also { all -> rows.forEach { all.put(it.toJson()) } })
        .put("live", live.toJson())
        .put("closedAt", closedAt)
        .put("touchedAt", touchedAt)

    companion object {
        fun of(json: JSONObject?): Doc? {
            if (json == null) return null
            return Doc(
                date = json.text("date") ?: return null,
                slot = json.text("slot") ?: return null,
                title = json.text("title") ?: "",
                rows = WorkoutRow.list(json.optJSONArray("rows")),
                live = LiveState.of(json.optJSONObject("live")),
                closedAt = json.long("closedAt") ?: 0,
                touchedAt = json.long("touchedAt") ?: 0,
            )
        }
    }
}

data class Outcome(
    val date: String,
    val slot: String,
    val title: String,
    val lines: List<String> = emptyList(),
    val next: NextDay? = null,
    val sent: Boolean = false,
    val refusal: String? = null,
) {
    fun toJson(): JSONObject = JSONObject()
        .put("date", date)
        .put("slot", slot)
        .put("title", title)
        .put("lines", JSONArray(lines))
        .put("next", next?.toJson() ?: JSONObject.NULL)
        .put("sent", sent)
        .put("refusal", refusal ?: JSONObject.NULL)

    companion object {
        fun of(json: JSONObject?): Outcome? {
            if (json == null) return null
            return Outcome(
                date = json.text("date") ?: return null,
                slot = json.text("slot") ?: return null,
                title = json.text("title") ?: "",
                lines = json.optJSONArray("lines").texts(),
                next = NextDay.of(json.optJSONObject("next")),
                sent = json.flag("sent"),
                refusal = json.text("refusal"),
            )
        }
    }
}
