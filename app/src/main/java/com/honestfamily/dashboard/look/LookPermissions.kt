package com.honestfamily.dashboard.look

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings

object LookPermissions {
    val ALL = listOf("contacts", "messages", "calls", "recordings", "photos", "files")

    fun granted(context: Context, kind: String): Boolean = false

    fun screen(context: Context, kinds: List<String> = ALL): Intent =
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}"))
}
