package com.honestfamily.dashboard.wear.work

import com.honestfamily.dashboard.wear.workout.Day

enum class Tone { PLAIN, GOOD, WARN, BAD, BLUE, FAINT }

data class Status(val text: String, val tone: Tone, val shorter: List<String> = emptyList())

object WorkText {
    private const val MINUTE = 60_000L
    private const val JUST = "방금 시작"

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
            minutes < 1 -> JUST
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
        Ai.DONE -> byAi("다 했어요", Tone.GOOD)
        Ai.PART -> byAi("덜 끝냈어요", Tone.WARN)
        Ai.ASK -> byAi("물어봐요", Tone.WARN)
        Ai.STUCK -> byAi("시작 못 했어요", Tone.BAD)
        else -> byAi("멈췄어요", Tone.BAD)
    }

    private fun byAi(what: String, tone: Tone) = Status("AI가 $what", tone, listOf(what))

    private fun Status.with(more: String) = copy(text = "$text · $more", shorter = listOf(text) + shorter)

    fun working(ai: Ai, now: Long): Status = when (ai.state) {
        Ai.SENT -> Status("맡기는 중", Tone.BLUE)
        Ai.WAIT -> Status("순서 기다리는 중", Tone.BLUE, listOf("기다리는 중"))
        Ai.BOOK -> ai.from?.let { booked(it, now) }?.let { Status("$it 시작 예정", Tone.FAINT, listOf(it)) } ?: Status("예약해 뒀어요", Tone.FAINT)
        else -> when (val time = ai.from?.let { span(now - it) }) {
            null -> Status("하는 중", Tone.BLUE)
            JUST -> Status("방금 시작했어요", Tone.BLUE, listOf(JUST))
            else -> Status("$time 하는 중", Tone.BLUE, listOf(time))
        }
    }

    fun brief(item: WorkItem, now: Long, fresh: Boolean): String? = when {
        Lineup.due(item, WorkDay.minute(now)) -> hours(item)
        fresh -> item.ai?.let { ended(it).text }
        else -> later(item, now)
    }

    fun status(item: WorkItem, now: Long, fresh: Boolean): Status? {
        val ai = item.ai
        if (item.waiting) return Status("보내는 중", Tone.FAINT)
        if (ai?.busy == true) return working(ai, now)
        if (Lineup.due(item, WorkDay.minute(now)) && item.date <= WorkDay.of(now)) return dueNow(item, now)
        if (ai != null && ai.open && fresh) {
            return ended(ai).let { s -> ai.until?.let { s.with(ago(now - it)) } ?: s }
        }
        if (item.closed) return Status("이슈는 끝났어요", Tone.FAINT)
        if (ai != null && ai.open) return ended(ai).let { if (ai.state == Ai.DONE) Status("AI 끝남", Tone.FAINT) else it }
        return null
    }

    fun later(item: WorkItem, now: Long): String? =
        if (Lineup.due(item, WorkDay.minute(now)) && item.date <= WorkDay.of(now)) null else hours(item)

    fun named(project: String?, title: String): String = if (project == null || title.contains(project)) title else "$project · $title"

    fun day(item: WorkItem, today: String): String? = if (item.lastDay == today || item.date == today) null else near(if (item.lastDay < today) item.lastDay else item.date, today)

    private fun near(date: String, today: String): String = Day.near(date, today).substringBefore(' ')

    private fun dueNow(item: WorkItem, now: Long): Status {
        val start = item.start ?: return Status("지금", Tone.WARN)
        val left = start - WorkDay.minute(now)
        if (left > 0) return Status("${left}분 뒤", Tone.WARN).with(clock(start))
        val from = Status("지금", Tone.WARN).with(clock(start))
        val all = hours(item) ?: return from
        return if (all == clock(start)) from else Status("지금 · $all", Tone.WARN, listOf(from.text) + from.shorter)
    }

    private fun booked(from: Long, now: Long): String {
        val minute = WorkDay.minute(from)
        val day = WorkDay.of(from)
        val today = WorkDay.of(now)
        return if (day == today) clock(minute) else near(day, today)
    }
}
