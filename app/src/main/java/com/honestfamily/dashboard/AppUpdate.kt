package com.honestfamily.dashboard

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

object AppUpdate {
    private const val PREFS = "app_update"
    private const val KEY_CHECKED = "checked_at"
    private const val KEY_TOLD = "told_code"
    private const val EVERY_MS = 6 * 60 * 60 * 1000L
    private const val CHANNEL = "app_update"
    private const val NOTICE_ID = 2940
    private const val RELEASE = "https://github.com/HONEST-FAMILY/ai-dashboard-app/releases/download/latest"

    class Version(val code: Int, val name: String)

    fun check(context: Context) {
        val app = context.applicationContext
        val prefs = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val now = System.currentTimeMillis()
        if (now - prefs.getLong(KEY_CHECKED, 0) < EVERY_MS) return
        Thread {
            val newest = newest() ?: return@Thread
            prefs.edit().putLong(KEY_CHECKED, now).apply()
            if (newest.code <= BuildConfig.VERSION_CODE || newest.code <= prefs.getInt(KEY_TOLD, 0)) return@Thread
            if (tell(app, newest)) prefs.edit().putInt(KEY_TOLD, newest.code).apply()
        }.start()
    }

    fun parse(text: String): Version? = try {
        val phone = JSONObject(text).getJSONObject("phone")
        Version(phone.getInt("code"), phone.getString("name"))
    } catch (e: Exception) {
        null
    }

    private fun newest(): Version? {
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

    private fun tell(context: Context, version: Version): Boolean {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (!manager.areNotificationsEnabled()) return false
        manager.createNotificationChannel(NotificationChannel(CHANNEL, "앱 새 버전", NotificationManager.IMPORTANCE_DEFAULT))
        val open = PendingIntent.getActivity(
            context,
            31,
            Intent(Intent.ACTION_VIEW, Uri.parse("$RELEASE/ai-dashboard.apk")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notice = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_schedule)
            .setColor(ContextCompat.getColor(context, R.color.ic_launcher_bg))
            .setContentTitle("AI 대시보드 앱 ${version.name}이 나왔어요")
            .setContentText("눌러서 받은 뒤 지금 앱 위에 그대로 설치하세요")
            .setAutoCancel(true)
            .setContentIntent(open)
            .build()
        return try {
            manager.notify(NOTICE_ID, notice)
            true
        } catch (e: SecurityException) {
            false
        }
    }
}
