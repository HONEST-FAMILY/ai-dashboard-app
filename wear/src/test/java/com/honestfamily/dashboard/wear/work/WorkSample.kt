package com.honestfamily.dashboard.wear.work

import java.time.LocalDateTime
import java.time.ZoneId

const val TODAY = "2027-01-06"
const val TOMORROW = "2027-01-07"
const val YESTERDAY = "2027-01-05"

fun at(hour: Int, minute: Int = 0, day: Int = 6): Long =
    LocalDateTime.of(2027, 1, day, hour, minute).atZone(ZoneId.of("Asia/Seoul")).toInstant().toEpochMilli()

fun work(id: Long, date: String = TODAY, position: Int = id.toInt(), ai: Ai? = null, issue: Long? = ai?.let { id + 1000 }, start: Int? = null, end: Int? = null, until: String? = null, closed: Boolean = false, project: String? = "가나다", rev: String? = null): WorkItem =
    WorkItem(
        id = id,
        title = "일 $id",
        project = project,
        projectId = project?.let { 1 },
        color = project?.let { "#2563EB" },
        date = date,
        until = until,
        start = start,
        end = end,
        position = position,
        rev = rev,
        issue = issue,
        closed = closed,
        ai = ai,
    )

fun ended(until: Long, run: Long = until / 1000, state: String = Ai.DONE, open: Boolean = true): Ai =
    Ai(state, run, until = until, open = open, summary = "끝냈습니다")

fun working(from: Long, run: Long = from / 1000): Ai = Ai(Ai.WORK, run, from = from)

fun board(vararg items: WorkItem, done: List<DoneItem> = emptyList(), day: String = TODAY, actedAt: Long = 0, others: List<WorkItem>? = null, look: Int? = null): WorkBoard =
    WorkBoard(day, 0, actedAt, items.toList(), done, listOf(Project(1, "가나다")), others, look)

fun other(id: Long, ai: Ai): WorkItem = work(id, ai = ai).copy(loose = true)
