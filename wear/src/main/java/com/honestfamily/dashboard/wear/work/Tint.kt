package com.honestfamily.dashboard.wear.work

import kotlin.math.pow
import kotlin.math.roundToInt

object Tint {
    private const val GROUND = 0x1C2027
    private const val ENOUGH = 7.0
    private const val STEPS = 20

    fun of(hex: String?): Int? {
        val color = hex?.removePrefix("#")?.takeIf { it.length == 6 }?.toIntOrNull(16) ?: return null
        return (0..STEPS).map { lift(color, it.toFloat() / STEPS) }.first { contrast(it) >= ENOUGH || it == 0xFFFFFF }
    }

    fun contrast(color: Int, ground: Int = GROUND): Double {
        val (dark, light) = listOf(light(color), light(ground)).sorted()
        return (light + 0.05) / (dark + 0.05)
    }

    private fun lift(color: Int, share: Float): Int = parts(color).fold(0) { all, part -> (all shl 8) or (part + (255 - part) * share).roundToInt() }

    private fun light(color: Int): Double = parts(color)
        .map { it / 255.0 }
        .map { if (it <= 0.03928) it / 12.92 else ((it + 0.055) / 1.055).pow(2.4) }
        .let { (r, g, b) -> 0.2126 * r + 0.7152 * g + 0.0722 * b }

    private fun parts(color: Int): List<Int> = listOf(color shr 16 and 0xFF, color shr 8 and 0xFF, color and 0xFF)
}
