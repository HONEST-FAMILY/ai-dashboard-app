package com.honestfamily.finder

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.core.content.IntentCompat
import androidx.core.content.PackageManagerCompat
import androidx.core.content.UnusedAppRestrictionsConstants

enum class Need { FAMILY, CALLS, NOTICES, AWAKE, KEPT }

object Needs {
    val CALLS = arrayOf(Manifest.permission.READ_PHONE_STATE, Manifest.permission.READ_CALL_LOG)
    private val LIMITED = setOf(
        UnusedAppRestrictionsConstants.API_30_BACKPORT,
        UnusedAppRestrictionsConstants.API_30,
        UnusedAppRestrictionsConstants.API_31,
    )

    fun left(context: Context): List<Need> = Need.entries.filterNot { met(context, it) }

    fun met(context: Context, need: Need): Boolean = when (need) {
        Need.FAMILY -> Family.all(context).isNotEmpty()
        Need.CALLS -> CALLS.all { ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED }
        Need.NOTICES -> NotificationManagerCompat.from(context).areNotificationsEnabled()
        Need.AWAKE -> (context.getSystemService(Context.POWER_SERVICE) as PowerManager).isIgnoringBatteryOptimizations(context.packageName)
        Need.KEPT -> kept(context)
    }

    @SuppressLint("BatteryLife")
    fun awake(context: Context): Intent =
        Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.fromParts("package", context.packageName, null))

    fun kept(context: Context, packageName: String): Intent = IntentCompat.createManageUnusedAppRestrictionsIntent(context, packageName)

    fun about(context: Context): Intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))

    fun notices(context: Context): Intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)

    private fun kept(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < 30) return true
        return try {
            PackageManagerCompat.getUnusedAppRestrictionsStatus(context).get() !in LIMITED
        } catch (e: Exception) {
            true
        }
    }
}
