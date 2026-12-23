package com.honestfamily.dashboard.voice

class MicCompare {
    private val said = ArrayDeque<Long>()
    private val answered = ArrayDeque<Long>()
    private var countedTo = NEVER
    private var spoken = 0
    private var covered = 0
    private var misses = 0
    private var calledAt = NEVER
    private var metAt = NEVER
    private var faintSince = NEVER

    @Volatile
    var weak = false
        private set

    val proven: Boolean get() = metAt != NEVER || covered >= PROOF_BLOCKS

    @Synchronized
    fun phone(now: Long, speech: Boolean) {
        if (speech) said.addLast(now)
        judge(now)
    }

    @Synchronized
    fun earphone(now: Long, speech: Boolean) {
        if (speech) answered.addLast(now)
        judge(now)
    }

    @Synchronized
    fun alone(now: Long, loudness: Double) {
        if (loudness >= FAINT) {
            faintSince = NEVER
            return
        }
        if (faintSince == NEVER) faintSince = now
        if (now - faintSince >= FAINT_MS) weak = true
    }

    @Synchronized
    fun phoneHeardCall(now: Long) {
        if (calledAt == NEVER) calledAt = now
    }

    @Synchronized
    fun earphoneHeardCall(now: Long) {
        metAt = now
        calledAt = NEVER
        misses = 0
        weak = false
    }

    @Synchronized
    fun reset() {
        said.clear()
        answered.clear()
        countedTo = NEVER
        spoken = 0
        covered = 0
        misses = 0
        calledAt = NEVER
        metAt = NEVER
        faintSince = NEVER
        weak = false
    }

    private fun judge(now: Long) {
        said.forEach {
            if (it > countedTo && now - it >= LATE_MS) {
                countedTo = it
                spoken++
                if (matched(it)) covered++
            }
        }
        if (calledAt != NEVER && now - calledAt >= LATE_MS) judgeCall()
        if (!proven && spoken >= LONG_BLOCKS && covered < spoken * LITTLE) weak = true
        while (said.isNotEmpty() && now - said.first() > KEEP_MS) said.removeFirst()
        while (answered.isNotEmpty() && now - answered.first() > KEEP_MS) answered.removeFirst()
    }

    private fun judgeCall() {
        val part = said.filter { it in calledAt - CALL_MS..calledAt }
        calledAt = NEVER
        if (part.size < CALL_BLOCKS) return
        if (part.count { matched(it) } >= part.size * SOME) {
            misses = 0
            return
        }
        misses++
        if (!proven || misses >= 2) weak = true
    }

    private fun matched(at: Long): Boolean = answered.any { it in at - EARLY_MS..at + LATE_MS }

    companion object {
        const val LATE_MS = 700L
        private const val EARLY_MS = 300L
        private const val KEEP_MS = 4_000L
        private const val CALL_MS = 1_600L
        private const val CALL_BLOCKS = 4
        private const val SOME = 0.25
        private const val LITTLE = 0.1
        private const val LONG_BLOCKS = 250
        private const val PROOF_BLOCKS = 12
        private const val FAINT = 4.0
        private const val FAINT_MS = 20_000L
        private const val NEVER = Long.MIN_VALUE
    }
}
