package com.honestfamily.dashboard

import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

data class Reminder(val key: String, val code: Int, val at: Long, val title: String, val text: String) {
    val tag: String? get() = Reminders.ALARM.takeIf { key.startsWith(it) }
}

object Reminders {
    const val ALARM = "ALARM"
    private const val SCHEDULE = "REMINDER"
    private const val MINUTE_MS = 60_000L
    private const val MORNING = 9 * 60

    fun ofSchedules(body: String, now: Long): List<Reminder> =
        JSONObject(body).getJSONArray("data").each().filter { !it.optBoolean("is_done") }.flatMap { ofSchedule(it) }.filter { it.at > now }

    fun ofAlarms(body: String, now: Long): List<Reminder> = JSONObject(body).getJSONArray("data").each().map {
        val id = it.optLong("id")
        val at = it.optLong("at")
        Reminder("${ALARM}_${id}_$at", id.toInt(), at, it.optString("title").ifBlank { "알림" }, "${clock(at)}에 알려 달라고 하셨어요")
    }.filter { it.at > now }

    fun write(rows: List<Reminder>): String = JSONArray().apply {
        rows.forEach { put(JSONObject().put("key", it.key).put("code", it.code).put("at", it.at).put("title", it.title).put("text", it.text)) }
    }.toString()

    fun read(text: String?): List<Reminder> = when {
        text == null -> emptyList()
        text.startsWith("[") -> JSONArray(text).each().map {
            Reminder(it.optString("key"), it.optInt("code"), it.optLong("at"), it.optString("title"), it.optString("text"))
        }
        else -> text.split(",").mapNotNull { it.toIntOrNull() }.map { Reminder("${SCHEDULE}_$it", it, 0, "", "") }
    }

    private fun ofSchedule(row: JSONObject): List<Reminder> {
        val day = row.optString("scheduled_date").split("-").mapNotNull { it.toIntOrNull() }
        val before = row.optJSONArray("reminders")
        if (day.size != 3 || before == null) return emptyList()
        val allDay = row.isNull("start_minute")
        val minute = if (allDay) MORNING else row.optInt("start_minute", MORNING)
        val midnight = Calendar.getInstance().apply {
            clear()
            set(day[0], day[1] - 1, day[2])
        }.timeInMillis
        return (0 until before.length()).map { before.optInt(it, -1) }.filter { it >= 0 }.map {
            val code = (row.optInt("id") * 100000 + it) and 0x7fffffff
            Reminder("${SCHEDULE}_$code", code, midnight + (minute - it) * MINUTE_MS, row.optString("title", "일정"), lead(it, minute, allDay))
        }
    }

    private fun lead(before: Int, minute: Int, allDay: Boolean): String {
        val lead = when {
            before == 0 -> "곧"
            before < 60 -> "${before}분 뒤"
            before < 1440 -> "${before / 60}시간 뒤"
            else -> "${before / 1440}일 뒤"
        }
        if (allDay) return "$lead 예정된 일정이에요"
        return "$lead 시작 (${String.format(Locale.KOREA, "%02d:%02d", minute / 60, minute % 60)})"
    }

    private fun clock(at: Long): String = SimpleDateFormat("a h:mm", Locale.KOREA).format(Date(at))

    private fun JSONArray.each(): List<JSONObject> = (0 until length()).mapNotNull { optJSONObject(it) }
}
