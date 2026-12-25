package com.honestfamily.dashboard.voice

import kotlin.math.log10
import kotlin.math.sqrt

class VoicedSound(private val most: Int = MOST) {
    private var samples = ShortArray(16_000)
    private var size = 0
    private var frame = ShortArray(SpeechDetector.FRAME)
    private var filled = 0

    val ms: Long get() = size / PER_MS

    val pcm: ShortArray get() = samples.copyOf(size)

    fun add(pcm: ShortArray, length: Int, detector: SpeechDetector, onFrame: (Float, Double) -> Unit) {
        var at = 0
        while (at < length) {
            val take = minOf(length - at, frame.size - filled)
            System.arraycopy(pcm, at, frame, filled, take)
            detector.accept(frame, filled, take) { chance ->
                if (chance >= VOICED) keep(frame, frame.size)
                onFrame(chance, WakeWatcher.loudnessOf(frame, frame.size))
            }
            filled += take
            at += take
            if (filled == frame.size) filled = 0
        }
    }

    fun copy(): VoicedSound = VoicedSound(most).also { it.keep(samples, size) }

    fun join(other: VoicedSound) = keep(other.samples, other.size)

    fun loudness(): Double {
        if (size == 0) return 0.0
        var sum = 0.0
        for (i in 0 until size) sum += samples[i].toDouble() * samples[i]
        return sqrt(sum / size)
    }

    fun keep(from: ShortArray, length: Int) {
        val take = minOf(length, most - size)
        if (take <= 0) return
        if (size + take > samples.size) samples = samples.copyOf(minOf(most, maxOf(samples.size * 2, size + take)))
        System.arraycopy(from, 0, samples, size, take)
        size += take
    }

    companion object {
        private const val PER_MS = 16L
        private const val MOST = 16_000 * 20
        private const val VOICED = 0.4f

        fun louder(reply: Double, asked: Double): Double = 20 * log10(maxOf(reply, 1.0) / maxOf(asked, 1.0))
    }
}
