package com.honestfamily.dashboard.wear.work

object WorkNews {
    private const val NEW_MS = 3L * 60 * 60 * 1000
    private const val QUIET_MS = 60L * 60 * 1000
    private const val QUIET_UNTIL = 7
    private const val KEEP = 300

    fun mark(item: WorkItem): Long? {
        val ai = item.ai ?: return null
        if (ai.busy || !ai.open) return null
        return ai.run ?: ai.until?.let { -it }
    }

    fun of(board: WorkBoard, heard: Set<Long>?, now: Long): List<WorkItem> {
        if (heard == null) return emptyList()
        return board.items
            .filter { item -> mark(item)?.let { it !in heard } == true }
            .filter { now - (it.ai?.until ?: 0) < NEW_MS }
            .sortedWith(compareBy<WorkItem> { if (it.date > board.day) 2 else if (it.lastDay < board.day) 1 else 0 }.thenByDescending { it.date })
            .distinctBy { it.issue }
            .sortedByDescending { it.ai?.until }
    }

    fun heard(board: WorkBoard, before: Set<Long>?): Set<Long> {
        val now = board.items.mapNotNull { mark(it) }
        return (before.orEmpty() - now.toSet() + now).toList().takeLast(KEEP).toSet()
    }

    fun quiet(now: Long, actedAt: Long): Boolean = WorkDay.hour(now) < QUIET_UNTIL && now - actedAt > QUIET_MS

    fun untilLoud(now: Long): Long {
        val hour = 60L * 60 * 1000
        return (QUIET_UNTIL - WorkDay.hour(now)) * hour - now % hour + 5000
    }
}

object WorkBeat {
    private const val MINUTE = 60_000L

    const val USED = 10
    const val OFTEN = 20
    const val AT_TIMES = 30

    fun next(board: WorkBoard?, now: Long, cellular: Boolean, actedAt: Long, notices: Boolean, bucket: Int = USED): Long {
        if (board == null || !notices) return 60 * MINUTE
        if (WorkNews.quiet(now, actedAt)) return minOf(60 * MINUTE, WorkNews.untilLoud(now))
        val least = when {
            bucket <= USED -> 0
            bucket <= OFTEN -> 6
            bucket <= AT_TIMES -> 30
            else -> 60
        } * MINUTE
        val moving = if (board.items.any { it.ai?.moving == true }) (if (cellular) 5 else 3) * MINUTE else 15 * MINUTE
        val booked = board.items.mapNotNull { it.ai?.takeIf { ai -> ai.state == Ai.BOOK }?.from }.map { it - now + 2 * MINUTE }
        return (booked + moving).filter { it > 0 }.min().coerceAtLeast(maxOf(MINUTE, least))
    }
}
