package com.honestfamily.dashboard

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.honestfamily.dashboard.watch.WatchApp
import com.honestfamily.dashboard.watch.WatchUpdateActivity
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

object AppUpdate {
    private const val PREFS = "app_update"
    private const val KEY_CHECKED = "checked_at"
    private const val KEY_TOLD = "told_code"
    private const val KEY_TOLD_WATCH = "told_watch_code"
    private const val EVERY_MS = 6 * 60 * 60 * 1000L
    private const val CHANNEL = "app_update"
    private const val NOTICE_ID = 2940
    private const val WATCH_NOTICE_ID = 2950
    private const val RELEASE = "https://github.com/HONEST-FAMILY/ai-dashboard-app/releases/download/latest"

    data class Version(val code: Int, val name: String)
    class Newest(val phone: Version, val watch: Version?)

    fun check(context: Context) {
        val app = context.applicationContext
        val prefs = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val now = System.currentTimeMillis()
        if (now - prefs.getLong(KEY_CHECKED, 0) < EVERY_MS) return
        Thread {
            val newest = newest() ?: return@Thread
            prefs.edit().putLong(KEY_CHECKED, now).apply()
            compare(app, newest, WatchApp::now)
        }.start()
    }

    fun compare(context: Context, newest: Newest, watchNow: (Context) -> Version?) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (due(newest.phone, BuildConfig.VERSION_CODE, prefs.getInt(KEY_TOLD, 0)) && tell(context, newest.phone)) {
            prefs.edit().putInt(KEY_TOLD, newest.phone.code).apply()
        }
        val told = prefs.getInt(KEY_TOLD_WATCH, 0)
        val watch = newest.watch?.takeIf { it.code > told } ?: return
        val now = watchNow(context) ?: return
        if (due(watch, now.code, told) && tellWatch(context, now, watch)) prefs.edit().putInt(KEY_TOLD_WATCH, watch.code).apply()
    }

    fun due(newest: Version, now: Int, told: Int): Boolean = newest.code > now && newest.code > told

    fun parse(text: String): Newest? = try {
        val json = JSONObject(text)
        Newest(version(json.getJSONObject("phone")), json.optJSONObject("watch")?.let { version(it) })
    } catch (e: Exception) {
        null
    }

    private fun version(json: JSONObject) = Version(json.getInt("code"), json.getString("name"))

    private fun newest(): Newest? {
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL("$RELEASE/version.json").openConnection() as HttpURLConnection).apply {
                connectTimeout = 10_000
                readTimeout = 10_000
                useCaches = false
            }
            if (conn.responseCode == 200) parse(conn.inputStream.bufferedReader().use { it.readText() }) else null
        } catch (e: Exception) {
            null
        } finally {
            conn?.disconnect()
        }
    }

    private fun tell(context: Context, version: Version): Boolean = notify(
        context,
        NOTICE_ID,
        31,
        Intent(Intent.ACTION_VIEW, Uri.parse("$RELEASE/ai-dashboard.apk")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        "AI 대시보드 앱 ${version.name}이 나왔어요",
        "눌러서 받은 뒤 지금 앱 위에 그대로 설치하세요"
    )

    private fun tellWatch(context: Context, now: Version, newest: Version): Boolean = notify(
        context,
        WATCH_NOTICE_ID,
        41,
        WatchUpdateActivity.intent(context, now, newest),
        context.getString(R.string.watch_update_title),
        "지금 ${now.name} → 새 버전 ${newest.name}, 눌러서 방법 보기"
    )

    private fun notify(context: Context, id: Int, code: Int, open: Intent, title: String, text: String): Boolean {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (!manager.areNotificationsEnabled()) return false
        manager.createNotificationChannel(NotificationChannel(CHANNEL, "앱 새 버전", NotificationManager.IMPORTANCE_DEFAULT))
        val notice = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_schedule)
            .setColor(ContextCompat.getColor(context, R.color.ic_launcher_bg))
            .setContentTitle(title)
            .setContentText(text)
            .setAutoCancel(true)
            .setContentIntent(PendingIntent.getActivity(context, code, open, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE))
            .build()
        return try {
            manager.notify(id, notice)
            true
        } catch (e: SecurityException) {
            false
        }
    }
}
