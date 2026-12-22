package com.honestfamily.dashboard.voice

class SpeechEnd(
    private val waitMs: Long,
    private val pauseMs: Long,
    private val frameMs: Long = SpeechDetector.FRAME_MS,
    private val maxMs: Long = MAX_MS,
) {
    enum class Step { WAITING, SPEAKING, DONE, NOTHING }

    var step = Step.WAITING
        private set

    var spokenMs = 0L
        private set

    private var passedMs = 0L
    private var quietMs = 0L
    private val recent = BooleanArray(START_WINDOW)
    private var next = 0

    fun push(chance: Float): Step {
        if (step == Step.DONE || step == Step.NOTHING) return step
        passedMs += frameMs
        val speech = chance >= if (step == Step.SPEAKING) KEEP else START
        recent[next] = speech
        next = (next + 1) % recent.size
        if (step == Step.WAITING) {
            if (recent.count { it } >= START_COUNT) {
                step = Step.SPEAKING
                spokenMs = START_COUNT * frameMs
                quietMs = 0
            } else if (passedMs >= waitMs) {
                step = Step.NOTHING
            }
            return step
        }
        if (speech) {
            spokenMs += frameMs
            quietMs = 0
        } else {
            quietMs += frameMs
        }
        val pause = if (spokenMs < SHORT_MS) pauseMs + SHORT_EXTRA_MS else pauseMs
        if (quietMs >= pause || passedMs >= maxMs) step = Step.DONE
        return step
    }

    companion object {
        const val MAX_MS = 180_000L
        private const val START = 0.5f
        private const val KEEP = 0.35f
        private const val START_WINDOW = 10
        private const val START_COUNT = 6
        private const val SHORT_MS = 1200L
        private const val SHORT_EXTRA_MS = 700L
    }
}
