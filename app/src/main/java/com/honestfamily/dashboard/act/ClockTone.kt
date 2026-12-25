package com.honestfamily.dashboard.act

import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.min
import kotlin.math.sin

object ClockTone {
    const val RATE = 44_100
    private const val CYCLE_S = 2.7
    private const val BEAT_S = 0.17
    private const val NOTE_S = 0.32
    private val NOTES = listOf(987.77, 1318.51, 987.77, 1318.51, 987.77, 1567.98)
    private val PARTS = listOf(1.0 to 0.62, 2.0 to 0.24, 3.0 to 0.14)
    private val made: ShortArray by lazy { make() }

    fun samples(): ShortArray = made

    private fun make(): ShortArray {
        val mix = DoubleArray((RATE * CYCLE_S).toInt())
        NOTES.forEachIndexed { at, pitch ->
            val from = (at * BEAT_S * RATE).toInt()
            for (n in 0 until (NOTE_S * RATE).toInt()) {
                val t = n.toDouble() / RATE
                val shape = min(1.0, t / 0.006) * exp(-t * 9) * min(1.0, (NOTE_S - t) / 0.02)
                mix[from + n] += shape * PARTS.sumOf { (times, share) -> share * sin(2 * PI * pitch * times * t) }
            }
        }
        val peak = mix.maxOf { if (it < 0) -it else it }
        return ShortArray(mix.size) { (mix[it] / peak * 0.95 * Short.MAX_VALUE).toInt().toShort() }
    }
}
