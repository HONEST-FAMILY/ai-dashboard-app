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
    private const val AT = "at"
    private const val SOON_MS = 200L
    private const val STALE_MS = 60_000L
    private const val LATE = 31

    fun start(context: Context, why: Why, who: String = "") {
        try {
            ContextCompat.startForegroundService(context, intent(context, RingService::class.java, why, who))
        } catch (e: Exception) {
            later(context, why, who)
        }
    }

    fun stop(context: Context) {
        callOver(context)
        RingService.running?.stop()
    }

    fun callEnded(context: Context) {
        callOver(context)
        RingService.running?.callEnded()
    }

    fun due(context: Context, intent: Intent): Boolean =
        System.currentTimeMillis() - intent.getLongExtra(AT, 0L) < STALE_MS &&
            (intent.getStringExtra(WHY) != Why.CALL.name || Calls.ringing(context))

    fun stopIntent(context: Context): PendingIntent =
        PendingIntent.getBroadcast(context, 1, Intent(context, RingReceiver::class.java).setAction(STOP), PendingIntent.FLAG_IMMUTABLE)

    private fun callOver(context: Context) {
        turn(context, Why.CALL, "", PendingIntent.FLAG_NO_CREATE)?.cancel()
        Notices(context).notAlone()
    }

    private fun later(context: Context, why: Why, who: String) {
        val alarms = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        if (Build.VERSION.SDK_INT >= LATE && !alarms.canScheduleExactAlarms()) return
        val turn = turn(context, why, who, PendingIntent.FLAG_UPDATE_CURRENT) ?: return
        alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, System.currentTimeMillis() + SOON_MS, turn)
    }

    private fun turn(context: Context, why: Why, who: String, flag: Int): PendingIntent? = PendingIntent.getBroadcast(
        context,
        2,
        intent(context, RingReceiver::class.java, why, who).putExtra(AT, System.currentTimeMillis()),
        PendingIntent.FLAG_IMMUTABLE or flag,
    )

    private fun intent(context: Context, to: Class<*>, why: Why, who: String) = Intent(context, to).putExtra(WHY, why.name).putExtra(WHO, who)
}
