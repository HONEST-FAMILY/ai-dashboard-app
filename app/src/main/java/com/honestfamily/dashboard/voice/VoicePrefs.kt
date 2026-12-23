package com.honestfamily.dashboard.voice

import android.content.Context

enum class Sensitivity(val key: String) { LOW("low"), NORMAL("normal"), HIGH("high") }

object VoicePrefs {
    private const val PREFS = "voice_orders"
    private const val KEY_ON = "on"
    private const val KEY_SENSITIVITY = "sensitivity"
    private const val KEY_EARPHONE = "earphone"
    private const val KEY_NAMES = "earphone_names"
    private const val KEY_OFFERED = "offered"
    private const val KEY_BATTERY_ASKED = "battery_asked"
    private const val KEY_BATTERY_FREE = "battery_free"
    private const val KEY_EXIT_SEEN = "exit_seen"
    private const val KEY_LIMITED = "limited_until"

    fun on(context: Context): Boolean = prefs(context).getBoolean(KEY_ON, false)

    fun setOn(context: Context, on: Boolean) = prefs(context).edit().putBoolean(KEY_ON, on).apply()

    fun sensitivity(context: Context): Sensitivity {
        val key = prefs(context).getString(KEY_SENSITIVITY, null)
        return Sensitivity.entries.firstOrNull { it.key == key } ?: Sensitivity.NORMAL
    }

    fun setSensitivity(context: Context, value: Sensitivity) =
        prefs(context).edit().putString(KEY_SENSITIVITY, value.key).apply()

    fun earphone(context: Context): Boolean = prefs(context).getBoolean(KEY_EARPHONE, true)

    fun setEarphone(context: Context, on: Boolean) = prefs(context).edit().putBoolean(KEY_EARPHONE, on).apply()

    fun isEarphone(context: Context, name: String): Boolean = MicRule.isEarphone(name) || name in added(context)

    fun onlyMine(context: Context, name: String): Boolean = MicRule.onlyMine(name) || name in added(context)

    fun addEarphone(context: Context, name: String) =
        prefs(context).edit().putStringSet(KEY_NAMES, added(context) + name).apply()

    private fun added(context: Context): Set<String> = prefs(context).getStringSet(KEY_NAMES, null) ?: emptySet()

    fun offered(context: Context): Boolean = prefs(context).getBoolean(KEY_OFFERED, false)

    fun setOffered(context: Context) = prefs(context).edit().putBoolean(KEY_OFFERED, true).apply()

    fun batteryAsked(context: Context): Boolean = prefs(context).getBoolean(KEY_BATTERY_ASKED, false)

    fun setBatteryAsked(context: Context) = prefs(context).edit().putBoolean(KEY_BATTERY_ASKED, true).apply()

    fun batteryFree(context: Context): Boolean? =
        if (prefs(context).contains(KEY_BATTERY_FREE)) prefs(context).getBoolean(KEY_BATTERY_FREE, false) else null

    fun setBatteryFree(context: Context, free: Boolean) = prefs(context).edit().putBoolean(KEY_BATTERY_FREE, free).apply()

    fun exitSeen(context: Context): Long = prefs(context).getLong(KEY_EXIT_SEEN, 0)

    fun setExitSeen(context: Context, at: Long) = prefs(context).edit().putLong(KEY_EXIT_SEEN, at).apply()

    fun limitedUntil(context: Context): Long = prefs(context).getLong(KEY_LIMITED, 0)

    fun setLimitedUntil(context: Context, at: Long) = prefs(context).edit().putLong(KEY_LIMITED, at).apply()

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
}
