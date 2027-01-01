package com.honestfamily.finder

class CallRun(
    val times: List<Long> = emptyList(),
    val open: Boolean = false,
    val last: Long = NEVER,
    val since: Long = NEVER,
) {
    val enough: Boolean get() = times.size >= NEEDED

    fun rang(now: Long, logged: List<Logged> = emptyList()): CallRun =
        if (same(now)) CallRun(times, true, last, since) else CallRun(earlier(now, logged) + now, true, now, since)

    fun ended(): CallRun = CallRun(times, false, last, since)

    fun answered(now: Long): CallRun = CallRun(emptyList(), false, last, now)

    fun forget(now: Long): CallRun = CallRun(emptyList(), open, last, now)

    fun text(): String = (listOf(if (open) OPEN else SHUT, last, since) + times).joinToString(" ")

    private fun same(now: Long): Boolean = last != NEVER && now - last in 0 until (if (open) LONGEST_MS else SHORTEST_MS)

    private fun earlier(now: Long, logged: List<Logged>): List<Long> {
        val counted = times.filter { now - it in 0 until WINDOW_MS }
        val recent = logged.filter { now - it.at in 0 until WINDOW_MS && (it.at > since || since > now) }.sortedBy { it.at }
        val missed = recent.takeLastWhile { it.missed }.map { it.at }
        return when {
            recent.isNotEmpty() && missed.isEmpty() -> emptyList()
            missed.size > counted.size -> missed
            else -> counted
        }
    }

    companion object {
        const val NEEDED = 2
        const val WINDOW_MS = 300_000L
        private const val LONGEST_MS = 120_000L
        private const val SHORTEST_MS = 2_000L
        private const val NEVER = Long.MIN_VALUE
        private const val OPEN = "open"
        private const val SHUT = "shut"

        fun of(text: String?): CallRun {
            val parts = text?.split(' ') ?: return CallRun()
            val last = parts.getOrNull(1)?.toLongOrNull() ?: return CallRun()
            val since = parts.getOrNull(2)?.toLongOrNull() ?: return CallRun()
            return CallRun(parts.drop(3).mapNotNull { it.toLongOrNull() }, parts.first() == OPEN, last, since)
        }
    }
}
