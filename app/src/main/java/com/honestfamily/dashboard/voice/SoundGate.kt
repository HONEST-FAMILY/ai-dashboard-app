package com.honestfamily.dashboard.voice

class SoundGate(private val least: Double = LEAST, private val most: Double = MOST, private val over: Double = OVER) {
    var floor = most / over
        private set

    val limit: Double get() = (floor * over).coerceIn(least, most)

    fun opens(loudness: Double): Boolean {
        val opens = loudness >= limit
        val next = if (loudness < floor) floor + (loudness - floor) * FALL else floor * RISE
        floor = next.coerceIn(STILL, most / over)
        return opens
    }

    companion object {
        private const val LEAST = 10.0
        private const val MOST = 40.0
        private const val OVER = 1.6
        private const val STILL = 1.0
        private const val FALL = 0.2
        private const val RISE = 1.01
    }
}
