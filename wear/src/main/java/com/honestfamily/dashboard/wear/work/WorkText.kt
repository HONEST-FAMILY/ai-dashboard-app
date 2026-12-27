package com.honestfamily.dashboard.wear.work

import com.honestfamily.dashboard.wear.workout.Day

enum class Tone { PLAIN, GOOD, WARN, BAD, BLUE, FAINT }

data class Status(val text: String, val tone: Tone)

object WorkText {
    private const val MINUTE = 60_000L

    fun ago(ms: Long): String {
        val minutes = (ms / MINUTE).coerceAtLeast(0)
        return when {
            minutes < 1 -> "방금"
            minutes < 60 -> "${minutes}분 전"
            minutes < 24 * 60 -> "${minutes / 60}시간 전"
            else -> "${minutes / (24 * 60)}일 전"
        }
    }

    fun span(ms: Long): String {
        val minutes = (ms / MINUTE).coerceAtLeast(0)
        return when {
            minutes < 1 -> "방금 시작"
            minutes < 60 -> "${minutes}분째"
            minutes % 60 == 0L -> "${minutes / 60}시간째"
            else -> "${minutes / 60}시간 ${minutes % 60}분째"
        }
    }

    fun clock(minute: Int): String {
        val day = minute.mod(24 * 60)
        val hour = day / 60
        val half = if (hour < 12) "오전" else "오후"
        val twelve = if (hour % 12 == 0) 12 else hour % 12
        return "$half $twelve:${(day % 60).toString().padStart(2, '0')}"
    }

    fun hours(item: WorkItem): String? {
        val start = item.start ?: return null
        val end = item.end?.takeIf { it > start } ?: return clock(start)
        val from = clock(start)
        val to = clock(end)
        return if (from.take(2) == to.take(2)) "$from~${to.drop(3)}" else "$from~$to"
    }

    fun ended(ai: Ai): Status = when (ai.state) {
        Ai.DONE -> Status("다 됐어요", Tone.GOOD)
        Ai.PART -> Status("덜 끝났대요", Tone.WARN)
        Ai.ASK -> Status("물어봐요", Tone.WARN)
        Ai.STUCK -> Status("시작 못 했어요", Tone.BAD)
        else -> Status("멈췄어요", Tone.BAD)
    }

    fun working(ai: Ai, now: Long): Status = when (ai.state) {
        Ai.SENT -> Status("맡기는 중", Tone.BLUE)
        Ai.WAIT -> Status("순서 기다리는 중", Tone.BLUE)
        Ai.BOOK -> Status(ai.from?.let { booked(it, now) } ?: "예약해 뒀어요", Tone.FAINT)
        else -> Status(ai.from?.let { span(now - it) } ?: "하는 중", Tone.BLUE)
    }

    fun brief(item: WorkItem, now: Long, fresh: Boolean): String? = when {
        Lineup.due(item, WorkDay.minute(now)) -> hours(item)
        fresh -> item.ai?.let { ended(it).text }
        else -> parts(item, now, false).firstOrNull()
    }

    fun status(item: WorkItem, now: Long, fresh: Boolean): Status? {
        val ai = item.ai
        if (item.waiting) return Status("보내는 중", Tone.FAINT)
        if (ai?.busy == true) return working(ai, now)
        if (Lineup.due(item, WorkDay.minute(now)) && item.date <= WorkDay.of(now)) return dueNow(item, now)
        if (ai != null && ai.open && fresh) {
            return ended(ai).let { s -> ai.until?.let { s.copy(text = "${s.text} · ${ago(now - it)}") } ?: s }
        }
        if (item.closed) return Status("이슈는 끝났어요", Tone.FAINT)
        if (ai != null && ai.open) return ended(ai).let { if (ai.state == Ai.DONE) Status("AI 끝남", Tone.FAINT) else it }
        return null
    }

    fun parts(item: WorkItem, now: Long, fresh: Boolean): List<String> {
        val hours = if (Lineup.due(item, WorkDay.minute(now)) && item.date <= WorkDay.of(now)) null else hours(item)
        return listOfNotNull(hours, item.project)
    }

    fun day(item: WorkItem, today: String): String? = if (item.lastDay == today || item.date == today) null else Day.near(if (item.lastDay < today) item.lastDay else item.date, today)

    private fun dueNow(item: WorkItem, now: Long): Status {
        val start = item.start ?: return Status("지금", Tone.WARN)
        val left = start - WorkDay.minute(now)
        return if (left > 0) Status("${left}분 뒤 · ${clock(start)}", Tone.WARN) else Status("지금 · ${hours(item)}", Tone.WARN)
    }

    private fun booked(from: Long, now: Long): String {
        val minute = WorkDay.minute(from)
        val day = WorkDay.of(from)
        val today = WorkDay.of(now)
        return if (day == today) "${clock(minute)}에 시작" else "${Day.near(day, today)}에 시작"
    }
}
