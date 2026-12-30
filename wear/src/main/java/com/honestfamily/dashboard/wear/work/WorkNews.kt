package com.honestfamily.dashboard.wear.work

object WorkNews {
    private const val NEW_MS = 3L * 60 * 60 * 1000
    private const val QUIET_MS = 60L * 60 * 1000
    private const val QUIET_UNTIL = 7
    private const val KEEP = 300

    fun mark(item: WorkItem): Long? {
        val ai = item.ai ?: return null
        if (ai.busy || !ai.open || item.closed) return null
        return ai.run ?: ai.until?.let { -it }
    }

    fun of(board: WorkBoard, before: WorkBoard?, heard: Set<Long>?, now: Long): List<WorkItem> {
        if (heard == null) return emptyList()
        return (if (before?.others == null) board.items else board.all)
            .filter { item -> mark(item)?.let { it !in heard } == true }
            .filter { now - (it.ai?.until ?: 0) < NEW_MS }
            .sortedWith(compareBy<WorkItem> { if (it.date > board.day) 2 else if (it.lastDay < board.day) 1 else 0 }.thenByDescending { it.date })
            .distinctBy { it.issue }
            .sortedByDescending { it.ai?.until }
    }

    fun heard(board: WorkBoard, before: Set<Long>?): Set<Long> {
        val now = board.all.mapNotNull { mark(it) }
        return (before.orEmpty() - now.toSet() + now).toList().takeLast(KEEP).toSet()
    }

    fun quiet(now: Long, actedAt: Long): Boolean = WorkDay.hour(now) < QUIET_UNTIL && now - actedAt > QUIET_MS

    fun untilLoud(now: Long): Long {
        val hour = 60L * 60 * 1000
        return (QUIET_UNTIL - WorkDay.hour(now)) * hour - now % hour + 5000
    }
}

object WorkBeat {
    private const val SECOND = 1000L
    private const val MINUTE = 60 * SECOND
    private const val HOUR = 60 * MINUTE
    private const val LEAST = 55 * SECOND
    private const val MOST = 15 * MINUTE
    private const val PATIENT = 3

    fun lost(missed: Int): Boolean = missed >= PATIENT

    fun next(board: WorkBoard?, now: Long, cellular: Boolean, actedAt: Long, notices: Boolean, missed: Int = 0, near: Boolean = false): Long {
        if (board == null || !notices) return HOUR
        if (WorkNews.quiet(now, actedAt)) return minOf(HOUR, WorkNews.untilLoud(now))
        val look = board.look?.times(SECOND) ?: if (board.items.any { it.ai?.moving == true }) MINUTE else 5 * MINUTE
        val slow = (if (cellular) 3 else 1) shl (missed - PATIENT + 1).coerceIn(0, if (near) 1 else 4)
        val booked = board.items.mapNotNull { it.ai?.takeIf { ai -> ai.state == Ai.BOOK }?.from }.map { it - now + 2 * MINUTE }
        return (booked.filter { it > 0 } + look * slow).min().coerceIn(LEAST, MOST)
    }
}
