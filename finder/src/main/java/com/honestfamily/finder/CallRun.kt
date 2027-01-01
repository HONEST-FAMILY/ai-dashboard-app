package com.honestfamily.finder

class CallRun(val times: List<Long> = emptyList(), val open: Boolean = false, val last: Long = NEVER) {
    val enough: Boolean get() = times.size >= NEEDED

    fun rang(now: Long): CallRun = if (same(now)) {
        CallRun(times, true, last)
    } else {
        CallRun(times.filter { now - it in 0 until WINDOW_MS } + now, true, now)
    }

    fun ended(): CallRun = CallRun(times, false, last)

    fun answered(): CallRun = CallRun(emptyList(), false, last)

    fun forget(): CallRun = CallRun(emptyList(), open, last)

    fun text(): String = (listOf(if (open) OPEN else SHUT, last) + times).joinToString(" ")

    private fun same(now: Long): Boolean = last != NEVER && now - last in 0 until (if (open) LONGEST_MS else SHORTEST_MS)

    companion object {
        const val NEEDED = 2
        const val WINDOW_MS = 300_000L
        private const val LONGEST_MS = 120_000L
        private const val SHORTEST_MS = 3_000L
        private const val NEVER = Long.MIN_VALUE
        private const val OPEN = "open"
        private const val SHUT = "shut"

        fun of(text: String?): CallRun {
            val parts = text?.split(' ') ?: return CallRun()
            val last = parts.getOrNull(1)?.toLongOrNull() ?: return CallRun()
            return CallRun(parts.drop(2).mapNotNull { it.toLongOrNull() }, parts.first() == OPEN, last)
        }
    }
}
