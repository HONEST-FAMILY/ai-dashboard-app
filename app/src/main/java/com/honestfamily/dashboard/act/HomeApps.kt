package com.honestfamily.dashboard.act

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ApplicationInfo
import androidx.core.content.ContextCompat

class HomeApps(private val context: Context) {
    @Volatile private var shown: List<Pair<String, String>>? = null

    @Volatile
    var stale = true
        private set

    init {
        val changes = IntentFilter().apply {
            addAction(Intent.ACTION_PACKAGE_ADDED)
            addAction(Intent.ACTION_PACKAGE_REMOVED)
            addAction(Intent.ACTION_PACKAGE_CHANGED)
            addDataScheme("package")
        }
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                stale = true
            }
        }
        ContextCompat.registerReceiver(context, receiver, changes, ContextCompat.RECEIVER_NOT_EXPORTED)
    }

    fun all(): List<Pair<String, String>> = shown ?: read()

    fun read(): List<Pair<String, String>> = try {
        stale = false
        val packages = context.packageManager
        val home = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val rows = packages.queryIntentActivities(home, 0).filter { it.activityInfo.packageName != context.packageName }
        rows.map { it.activityInfo.packageName to it.loadLabel(packages).toString() }.also { shown = it }
    } catch (e: Exception) {
        stale = true
        shown.orEmpty()
    }

    fun has(app: String): Boolean = all().any { it.first == app } || installed(app)?.enabled == true

    fun label(app: String?): String? =
        all().firstOrNull { it.first == app }?.second ?: app?.let { installed(it) }?.loadLabel(context.packageManager)?.toString()

    private fun installed(app: String): ApplicationInfo? = try {
        context.packageManager.getApplicationInfo(app, 0)
    } catch (e: Exception) {
        null
    }
}
