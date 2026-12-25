package com.honestfamily.dashboard.act

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import com.honestfamily.dashboard.voice.VoiceSettingsActivity
import java.time.ZoneId

object Clocks {
    const val RING_MS = 5 * 60_000L
    private const val PREFS = "clocks"
    private const val ROWS = "rows"
    private const val LATE_MS = 10 * 60_000L
    private const val EARLY_MS = 1_500L
    private const val CODE = 52
    private const val SCREEN = 53

    fun all(context: Context): List<Clock> = Clock.read(prefs(context).getString(ROWS, null))

    fun ringing(context: Context): List<Clock> {
        val now = System.currentTimeMillis()
        return if (ClockService.running == null) emptyList() else all(context).filter { it.at <= now + EARLY_MS && it.days.isEmpty() }
    }

    @Synchronized
    fun set(context: Context, clock: Clock) {
        val before = all(context).filter { it.isFor(clock.id) }
        before.forEach { forget(context, it) }
        write(context, all(context) - before.toSet() + clock)
        arm(context, clock)
        ClockService.running?.changed()
    }

    @Synchronized
    fun stop(context: Context, id: String?, all: Boolean): Boolean {
        val rows = all(context)
        val gone = when {
            all -> rows
            id != null -> rows.filter { it.isFor(id) }
            else -> ringing(context).ifEmpty {
                if (ClockService.justEnded()) return true
                listOfNotNull(rows.minByOrNull { it.at })
            }
        }
        remove(context, gone)
        return gone.isNotEmpty()
    }

    @Synchronized
    fun quiet(context: Context) = remove(context, ringing(context))

    @Synchronized
    fun again(context: Context) = ringing(context).forEach { set(context, it.again(System.currentTimeMillis())) }

    @Synchronized
    fun due(context: Context, id: String) {
        val now = System.currentTimeMillis()
        val clock = all(context).firstOrNull { it.id == id && it.at <= now + EARLY_MS } ?: return
        val ring = if (clock.days.isEmpty()) clock else clock.again(now).copy(at = clock.at)
        val next = if (clock.days.isEmpty()) null else clock.after(maxOf(now, clock.at), ZoneId.systemDefault())
        write(context, all(context).filter { it.id != clock.id && it.id != ring.id } + listOfNotNull(next, ring))
        next?.let { arm(context, it) }
        ClockNotices(context).hide(clock)
        ClockService.ring(context)
    }

    @Synchronized
    fun over(context: Context): List<Clock> {
        val now = System.currentTimeMillis()
        val gone = all(context).filter { it.days.isEmpty() && it.at + RING_MS <= now }
        if (gone.isNotEmpty()) write(context, all(context) - gone.toSet())
        return gone
    }

    @Synchronized
    fun restore(context: Context) {
        if (ClockService.running != null) return
        val now = System.currentTimeMillis()
        val (late, coming) = all(context).partition { it.at <= now }
        val (soon, gone) = late.partition { now - it.at < LATE_MS }
        val again = soon.map { if (it.days.isEmpty()) it.copy(at = now + 1_000) else it.again(now).copy(at = now + 1_000) }
        val next = late.mapNotNull { if (it.days.isEmpty()) null else it.after(now, ZoneId.systemDefault()) }
        val rows = (coming + next + again).distinctBy { it.id }
        write(context, rows)
        rows.forEach { arm(context, it) }
        gone.forEach { ClockNotices(context).missed(it, true) }
    }

    private fun arm(context: Context, clock: Clock) {
        val alarms = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val ring = pending(context, clock)
        try {
            val screen = Intent(context, VoiceSettingsActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            val show = PendingIntent.getActivity(context, SCREEN, screen, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            alarms.setAlarmClock(AlarmManager.AlarmClockInfo(clock.at, show), ring)
        } catch (e: SecurityException) {
            alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, clock.at, ring)
        }
        if (clock.timer) ClockNotices(context).counting(clock)
    }

    private fun remove(context: Context, gone: List<Clock>) {
        gone.forEach { forget(context, it) }
        write(context, all(context) - gone.toSet())
        ClockService.running?.changed()
    }

    private fun forget(context: Context, clock: Clock) {
        (context.getSystemService(Context.ALARM_SERVICE) as AlarmManager).cancel(pending(context, clock))
        ClockNotices(context).hide(clock)
    }

    private fun pending(context: Context, clock: Clock): PendingIntent = PendingIntent.getBroadcast(
        context,
        CODE,
        Intent(context, ClockReceiver::class.java).setAction(ClockReceiver.RING).setData(Uri.fromParts("clock", clock.id, null)),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    private fun write(context: Context, rows: List<Clock>) = prefs(context).edit().putString(ROWS, Clock.write(rows)).commit()

    private fun prefs(context: Context) = context.createDeviceProtectedStorageContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE)
}
