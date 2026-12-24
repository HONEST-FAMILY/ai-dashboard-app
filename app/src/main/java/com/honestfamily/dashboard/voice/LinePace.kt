package com.honestfamily.dashboard.voice

enum class LineFault(val key: String) { SILENT("silent"), FAST("fast"), SLOW("slow") }

class LinePace {
    private var openedAt = 0L
    private var at = 0L
    private var roomMs = 0L
    private var ahead = 0.0
    private var behind = 0.0
    private var times = 0

    fun opened(now: Long, roomMs: Long) {
        openedAt = now
        at = now
        this.roomMs = roomMs
        ahead = 0.0
        behind = 0.0
    }

    fun fault(blockMs: Long, now: Long): LineFault? {
        val passed = now - at
        at = now
        val most = roomMs + FAST_MS
        ahead = (ahead + blockMs - passed * DRIFT).coerceIn(0.0, most + OVER_MS)
        behind = (behind + passed - blockMs * SLACK).coerceIn(0.0, SLOW_MS + OVER_MS)
        val fault = when {
            ahead > most -> LineFault.FAST
            behind > SLOW_MS -> LineFault.SLOW
            else -> null
        }
        val since = now - openedAt
        if (fault == null) {
            if (since >= WELL_MS) times = 0
            return null
        }
        if (since < WAITS_MS[minOf(times, WAITS_MS.size - 1)]) return null
        times++
        return fault
    }

    companion object {
        val WAITS_MS = longArrayOf(0L, 15_000L, 30_000L, 60_000L, 5 * 60_000L)
        private const val DRIFT = 1.01
        private const val SLACK = 1.25
        private const val FAST_MS = 1_000.0
        private const val SLOW_MS = 10_000.0
        private const val OVER_MS = 10.0
        private const val WELL_MS = 60_000L
    }
}
