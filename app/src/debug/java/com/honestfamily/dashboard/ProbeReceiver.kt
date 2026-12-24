package com.honestfamily.dashboard

import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Base64
import android.util.Log
import com.google.android.gms.tasks.Tasks
import com.google.android.gms.wearable.Wearable
import com.honestfamily.dashboard.watch.WatchApp
import java.util.concurrent.TimeUnit

class ProbeReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val wait = goAsync()
        val app = context.applicationContext
        Thread {
            val key = intent.getStringExtra("key")
            val said = try {
                when (intent.getStringExtra("do")) {
                    "news" -> news(app, intent)
                    "clear" -> listOf(2940, 2950).forEach { app.getSystemService(NotificationManager::class.java).cancel(it) }.let { "cleared" }
                    "real" -> "${WatchApp.now(app)} ${nodes(app)}"
                    "used" -> "${WatchApp::class.java.getDeclaredMethod("used", Context::class.java).apply { isAccessible = true }.invoke(WatchApp, app)}"
                    else -> "?"
                }
            } catch (e: Exception) {
                "$e"
            }
            Log.i("QaProbe", "$key $said")
            wait.finish()
        }.start()
    }

    private fun news(app: Context, intent: Intent): String {
        val newest = AppUpdate.parse(String(Base64.decode(intent.getStringExtra("json"), Base64.DEFAULT))) ?: return "unread"
        val code = intent.getIntExtra("watch", 0)
        var asked = false
        AppUpdate.compare(app, newest) {
            asked = true
            if (code > 0) AppUpdate.Version(code, intent.getStringExtra("name").orEmpty()) else null
        }
        return "compared asked=$asked"
    }

    private fun nodes(app: Context): String = try {
        "nodes=${Tasks.await(Wearable.getNodeClient(app).connectedNodes, 20, TimeUnit.SECONDS).map { it.displayName }}"
    } catch (e: Exception) {
        "$e"
    }
}
