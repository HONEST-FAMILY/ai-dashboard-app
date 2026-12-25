package com.honestfamily.dashboard.act

import android.content.Context
import android.content.Intent
import android.os.SystemClock

class HomeApps(private val context: Context) {
    @Volatile private var shown: List<Pair<String, String>>? = null
    @Volatile private var readAt = 0L

    val stale: Boolean get() = shown == null || SystemClock.elapsedRealtime() - readAt > KEEP_MS

    fun all(): List<Pair<String, String>> = shown ?: read()

    fun read(): List<Pair<String, String>> = try {
        val packages = context.packageManager
        val home = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val rows = packages.queryIntentActivities(home, 0).filter { it.activityInfo.packageName != context.packageName }
        rows.map { it.activityInfo.packageName to it.loadLabel(packages).toString() }.also {
            shown = it
            readAt = SystemClock.elapsedRealtime()
        }
    } catch (e: Exception) {
        shown.orEmpty()
    }

    fun has(app: String): Boolean = all().any { it.first == app } || try {
        context.packageManager.getApplicationInfo(app, 0).enabled
    } catch (e: Exception) {
        false
    }

    fun label(app: String?): String? = all().firstOrNull { it.first == app }?.second

    companion object {
        private const val KEEP_MS = 5 * 60_000L
    }
}
