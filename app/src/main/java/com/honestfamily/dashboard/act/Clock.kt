package com.honestfamily.dashboard.act

import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant
import java.time.ZoneId

data class Clock(val id: String, val timer: Boolean, val label: String, val at: Long, val days: Set<Int> = emptySet(), val seconds: Long = 0) {
    fun after(now: Long, zone: ZoneId): Clock? {
        val first = Instant.ofEpochMilli(at).atZone(zone)
        if (at > now && (days.isEmpty() || first.dayOfWeek.value in days)) return this
        if (days.isEmpty()) return null
        val time = first.toLocalTime()
        val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
        return (0..7L).map { today.plusDays(it) }.filter { it.dayOfWeek.value in days }
            .map { it.atTime(time).atZone(zone).toInstant().toEpochMilli() }
            .firstOrNull { it > now }?.let { copy(at = it) }
    }

    fun again(now: Long): Clock = copy(id = if (days.isEmpty() || id.endsWith(AGAIN)) id else id + AGAIN, at = now + AGAIN_MS, days = emptySet())

    fun isFor(wanted: String): Boolean = id == wanted || id == wanted + AGAIN

    fun json(): JSONObject {
        val row = JSONObject().put("id", id).put("kind", if (timer) "timer" else "alarm").put("label", label).put("at", at)
        if (days.isNotEmpty()) row.put("days", JSONArray(days.sorted()))
        if (seconds > 0) row.put("seconds", seconds)
        return row
    }

    companion object {
        const val AGAIN_MS = 5 * 60_000L
        private const val AGAIN = "~"
        private const val LONGEST_S = 7 * 24 * 60 * 60L
        private const val LABEL = 60

        fun timer(json: JSONObject, now: Long): Clock? {
            val seconds = json.optLong("seconds")
            if (seconds !in 1..LONGEST_S) return null
            return Clock(id(json) ?: return null, true, label(json), now + seconds * 1000, seconds = seconds)
        }

        fun alarm(json: JSONObject, now: Long, zone: ZoneId): Clock? {
            val at = json.optLong("at").takeIf { it > 0 } ?: return null
            return Clock(id(json) ?: return null, false, label(json), at, days(json)).after(now, zone)
        }

        fun read(text: String?): List<Clock> = try {
            val rows = JSONArray(text ?: "[]")
            (0 until rows.length()).mapNotNull { rows.optJSONObject(it) }.mapNotNull { row ->
                Clock(id(row) ?: return@mapNotNull null, row.optString("kind") == "timer", label(row), row.optLong("at"), days(row), row.optLong("seconds"))
            }
        } catch (e: Exception) {
            emptyList()
        }

        fun write(clocks: List<Clock>): String = JSONArray(clocks.map { it.json() }).toString()

        private fun id(json: JSONObject): String? = json.text("id").ifEmpty { null }

        private fun label(json: JSONObject): String = json.text("label").take(LABEL)

        private fun days(json: JSONObject): Set<Int> {
            val rows = json.optJSONArray("days") ?: return emptySet()
            return (0 until rows.length()).map { rows.optInt(it) }.filter { it in 1..7 }.toSet()
        }
    }
}
