package com.honestfamily.dashboard.timer

import org.json.JSONArray
import org.json.JSONObject

data class TimerPart(
    val key: String?,
    val label: String,
    val seconds: Int,
    val level: String?,
    val heart: String?
) {
    val text: String get() = if (level == null) label else "$label · 레벨 $level"
}

data class QueueRow(val key: String, val text: String, val restSec: Int)

data class Turn(val date: String?, val slot: String?, val queue: List<QueueRow>) {
    fun accepts(key: String?, sinceCheckMs: Long): Boolean {
        val first = queue.firstOrNull() ?: return false
        return sinceCheckMs >= AGAIN_MS && (key == null || key == first.key)
    }

    companion object {
        const val AGAIN_MS = 1_000L
    }
}

data class TimerView(
    val part: Int,
    val partEndsAt: Long,
    val title: String,
    val detail: String,
    val finished: Boolean
)

data class WorkoutTimer(
    val id: String,
    val rest: Boolean,
    val startedAt: Long,
    val restEndsAt: Long,
    val name: String,
    val next: String?,
    val parts: List<TimerPart>,
    val queue: List<QueueRow>,
    val date: String?,
    val slot: String?,
    private val source: String
) {
    val endsAt: Long
        get() = if (rest) restEndsAt else startedAt + parts.sumOf { it.seconds * 1000L }

    val ends: List<Long>
        get() {
            if (rest) return listOf(restEndsAt)
            var at = startedAt
            return parts.map { part ->
                at += part.seconds * 1000L
                at
            }
        }

    fun adjusted(seconds: Int, now: Long): WorkoutTimer {
        if (!rest || restEndsAt <= now) return this
        val end = maxOf(now, restEndsAt + seconds * 1000L)
        return copy(restEndsAt = end, source = JSONObject(source).put("endsAt", end).toString())
    }

    fun view(now: Long): TimerView {
        if (rest) {
            val done = restEndsAt <= now
            return TimerView(0, restEndsAt, if (done) "쉬는 시간 끝, 시작하세요" else "쉬는 시간", next?.let { "다음: $it" } ?: "", done)
        }
        val index = ends.indexOfFirst { it > now }
        if (index < 0) {
            return TimerView(parts.lastIndex, endsAt, "$name 끝", next?.let { "다음: $it" } ?: "", true)
        }
        val part = parts[index]
        val following = parts.getOrNull(index + 1)?.text ?: next
        val detail = listOfNotNull(part.heart?.let { "심박 $it" }, following?.let { "다음: $it" }).joinToString(" · ")
        return TimerView(index, ends[index], part.text, detail, false)
    }

    fun json(): JSONObject = JSONObject(source)

    companion object {
        fun parse(text: String?): WorkoutTimer? = try {
            val json = JSONObject(text ?: "")
            val rest = json.optString("kind") == "rest"
            val parts = json.optJSONArray("phases").objects().map {
                TimerPart(it.text("key"), it.text("label") ?: "", it.optInt("seconds"), it.text("level"), it.text("heart"))
            }
            val timer = WorkoutTimer(
                id = json.getString("id"),
                rest = rest,
                startedAt = json.getLong("startedAt"),
                restEndsAt = json.optLong("endsAt"),
                name = json.text("name") ?: "운동",
                next = json.text("next"),
                parts = parts,
                queue = json.optJSONArray("queue").objects().mapNotNull { row ->
                    row.text("key")?.let { QueueRow(it, row.text("text") ?: "", row.optInt("rest_sec")) }
                },
                date = json.text("date"),
                slot = json.text("slot"),
                source = json.toString()
            )
            timer.takeIf { if (rest) it.restEndsAt > 0 else parts.isNotEmpty() }
        } catch (e: Exception) {
            null
        }

        fun afterSet(queue: List<QueueRow>, date: String?, slot: String?, now: Long): WorkoutTimer? {
            val done = queue.firstOrNull() ?: return null
            val left = queue.drop(1)
            if (done.restSec <= 0 || left.isEmpty()) return null
            val json = JSONObject()
                .put("id", "${done.key}-$now")
                .put("kind", "rest")
                .put("startedAt", now)
                .put("endsAt", now + done.restSec * 1000L)
                .put("title", "쉬는 시간")
                .put("next", left.first().text)
                .put("key", done.key)
                .put("date", date ?: JSONObject.NULL)
                .put("slot", slot ?: JSONObject.NULL)
                .put("queue", queueJson(left))
            return parse(json.toString())
        }

        fun queueJson(rows: List<QueueRow>): JSONArray = JSONArray().apply {
            rows.forEach { put(JSONObject().put("key", it.key).put("text", it.text).put("rest_sec", it.restSec)) }
        }

        private fun JSONObject.text(name: String): String? =
            if (isNull(name)) null else optString(name).trim().ifEmpty { null }

        private fun JSONArray?.objects(): List<JSONObject> =
            if (this == null) emptyList() else (0 until length()).mapNotNull { optJSONObject(it) }
    }
}
