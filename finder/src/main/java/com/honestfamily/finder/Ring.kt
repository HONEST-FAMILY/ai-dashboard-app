package com.honestfamily.finder

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.content.ContextCompat

enum class Why { CALL, VOICE, TRY }

object Ring {
    const val WHY = "why"
    const val WHO = "who"
    const val STOP = "com.honestfamily.finder.STOP"
    private const val SOON_MS = 200L
    private const val LATE = 31

    fun start(context: Context, why: Why, who: String = "") {
        try {
            ContextCompat.startForegroundService(context, intent(context, RingService::class.java, why, who))
        } catch (e: Exception) {
            later(context, why, who)
        }
    }

    fun stop(context: Context) {
        RingService.running?.stop(false)
    }

    fun stopIntent(context: Context): PendingIntent =
        PendingIntent.getBroadcast(context, 1, Intent(context, RingReceiver::class.java).setAction(STOP), PendingIntent.FLAG_IMMUTABLE)

    private fun later(context: Context, why: Why, who: String) {
        val alarms = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        if (Build.VERSION.SDK_INT >= LATE && !alarms.canScheduleExactAlarms()) return
        val turn = PendingIntent.getBroadcast(
            context,
            2,
            intent(context, RingReceiver::class.java, why, who),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, System.currentTimeMillis() + SOON_MS, turn)
    }

    private fun intent(context: Context, to: Class<*>, why: Why, who: String) = Intent(context, to).putExtra(WHY, why.name).putExtra(WHO, who)
}
