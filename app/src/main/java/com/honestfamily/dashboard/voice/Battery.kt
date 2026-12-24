package com.honestfamily.dashboard.voice

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.PowerManager
import android.provider.Settings
import com.honestfamily.dashboard.ReminderScheduler

object Battery {
    fun free(context: Context): Boolean =
        (context.getSystemService(Context.POWER_SERVICE) as PowerManager).isIgnoringBatteryOptimizations(context.packageName)

    fun note(context: Context) {
        val now = free(context)
        if (VoicePrefs.batteryFree(context) == now) return
        VoicePrefs.setBatteryFree(context, now)
        if (now) ReminderScheduler.restore(context)
        ListenLog.add(context, "battery", "free" to now)
    }

    @SuppressLint("BatteryLife")
    fun ask(context: Context): Intent =
        Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.fromParts("package", context.packageName, null))

    fun list(): Intent = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
}
