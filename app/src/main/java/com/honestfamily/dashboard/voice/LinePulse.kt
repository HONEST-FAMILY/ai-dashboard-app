package com.honestfamily.dashboard.voice

class LinePulse {
    private var since = 0L
    private var times = 0

    fun opened(now: Long) {
        since = now
    }

    fun gone(alive: Boolean, now: Long): Boolean {
        if (alive) {
            since = now
            times = 0
            return false
        }
        if (now - since < WAITS_MS[minOf(times, WAITS_MS.size - 1)]) return false
        times++
        return true
    }

    companion object {
        val WAITS_MS = longArrayOf(15_000L, 30_000L, 60_000L, 5 * 60_000L)
    }
}
