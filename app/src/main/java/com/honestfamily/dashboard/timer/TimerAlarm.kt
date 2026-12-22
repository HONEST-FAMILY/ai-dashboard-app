package com.honestfamily.dashboard.timer

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.SystemClock

object TimerAlarm {
    const val BEFORE_END_MS = 7_500L
    private const val LEAST_MS = 1_000L

    fun set(context: Context, afterMs: Long) {
        val alarms = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        if (afterMs < LEAST_MS || (Build.VERSION.SDK_INT >= 31 && !alarms.canScheduleExactAlarms())) {
            alarms.cancel(wake(context))
            return
        }
        try {
            alarms.setExactAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, SystemClock.elapsedRealtime() + afterMs, wake(context))
        } catch (e: SecurityException) {
        }
    }

    fun clear(context: Context) = (context.getSystemService(Context.ALARM_SERVICE) as AlarmManager).cancel(wake(context))

    private fun wake(context: Context): PendingIntent = PendingIntent.getForegroundService(
        context,
        6,
        Intent(context, TimerService::class.java).setAction(TimerService.ACTION_WAKE),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )
}
