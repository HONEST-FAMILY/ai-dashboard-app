package com.honestfamily.dashboard.act

import android.Manifest
import android.app.AlarmManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.ContextCompat
import com.honestfamily.dashboard.ChatNotificationListener
import com.honestfamily.dashboard.ConversationCollector

object ActAccess {
    const val OVERLAY = "overlay"
    const val TITLES = "titles"
    private const val PREFS = "act"
    private const val STUCK = "stuck_"

    fun overlay(context: Context): Boolean = Settings.canDrawOverlays(context)

    fun calls(context: Context): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.CALL_PHONE) == PackageManager.PERMISSION_GRANTED

    fun titles(context: Context): Boolean = ConversationCollector.hasNotificationAccess(context)

    fun alarms(context: Context): Boolean =
        Build.VERSION.SDK_INT < 31 || (context.getSystemService(Context.ALARM_SERVICE) as AlarmManager).canScheduleExactAlarms()

    fun can(context: Context): String =
        (notes(context).toList() + ("alarms" to alarms(context))).filter { it.second }.joinToString(",") { it.first }

    fun notes(context: Context): Array<Pair<String, Boolean>> =
        arrayOf(OVERLAY to overlay(context), "calls" to calls(context), TITLES to titles(context))

    fun tried(context: Context, kind: String?) {
        if (kind != null) prefs(context).edit().putBoolean(STUCK + kind, !on(context, kind)).apply()
    }

    fun stuck(context: Context, kind: String): Boolean = !on(context, kind) && prefs(context).getBoolean(STUCK + kind, false)

    private fun on(context: Context, kind: String): Boolean = if (kind == OVERLAY) overlay(context) else titles(context)

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun overlayScreens(context: Context): List<Intent> = listOf(
        Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.fromParts("package", context.packageName, null)),
        Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION),
    )

    fun titlesScreens(context: Context): List<Intent> {
        val all = Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
        if (Build.VERSION.SDK_INT < 30) return listOf(all)
        val ours = ComponentName(context, ChatNotificationListener::class.java).flattenToString()
        return listOf(
            Intent(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS).putExtra(Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME, ours),
            all,
        )
    }
}
