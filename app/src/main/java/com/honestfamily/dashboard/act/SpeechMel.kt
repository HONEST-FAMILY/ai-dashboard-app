package com.honestfamily.dashboard.act

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

class SpeechMel {
    private val window = DoubleArray(WIDTH) { (0.5 - 0.5 * cos(2 * PI * it / (WIDTH - 1))).pow(0.85) }
    private val cosines = DoubleArray(SIZE / 2) { cos(2 * PI * it / SIZE) }
    private val sines = DoubleArray(SIZE / 2) { -sin(2 * PI * it / SIZE) }
    private val swapped = IntArray(SIZE) { Integer.reverse(it) ushr (32 - BITS) }
    private val firstBin = IntArray(BANDS)
    private val weights = Array(BANDS) { band ->
        val low = mel(LOW_HZ)
        val step = (mel(HIGH_HZ) - low) / (BANDS + 1)
        val left = low + band * step
        val middle = left + step
        val right = middle + step
        val all = DoubleArray(SIZE / 2) {
            val at = mel(it * RATE / SIZE)
            when {
                at <= left || at >= right -> 0.0
                at <= middle -> (at - left) / (middle - left)
                else -> (right - at) / (right - middle)
            }
        }
        val first = all.indexOfFirst { it > 0 }
        firstBin[band] = max(first, 0)
        if (first < 0) DoubleArray(0) else all.copyOfRange(first, all.indexOfLast { it > 0 } + 1)
    }

    fun of(sound: ShortArray): FloatArray {
        val frames = frames(sound.size)
        val out = FloatArray(frames * BANDS)
        val gain = gain(sound)
        val re = DoubleArray(SIZE)
        val im = DoubleArray(SIZE)
        for (frame in 0 until frames step 2) {
            cut(sound, frame, gain, re)
            if (frame + 1 < frames) cut(sound, frame + 1, gain, im) else im.fill(0.0)
            turn(re, im)
            for (band in 0 until BANDS) {
                val row = weights[band]
                var one = 0.0
                var two = 0.0
                for (i in row.indices) {
                    val k = firstBin[band] + i
                    val other = (SIZE - k) and (SIZE - 1)
                    val a = re[k] + re[other]
                    val b = im[k] - im[other]
                    val c = im[k] + im[other]
                    val d = re[other] - re[k]
                    one += row[i] * (a * a + b * b)
                    two += row[i] * (c * c + d * d)
                }
                out[frame * BANDS + band] = ln(max(one / 4, FLOOR)).toFloat()
                if (frame + 1 < frames) out[(frame + 1) * BANDS + band] = ln(max(two / 4, FLOOR)).toFloat()
            }
        }
        return out
    }

    private fun gain(sound: ShortArray): Double {
        val blocks = DoubleArray(sound.size / BLOCK) { block ->
            var sum = 0.0
            for (i in block * BLOCK until (block + 1) * BLOCK) sum += sound[i].toDouble() * sound[i]
            sum / BLOCK / FULL / FULL
        }
        blocks.sort()
        val loud = blocks.takeLast(max(1, blocks.size / 10))
        return LEVEL / sqrt(loud.sum() / max(1, loud.size) + QUIET) / FULL
    }

    private fun cut(sound: ShortArray, frame: Int, gain: Double, out: DoubleArray) {
        val from = frame * HOP - (WIDTH - HOP) / 2
        val last = sound.size - 1
        var sum = 0.0
        for (i in 0 until WIDTH) {
            var at = from + i
            while (at < 0 || at > last) at = if (at < 0) -at - 1 else 2 * last + 1 - at
            out[i] = sound[at] * gain
            sum += out[i]
        }
        val mean = sum / WIDTH
        for (i in 0 until WIDTH) out[i] -= mean
        for (i in WIDTH - 1 downTo 1) out[i] = (out[i] - EMPHASIS * out[i - 1]) * window[i]
        out[0] = out[0] * (1 - EMPHASIS) * window[0]
        out.fill(0.0, WIDTH, SIZE)
    }

    private fun turn(re: DoubleArray, im: DoubleArray) {
        for (i in 0 until SIZE) {
            val j = swapped[i]
            if (j > i) {
                val a = re[i]
                val b = im[i]
                re[i] = re[j]
                im[i] = im[j]
                re[j] = a
                im[j] = b
            }
        }
        var size = 2
        while (size <= SIZE) {
            val step = SIZE / size
            val half = size / 2
            for (block in 0 until SIZE step size) {
                var k = 0
                for (i in block until block + half) {
                    val c = cosines[k]
                    val s = sines[k]
                    val j = i + half
                    val tr = re[j] * c - im[j] * s
                    val ti = re[j] * s + im[j] * c
                    re[j] = re[i] - tr
                    im[j] = im[i] - ti
                    re[i] += tr
                    im[i] += ti
                    k += step
                }
            }
            size *= 2
        }
    }

    private fun mel(hz: Double) = 1127.0 * ln(1.0 + hz / 700.0)

    companion object {
        const val BANDS = 80
        private const val RATE = 16_000.0
        private const val BLOCK = 320
        private const val HOP = 160
        private const val WIDTH = 400
        private const val SIZE = 512
        private const val BITS = 9
        private const val LOW_HZ = 20.0
        private const val HIGH_HZ = 7600.0
        private const val EMPHASIS = 0.97
        private const val LEVEL = 0.1
        private const val FULL = 32768.0
        private const val FLOOR = 1.1920929e-07
        private const val QUIET = 1e-10

        fun frames(samples: Int): Int = (samples + HOP / 2) / HOP
    }
}
