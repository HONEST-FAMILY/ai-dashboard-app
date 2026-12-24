package com.honestfamily.dashboard.voice

class CalmDown(private val waitsMs: LongArray = WAITS_MS) {
    private var times = 0
    private var missedAt = 0L
    private var until = 0L

    @Synchronized
    fun missed(now: Long) {
        if (now - missedAt >= FORGET_MS) times = 0
        until = now + waitsMs[minOf(times, waitsMs.size - 1)]
        missedAt = now
        times++
    }

    @Synchronized
    fun answered() {
        times = 0
        until = 0
    }

    @Synchronized
    fun on(now: Long): Boolean = now < until

    companion object {
        val WAITS_MS = longArrayOf(5 * 60_000L, 15 * 60_000L, 30 * 60_000L)
        const val FORGET_MS = 60 * 60_000L
    }
}
