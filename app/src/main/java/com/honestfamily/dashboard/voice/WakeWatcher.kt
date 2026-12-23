package com.honestfamily.dashboard.voice

import kotlin.math.sqrt

interface WakeScorer {
    fun accept(pcm: ShortArray, length: Int, onScore: (Float) -> Unit)
    fun reset()
    fun close() = Unit
}

class WakeWatcher(
    private val scorer: WakeScorer,
    private val decider: WakeDecider,
    private val gate: Double = GATE,
) {
    private val past = ShortArray(PAST)
    private var pastAt = 0
    private var pastSize = 0
    private val powers = PowerWindow(CALL_BLOCKS)
    private var awakeSamples = 0
    private var closed = false

    var score = 0f
        private set

    var loudness = 0.0
        private set

    @Volatile
    var missed = 0f
        private set

    var strict: Boolean
        get() = decider.strict
        set(value) {
            decider.strict = value
        }

    val level: Float get() = decider.level

    val awake: Boolean get() = awakeSamples > 0

    @Synchronized
    fun accept(pcm: ShortArray, length: Int): Boolean {
        if (closed) return false
        loudness = loudnessOf(pcm, length)
        powers.push(loudness * loudness)
        val wasAwake = awake
        if (loudness >= gate) awakeSamples = STAY_AWAKE else awakeSamples = maxOf(0, awakeSamples - length)
        var heard = false
        missed = 0f
        val take: (Float) -> Unit = {
            score = maxOf(score * FALL, it)
            if (decider.push(it)) heard = true
            missed = maxOf(missed, decider.missed)
        }
        when {
            awake && !wasAwake -> {
                scorer.reset()
                decider.reset()
                val before = remembered(REPLAY)
                scorer.accept(before, before.size, take)
                scorer.accept(pcm, length, take)
            }
            awake -> scorer.accept(pcm, length, take)
            else -> score = 0f
        }
        remember(pcm, length)
        return heard
    }

    @Synchronized
    fun lately(): ShortArray = remembered(PAST)

    @Synchronized
    fun loudestSecond(): Double = sqrt(powers.loudest(SECOND_BLOCKS))

    @Synchronized
    fun close() {
        if (closed) return
        closed = true
        scorer.close()
    }

    @Synchronized
    fun reset() {
        if (closed) return
        pastAt = 0
        pastSize = 0
        awakeSamples = 0
        powers.clear()
        score = 0f
        scorer.reset()
        decider.reset()
    }

    private fun remember(pcm: ShortArray, length: Int) {
        for (i in 0 until length) {
            past[pastAt] = pcm[i]
            pastAt = (pastAt + 1) % past.size
        }
        pastSize = minOf(past.size, pastSize + length)
    }

    private fun remembered(most: Int): ShortArray {
        val size = minOf(most, pastSize)
        val start = (pastAt - size + past.size) % past.size
        return ShortArray(size) { past[(start + it) % past.size] }
    }

    companion object {
        const val GATE = 40.0
        private const val PAST = 16000 * 3
        private const val REPLAY = 16000 * 2
        private const val STAY_AWAKE = 16000 * 3
        private const val FALL = 0.85f
        private const val CALL_BLOCKS = 25
        private const val SECOND_BLOCKS = 12

        fun loudnessOf(pcm: ShortArray, length: Int): Double {
            if (length <= 0) return 0.0
            var sum = 0.0
            var mean = 0.0
            for (i in 0 until length) mean += pcm[i]
            mean /= length
            for (i in 0 until length) {
                val v = pcm[i] - mean
                sum += v * v
            }
            return sqrt(sum / length)
        }
    }
}
