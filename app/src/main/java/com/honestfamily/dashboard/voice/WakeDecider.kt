package com.honestfamily.dashboard.voice

class WakeDecider(
    private val threshold: Float,
    average: Int = 2,
    private val refractoryFrames: Int = 25,
) {
    private val recent = FloatArray(average.coerceAtLeast(1))
    private var seen = 0
    private var next = 0
    private var wait = 0

    var level = 0f
        private set

    fun push(score: Float): Boolean {
        recent[next] = score
        next = (next + 1) % recent.size
        if (seen < recent.size) seen++
        level = if (seen < recent.size) 0f else recent.sum() / recent.size
        if (wait > 0) {
            wait--
            return false
        }
        if (level < threshold) return false
        wait = refractoryFrames
        return true
    }

    fun reset() {
        recent.fill(0f)
        seen = 0
        next = 0
        wait = 0
        level = 0f
    }
}
