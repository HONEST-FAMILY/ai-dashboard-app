package com.honestfamily.dashboard.voice

import kotlin.math.PI
import kotlin.math.sin

class Sound(val rate: Int, val samples: ShortArray) {
    val ms: Long get() = samples.size * 1000L / rate

    companion object {
        fun cue(rate: Int): Sound {
            val length = rate * CUE_MS / 1_000
            val samples = ShortArray(length * CUE_HZ.size)
            CUE_HZ.forEachIndexed { step, hz ->
                for (i in 0 until length) {
                    val fade = sin(PI * i / length)
                    samples[step * length + i] = (sin(2 * PI * hz * i / rate) * fade * CUE_LEVEL).toInt().toShort()
                }
            }
            return Sound(rate, samples)
        }

        fun wav(bytes: ByteArray): Sound? {
            if (bytes.size < 44 || word(bytes, 0) != "RIFF" || word(bytes, 8) != "WAVE") return null
            var at = 12
            var rate = 0
            var channels = 0
            var bits = 0
            while (at + 8 <= bytes.size) {
                val name = word(bytes, at)
                val size = int(bytes, at + 4)
                val from = at + 8
                if (name == "fmt " && from + 16 <= bytes.size) {
                    channels = short(bytes, from + 2)
                    rate = int(bytes, from + 4)
                    bits = short(bytes, from + 14)
                }
                if (name == "data") {
                    if (rate <= 0 || channels !in 1..2 || bits != 16) return null
                    val end = if (size <= 0 || from + size > bytes.size) bytes.size else from + size
                    val step = channels * 2
                    val count = (end - from) / step
                    return Sound(rate, ShortArray(count) { short(bytes, from + it * step).toShort() })
                }
                if (size < 0) return null
                at = from + size + (size and 1)
            }
            return null
        }

        private const val CUE_MS = 70
        private const val CUE_LEVEL = 5_200
        private val CUE_HZ = doubleArrayOf(784.0, 1_046.5)

        private fun word(bytes: ByteArray, at: Int): String = String(bytes, at, 4, Charsets.US_ASCII)

        private fun short(bytes: ByteArray, at: Int): Int =
            (bytes[at].toInt() and 0xFF) or ((bytes[at + 1].toInt() and 0xFF) shl 8)

        private fun int(bytes: ByteArray, at: Int): Int = short(bytes, at) or (short(bytes, at + 2) shl 16)
    }
}
