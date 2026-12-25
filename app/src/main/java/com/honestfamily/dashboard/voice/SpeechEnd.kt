package com.honestfamily.dashboard.voice

enum class Listening(
    val start: Float,
    val keep: Float,
    val window: Int,
    val count: Int,
    val mostMs: Long,
    val farMs: Long,
    val pauses: List<Pair<Long, Long>>,
) {
    FIRST(0.5f, 0.35f, 10, 6, 180_000, 30_000, listOf(1_200L to 1_900L, 4_000L to 1_500L, Long.MAX_VALUE to 2_300L)),
    CALLED(0.5f, 0.35f, 10, 6, 180_000, 8_000, listOf(1_200L to 1_900L, 4_000L to 1_500L, Long.MAX_VALUE to 2_300L)),
    MORE(0.5f, 0.35f, 8, 4, 60_000, 15_000, listOf(1_200L to 1_300L, 4_000L to 1_500L, Long.MAX_VALUE to 2_300L)),
    COOKING(0.6f, 0.4f, 10, 6, 20_000, 8_000, listOf(1_200L to 1_300L, 4_000L to 1_500L, Long.MAX_VALUE to 2_300L)),
    REPLY(0.4f, 0.3f, 8, 3, 10_000, 0, listOf(1_200L to 800L, Long.MAX_VALUE to 1_100L)),
    READ(0.5f, 0.35f, 10, 6, 20_000, 20_000, listOf(2_500L to 2_200L, Long.MAX_VALUE to 1_400L));

    val opening: Boolean get() = this == FIRST || this == CALLED

    val asking: Boolean get() = this != REPLY && this != READ

    fun pauseMs(spokenMs: Long): Long = pauses.first { spokenMs < it.first }.second
}

class SpeechEnd(
    private val how: Listening,
    private val waitMs: Long,
    call: Double = 0.0,
    private val frameMs: Long = SpeechDetector.FRAME_MS,
    private val stray: (() -> Boolean?)? = null,
    private val passed: (() -> Long)? = null,
) {
    enum class Step { WAITING, SPEAKING, DONE, NOTHING }

    var step = Step.WAITING
        private set

    var spokenMs = 0L
        private set

    var quietMs = 0L
        private set

    var capped = false
        private set

    val lengthMs: Long get() = if (step == Step.WAITING) 0 else passedMs - startedMs + how.count * frameMs

    private var passedMs = 0L
    private var startedMs = 0L
    private val recent = BooleanArray(how.window)
    private var next = 0
    private val least = call * call * REACH
    private val moment = PowerWindow(MOMENT)
    private val second = PowerWindow(SECOND)
    private var mine = 0.0
    private var reached = least <= 0
    private var looked = false

    fun push(chance: Float, loudness: Double = 0.0): Step {
        if (step == Step.DONE || step == Step.NOTHING) return step
        passedMs += frameMs
        val speech = chance >= if (step == Step.SPEAKING) how.keep else how.start
        val near = near(speech, loudness)
        recent[next] = speech
        next = (next + 1) % recent.size
        if (step == Step.WAITING) {
            if (recent.count { it } >= how.count) {
                step = Step.SPEAKING
                startedMs = passedMs
                spokenMs = how.count * frameMs
                quietMs = 0
            } else if (passedMs >= waitMs && !speech && (passed == null || passed.invoke() >= waitMs - EARLY_MS)) {
                step = Step.NOTHING
            }
            return step
        }
        if (near) {
            spokenMs += frameMs
            quietMs = 0
        } else {
            quietMs += frameMs
        }
        capped = tooLong(passedMs - startedMs)
        if (capped || quietMs >= how.pauseMs(spokenMs)) step = Step.DONE
        return step
    }

    private fun tooLong(ms: Long): Boolean {
        if (!looked && ms >= STRAY_MS && stray != null) {
            val found = stray.invoke()
            looked = found != null
            if (found == true) return true
        }
        return ms >= if (reached || how.farMs == 0L) how.mostMs else how.farMs
    }

    private fun near(speech: Boolean, loudness: Double): Boolean {
        if (how.farMs == 0L) return speech
        val power = loudness * loudness
        val now = moment.push(power)
        mine = maxOf(mine * FADE, second.push(if (speech) power else 0.0))
        if (mine >= least) reached = true
        return speech && now >= mine * FAR
    }

    companion object {
        const val STRAY_MS = 12_000L
        private const val EARLY_MS = 500L
        private const val MOMENT = 10
        private const val SECOND = 31
        private const val FAR = 0.08
        private const val REACH = 0.1
        private const val FADE = 0.997
    }
}
