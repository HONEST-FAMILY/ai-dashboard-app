package com.honestfamily.finder

import kotlin.math.acos
import kotlin.math.sqrt

class Tilt {
    var held = false
        private set

    private val now = DoubleArray(3)
    private val rest = DoubleArray(3)
    private var count = 0
    private var turnedAt = NEVER
    private var stillAt = NEVER

    fun feel(x: Float, y: Float, z: Float, ms: Long): Boolean {
        val weight = if (count == 0) 1.0 else SHARE
        now[0] += (x - now[0]) * weight
        now[1] += (y - now[1]) * weight
        now[2] += (z - now[2]) * weight
        if (count++ < SETTLE) {
            now.copyInto(rest)
            return false
        }
        val angle = angle()
        return if (held) laid(angle, ms) else lifted(angle, ms)
    }

    private fun lifted(angle: Double, ms: Long): Boolean {
        if (angle < TURNED) {
            turnedAt = NEVER
            return false
        }
        if (turnedAt == NEVER) turnedAt = ms
        if (ms - turnedAt < TURNED_MS) return false
        now.copyInto(rest)
        held = true
        stillAt = ms
        return true
    }

    private fun laid(angle: Double, ms: Long): Boolean {
        if (angle > STILL) {
            now.copyInto(rest)
            stillAt = ms
            return false
        }
        if (ms - stillAt < STILL_MS) return false
        now.copyInto(rest)
        held = false
        turnedAt = NEVER
        return true
    }

    private fun angle(): Double {
        val size = length(now) * length(rest)
        if (size == 0.0) return 0.0
        val cos = (now[0] * rest[0] + now[1] * rest[1] + now[2] * rest[2]) / size
        return Math.toDegrees(acos(cos.coerceIn(-1.0, 1.0)))
    }

    private fun length(of: DoubleArray) = sqrt(of[0] * of[0] + of[1] * of[1] + of[2] * of[2])

    private companion object {
        const val NEVER = -1L
        const val SHARE = 0.15
        const val SETTLE = 15
        const val TURNED = 25.0
        const val TURNED_MS = 250L
        const val STILL = 5.0
        const val STILL_MS = 5_000L
    }
}
