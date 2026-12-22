package com.honestfamily.dashboard.timer

import kotlin.math.PI
import kotlin.math.min
import kotlin.math.sin

object CountdownTone {
    const val RATE = 48000
    const val LEAD_MS = 1500
    const val TICKS = 5
    const val TAIL_MS = 900
    const val BEFORE_END_MS = LEAD_MS + TICKS * 1000
    const val TOTAL_MS = BEFORE_END_MS + TAIL_MS

    fun samples(): ShortArray {
        val out = ShortArray(frames(TOTAL_MS))
        for (i in 0 until TICKS) tone(out, LEAD_MS + i * 1000, 90, 880.0)
        tone(out, BEFORE_END_MS, 600, 1320.0)
        return out
    }

    fun frames(ms: Int): Int = (ms.toLong() * RATE / 1000).toInt()

    fun skipFrames(leftMs: Long): Int = frames((BEFORE_END_MS - leftMs).coerceIn(0, TOTAL_MS.toLong()).toInt())

    private fun tone(out: ShortArray, startMs: Int, lengthMs: Int, frequency: Double) {
        val start = frames(startMs)
        val length = frames(lengthMs)
        val edge = frames(8)
        for (i in 0 until length) {
            val at = start + i
            if (at >= out.size) return
            val fade = min(1.0, min(i, length - 1 - i).toDouble() / edge)
            out[at] = (sin(2 * PI * frequency * i / RATE) * fade * 0.72 * Short.MAX_VALUE).toInt().toShort()
        }
    }
}
