package com.honestfamily.dashboard.voice

enum class Listening(
    val start: Float,
    val keep: Float,
    val window: Int,
    val count: Int,
    val mostMs: Long,
    val pauses: List<Pair<Long, Long>>,
) {
    FIRST(0.5f, 0.35f, 10, 6, 180_000, listOf(1_200L to 1_900L, 4_000L to 1_500L, Long.MAX_VALUE to 2_300L)),
    MORE(0.5f, 0.35f, 8, 4, 60_000, listOf(1_200L to 1_300L, 4_000L to 1_500L, Long.MAX_VALUE to 2_300L)),
    REPLY(0.4f, 0.3f, 8, 3, 10_000, listOf(1_200L to 800L, Long.MAX_VALUE to 1_100L));

    fun pauseMs(spokenMs: Long): Long = pauses.first { spokenMs < it.first }.second
}

class SpeechEnd(
    private val how: Listening,
    private val waitMs: Long,
    private val frameMs: Long = SpeechDetector.FRAME_MS,
) {
    enum class Step { WAITING, SPEAKING, DONE, NOTHING }

    var step = Step.WAITING
        private set

    var spokenMs = 0L
        private set

    private var passedMs = 0L
    private var startedMs = 0L
    private var quietMs = 0L
    private val recent = BooleanArray(how.window)
    private var next = 0

    fun push(chance: Float): Step {
        if (step == Step.DONE || step == Step.NOTHING) return step
        passedMs += frameMs
        val speech = chance >= if (step == Step.SPEAKING) how.keep else how.start
        recent[next] = speech
        next = (next + 1) % recent.size
        if (step == Step.WAITING) {
            if (recent.count { it } >= how.count) {
                step = Step.SPEAKING
                startedMs = passedMs
                spokenMs = how.count * frameMs
                quietMs = 0
            } else if (passedMs >= waitMs && !speech) {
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
        if (quietMs >= how.pauseMs(spokenMs) || passedMs - startedMs >= how.mostMs) step = Step.DONE
        return step
    }
}
