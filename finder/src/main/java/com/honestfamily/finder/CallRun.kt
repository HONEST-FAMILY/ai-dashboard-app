package com.honestfamily.finder

class CallRun(
    val times: List<Long> = emptyList(),
    val open: Boolean = false,
    val last: Long = NEVER,
    val since: Long = NEVER,
    val who: String = NOBODY,
) {
    val enough: Boolean get() = times.size >= NEEDED

    fun rang(now: Long, who: String, logged: List<Logged> = emptyList()): CallRun =
        if (same(now, who)) CallRun(times, true, last, since, who) else CallRun(earlier(now, who, logged) + now, true, now, since, who)

    fun ended(): CallRun = CallRun(times, false, last, since, who)

    fun answered(now: Long): CallRun = CallRun(emptyList(), false, last, now, who)

    fun forget(now: Long): CallRun = CallRun(emptyList(), open, last, now, who)

    fun text(): String = (listOf(if (open) OPEN else SHUT, last, since, who) + times).joinToString(" ")

    private fun same(now: Long, who: String): Boolean =
        who == this.who && last != NEVER && now - last in 0 until (if (open) LONGEST_MS else SHORTEST_MS)

    private fun earlier(now: Long, who: String, logged: List<Logged>): List<Long> {
        val counted = if (who == this.who) times.filter { now - it in 0 until WINDOW_MS } else emptyList()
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
        private const val NOBODY = "-"
        private const val OPEN = "open"
        private const val SHUT = "shut"

        fun of(text: String?): CallRun {
            val parts = text?.split(' ') ?: return CallRun()
            val last = parts.getOrNull(1)?.toLongOrNull() ?: return CallRun()
            val since = parts.getOrNull(2)?.toLongOrNull() ?: return CallRun()
            return CallRun(parts.drop(4).mapNotNull { it.toLongOrNull() }, parts.first() == OPEN, last, since, parts.getOrElse(3) { NOBODY })
        }
    }
}
