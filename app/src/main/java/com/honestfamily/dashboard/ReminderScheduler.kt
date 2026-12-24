package com.honestfamily.dashboard

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.os.Build
import com.honestfamily.dashboard.voice.VoiceNews
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

// 웹 스케줄에 설정한 "알림 시점"(1분·10분·1시간·1일·7일 전)을 읽어 실제 폰 알림으로 예약한다.
object ReminderScheduler {
    private const val PREFS = "hf_dashboard"
    private const val KEY_SCHEDULED = "reminder_codes"
    private const val KEY_ALARMS = "voice_alarms"
    private const val KEY_ALARMS_OK = "voice_alarms_ok"
    private const val AHEAD_MS = 14 * 24 * 60 * 60_000L
    private val EXEC = Executors.newSingleThreadExecutor()
    private val asked = AtomicBoolean(false)

    fun sync(context: Context) {
        val appCtx = context.applicationContext
        if (AppConfig.widgetToken(appCtx) == null || !asked.compareAndSet(false, true)) return
        EXEC.execute {
            asked.set(false)
            if (!syncNow(appCtx)) ReminderWorker.soon(appCtx)
        }
    }

    @Synchronized
    fun syncNow(context: Context): Boolean {
        val renewed = AppConfig.renewWidgetToken(context)
        val token = AppConfig.widgetToken(context) ?: return true
        if (renewed) WearSync.pushToken(context, token)
        val day = SimpleDateFormat("yyyy-MM-dd", Locale.KOREA)
        val now = System.currentTimeMillis()
        val span = "from=${day.format(Date(now))}&to=${day.format(Date(now + AHEAD_MS))}"
        val schedules = renew(context, token, "/schedules?$span&mine=1", KEY_SCHEDULED, Reminders::ofSchedules)
        val alarms = renew(context, token, "/voice/alarms", KEY_ALARMS, Reminders::ofAlarms)
        if (alarms != null) prefs(context).edit().putBoolean(KEY_ALARMS_OK, alarms).apply()
        VoiceNews.sync(context, token)
        return schedules == true && alarms == true
    }

    @Synchronized
    fun restore(context: Context) {
        val now = System.currentTimeMillis()
        val rows = listOf(KEY_SCHEDULED, KEY_ALARMS).flatMap { Reminders.read(prefs(context).getString(it, null)) }
        rows.filter { it.at > now }.forEach { set(context, it) }
    }

    fun rings(context: Context): Boolean =
        exact(manager(context)) && ReminderReceiver.allowed(context) && prefs(context).getBoolean(KEY_ALARMS_OK, false)

    private fun renew(context: Context, token: String, path: String, key: String, read: (String, Long) -> List<Reminder>): Boolean? {
        val answer = Api.request(path, token)
        if (answer.code < 0) return null
        val rows = try {
            read(answer.body.orEmpty(), System.currentTimeMillis())
        } catch (e: Exception) {
            return false
        }
        val prefs = prefs(context)
        val keys = rows.map { it.key }.toSet()
        Reminders.read(prefs.getString(key, null)).filter { it.key !in keys }.forEach { manager(context).cancel(pendingFor(context, it)) }
        prefs.edit().putString(key, Reminders.write(rows)).apply()
        rows.forEach { set(context, it) }
        return true
    }

    private fun set(context: Context, row: Reminder) {
        val am = manager(context)
        val pi = pendingFor(context, row)
        try {
            if (exact(am)) {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, row.at, pi)
            } else {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, row.at, pi)
            }
        } catch (e: Exception) {
            am.set(AlarmManager.RTC_WAKEUP, row.at, pi)
        }
    }

    private fun exact(am: AlarmManager): Boolean = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || am.canScheduleExactAlarms()

    private fun manager(context: Context) = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager

    private fun prefs(context: Context): SharedPreferences = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private fun pendingFor(context: Context, row: Reminder): PendingIntent {
        val intent = Intent(context, ReminderReceiver::class.java)
            .setAction("com.honestfamily.dashboard.${row.key}")
            .putExtra(ReminderReceiver.EXTRA_TITLE, row.title)
            .putExtra(ReminderReceiver.EXTRA_TEXT, row.text)
            .putExtra(ReminderReceiver.EXTRA_NOTIF_ID, row.code)
            .putExtra(ReminderReceiver.EXTRA_TAG, row.tag)
        return PendingIntent.getBroadcast(context, row.code, intent, Widgets.piFlags(false))
    }
}
