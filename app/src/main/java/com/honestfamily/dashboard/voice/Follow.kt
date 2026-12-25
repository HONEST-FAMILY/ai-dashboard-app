package com.honestfamily.dashboard.voice

class Follow(private val least: Double = 0.0, private val frameMs: Long = SpeechDetector.FRAME_MS) {
    @Volatile
    var joined: Boolean? = null
        private set

    @Volatile
    var paused = false
        private set

    @Volatile
    var endedMs: Long? = null
        private set

    private var passedMs = 0L
    private var spokenMs = 0L
    private var quietMs = 0L

    fun push(chance: Float, loudness: Double = Double.MAX_VALUE): Boolean? {
        if (joined != null) return joined
        passedMs += frameMs
        val ended = endedMs
        if (ended == null) {
            paused = chance < QUIET
            if (paused) endedMs = passedMs - frameMs else if (passedMs >= TAIL_MS) endedMs = passedMs
            return null
        }
        if (chance >= SPEECH && loudness >= least) {
            spokenMs += frameMs
            quietMs = 0
        } else {
            quietMs += frameMs
        }
        val sinceMs = passedMs - ended
        joined = when {
            spokenMs >= ENOUGH_MS -> true
            sinceMs >= LATEST_MS -> false
            sinceMs >= WAIT_MS && (spokenMs == 0L || quietMs >= GONE_MS) -> false
            else -> null
        }
        return joined
    }

    companion object {
        private const val SPEECH = 0.5f
        private const val QUIET = 0.2f
        private const val TAIL_MS = 224L
        private const val WAIT_MS = 500L
        private const val LATEST_MS = 900L
        private const val ENOUGH_MS = 128L
        private const val GONE_MS = 160L
    }
}
