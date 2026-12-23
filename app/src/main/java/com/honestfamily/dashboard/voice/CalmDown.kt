package com.honestfamily.dashboard.voice

class CalmDown(private val waitsMs: LongArray = WAITS_MS) {
    private var times = 0
    private var missedAt = 0L
    private var until = 0L
    private var refusedAt: Long? = null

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
        refusedAt = null
    }

    @Synchronized
    fun refused(now: Long) {
        refusedAt = now
    }

    @Synchronized
    fun sinceRefused(now: Long): Long? = refusedAt?.let { now - it }

    fun calledAgain(now: Long): Boolean = (sinceRefused(now) ?: return false) in AGAIN_FROM_MS..AGAIN_TO_MS

    @Synchronized
    fun on(now: Long): Boolean = now < until

    companion object {
        val WAITS_MS = longArrayOf(60_000L, 5 * 60_000L, 15 * 60_000L)
        const val FORGET_MS = 60 * 60_000L
        const val AGAIN_FROM_MS = 1_000L
        const val AGAIN_TO_MS = 10_000L
    }
}
