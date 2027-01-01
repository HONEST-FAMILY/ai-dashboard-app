package com.honestfamily.finder

class CallRun(val times: List<Long> = emptyList(), val open: Boolean = false) {
    val enough: Boolean get() = times.size >= NEEDED

    fun rang(now: Long): CallRun =
        if (open && now - times.last() in 0 until LONGEST_MS) this else CallRun(times.filter { now - it in 0 until WINDOW_MS } + now, true)

    fun ended(): CallRun = CallRun(times, false)

    fun forget(): CallRun = CallRun(emptyList(), open)

    fun text(): String = (listOf(if (open) OPEN else SHUT) + times).joinToString(" ")

    companion object {
        const val NEEDED = 2
        const val WINDOW_MS = 300_000L
        private const val LONGEST_MS = 120_000L
        private const val OPEN = "open"
        private const val SHUT = "shut"

        fun of(text: String?): CallRun {
            val parts = text?.split(' ') ?: return CallRun()
            val times = parts.drop(1).mapNotNull { it.toLongOrNull() }
            return CallRun(times, parts.first() == OPEN && times.isNotEmpty())
        }
    }
}
