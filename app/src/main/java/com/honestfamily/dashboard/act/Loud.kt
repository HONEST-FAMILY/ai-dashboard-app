package com.honestfamily.dashboard.act

import android.media.AudioDeviceInfo
import kotlin.math.abs
import kotlin.math.roundToInt

object Loud {
    private val EARS = setOf(
        AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
        AudioDeviceInfo.TYPE_BLE_HEADSET,
        AudioDeviceInfo.TYPE_WIRED_HEADPHONES,
        AudioDeviceInfo.TYPE_WIRED_HEADSET,
        AudioDeviceInfo.TYPE_USB_HEADSET,
    )

    fun unheard(used: Set<Int>, present: Set<Int>): Set<Int> {
        val speaker = setOf(AudioDeviceInfo.TYPE_BUILTIN_SPEAKER).filter { it in present && it !in used }
        val ears = if (used.any { it in EARS }) emptyList() else present.filter { it in EARS }.take(1)
        return (speaker + ears).toSet()
    }

    fun aim(now: Int, low: Int, high: Int, by: Int?, to: Int?): Int {
        val span = high - low
        val aim = when {
            to != null -> low + (to.coerceIn(0, 100) * span / 100.0).roundToInt().coerceAtLeast(if (to > 0) 1 else 0)
            by == null || by == 0 -> now
            else -> now + (if (by > 0) 1 else -1) * (abs(by) * span / 100.0).roundToInt().coerceAtLeast(1)
        }
        return aim.coerceIn(low, high)
    }
}
