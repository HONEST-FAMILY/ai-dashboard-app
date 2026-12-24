package com.honestfamily.dashboard.look

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.Settings
import androidx.core.content.ContextCompat

object LookPermissions {
    val ALL = listOf("contacts", "messages", "calls", "recordings", "photos", "files")
    const val EXTRA_KINDS = "kinds"
    private const val PREFS = "look"
    private const val REFUSED = "refused_"
    private const val STUCK = "stuck_"

    enum class Stuck { RESTRICTED, FIXED }

    fun granted(context: Context, kind: String): Boolean = when (kind) {
        "files" -> everyFile(context)
        "photos", "recordings" -> wanted(kind).any { allowed(context, it) } || everyFile(context)
        else -> wanted(kind).any { allowed(context, it) }
    }

    fun partly(context: Context): Boolean =
        Build.VERSION.SDK_INT >= 34 && allowed(context, Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED) &&
            !allowed(context, Manifest.permission.READ_MEDIA_IMAGES) && !everyFile(context)

    fun whole(context: Context, kind: String): Boolean = granted(context, kind) && !(kind == "photos" && partly(context))

    fun count(context: Context): Int = ALL.count { granted(context, it) }

    fun field(context: Context): String =
        ALL.filter { granted(context, it) }.joinToString(",") { if (it == "photos" && partly(context)) "photos:some" else it }.ifEmpty { "none" }

    fun screen(context: Context, kinds: List<String> = ALL): Intent =
        Intent(context, LookPermissionActivity::class.java)
            .putStringArrayListExtra(EXTRA_KINDS, ArrayList(kinds.filter { it in ALL }))
            .apply { if (context !is Activity) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }

    fun wanted(kind: String): List<String> = when (kind) {
        "contacts" -> listOf(Manifest.permission.READ_CONTACTS)
        "messages" -> listOf(Manifest.permission.READ_SMS)
        "calls" -> listOf(Manifest.permission.READ_CALL_LOG)
        "recordings" -> listOf(if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_AUDIO else Manifest.permission.READ_EXTERNAL_STORAGE)
        "photos" -> when {
            Build.VERSION.SDK_INT >= 34 -> listOf(Manifest.permission.READ_MEDIA_IMAGES, Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED)
            Build.VERSION.SDK_INT >= 33 -> listOf(Manifest.permission.READ_MEDIA_IMAGES)
            else -> listOf(Manifest.permission.READ_EXTERNAL_STORAGE)
        }
        "files" -> if (Build.VERSION.SDK_INT >= 30) emptyList() else listOf(Manifest.permission.READ_EXTERNAL_STORAGE)
        else -> emptyList()
    }

    fun answered(context: Context, kind: String, mayAskAgain: Boolean, atOnce: Boolean) {
        val prefs = prefs(context)
        val refused = prefs.getBoolean(REFUSED + kind, false)
        val before = stuck(context, kind)
        val edit = prefs.edit()
        when {
            granted(context, kind) -> return
            mayAskAgain -> edit.putBoolean(REFUSED + kind, true).remove(STUCK + kind)
            refused || (atOnce && before == null && !(kind == "messages" && downloaded(context))) -> edit.putString(STUCK + kind, Stuck.FIXED.name)
            before == null && kind == "messages" -> edit.putString(STUCK + kind, Stuck.RESTRICTED.name)
        }
        edit.apply()
    }

    fun forget(context: Context) {
        val edit = prefs(context).edit()
        ALL.filter { granted(context, it) }.forEach { edit.remove(REFUSED + it).remove(STUCK + it) }
        edit.apply()
    }

    fun stuck(context: Context, kind: String): Stuck? =
        if (granted(context, kind)) null else Stuck.entries.firstOrNull { it.name == prefs(context).getString(STUCK + kind, null) }

    fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun appInfo(context: Context): Intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))

    private fun everyFile(context: Context): Boolean =
        if (Build.VERSION.SDK_INT >= 30) Environment.isExternalStorageManager() else allowed(context, Manifest.permission.READ_EXTERNAL_STORAGE)

    private fun allowed(context: Context, permission: String): Boolean =
        ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED

    private fun downloaded(context: Context): Boolean = try {
        Build.VERSION.SDK_INT >= 33 && context.packageManager.getInstallSourceInfo(context.packageName).packageSource in
            listOf(PackageInstaller.PACKAGE_SOURCE_LOCAL_FILE, PackageInstaller.PACKAGE_SOURCE_DOWNLOADED_FILE)
    } catch (e: Exception) {
        false
    }
}
