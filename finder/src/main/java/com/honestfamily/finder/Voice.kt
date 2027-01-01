package com.honestfamily.finder

import android.Manifest
import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.media.AudioManager
import android.os.BatteryManager
import android.os.PowerManager
import android.os.SystemClock
import androidx.core.content.ContextCompat

object Voice {
    private const val KEY = "voice"
    private const val TRYING = "voice_trying"
    private const val REST_MS = 15_000L

    @Volatile private var trying = false

    fun on(context: Context): Boolean = Shelf.of(context).getBoolean(KEY, false)

    fun set(context: Context, on: Boolean) = Shelf.of(context).edit().putBoolean(KEY, on).remove(TRYING).apply()

    fun fell(context: Context): Boolean = !trying && Shelf.of(context).getBoolean(TRYING, false)

    fun <T> tried(context: Context, act: () -> T): T {
        trying = true
        Shelf.of(context).edit().putBoolean(TRYING, true).commit()
        return act().also {
            Shelf.of(context).edit().remove(TRYING).commit()
            trying = false
        }
    }

    fun allowed(context: Context): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

    fun wanted(context: Context): Boolean =
        on(context) && allowed(context) && RingService.running == null && rested() && Quiet.now(context) && !inHand(context) && !charging(context) && !talking(context)

    private fun rested(): Boolean = RingService.endedAt == 0L || SystemClock.elapsedRealtime() - RingService.endedAt > REST_MS

    private fun inHand(context: Context): Boolean {
        val power = context.getSystemService(Context.POWER_SERVICE) as PowerManager
        val lock = context.getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager
        return power.isInteractive && !lock.isKeyguardLocked
    }

    private fun charging(context: Context): Boolean {
        val battery = ContextCompat.registerReceiver(context, null, IntentFilter(Intent.ACTION_BATTERY_CHANGED), ContextCompat.RECEIVER_EXPORTED)
        return (battery?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0) != 0
    }

    private fun talking(context: Context): Boolean =
        (context.getSystemService(Context.AUDIO_SERVICE) as AudioManager).mode != AudioManager.MODE_NORMAL
}
