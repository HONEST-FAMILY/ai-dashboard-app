package com.honestfamily.dashboard.voice

class WakeDecider(
    private val threshold: Float,
    average: Int = 2,
    private val refractoryFrames: Int = 25,
    strictly: Float = STRICTLY,
) {
    private val strictly = maxOf(threshold, strictly)
    private val recent = FloatArray(average.coerceAtLeast(1))
    private var seen = 0
    private var next = 0
    private var wait = 0
    private var tried = 0
    private var peak = 0f

    @Volatile
    var strict = false

    var level = 0f
        private set

    var missed = 0f
        private set

    fun push(score: Float): Boolean {
        recent[next] = score
        next = (next + 1) % recent.size
        if (seen < recent.size) seen++
        level = if (seen < recent.size) 0f else recent.sum() / recent.size
        missed = 0f
        if (wait > 0) {
            wait--
            return false
        }
        if (level < if (strict) strictly else threshold) {
            nearly()
            return false
        }
        tried = 0
        wait = refractoryFrames
        return true
    }

    fun reset() {
        recent.fill(0f)
        seen = 0
        next = 0
        wait = 0
        level = 0f
        tried = 0
        missed = 0f
    }

    private fun nearly() {
        val near = level >= threshold
        if (!strict || (!near && tried !in 1 until TRY_FRAMES)) {
            tried = 0
            return
        }
        peak = if (tried == 0) level else maxOf(peak, level)
        if (++tried == TRY_FRAMES) missed = peak
    }

    companion object {
        const val STRICTLY = 0.7f
        const val TRY_FRAMES = 8
    }
}
