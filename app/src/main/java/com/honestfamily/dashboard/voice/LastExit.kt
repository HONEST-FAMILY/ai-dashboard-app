package com.honestfamily.dashboard.voice

import android.app.ActivityManager
import android.app.ApplicationExitInfo
import android.content.Context
import android.os.Build
import androidx.annotation.RequiresApi

object LastExit {
    @Volatile
    var why: String? = null
        private set

    fun look(context: Context) {
        if (Build.VERSION.SDK_INT < 30) return
        try {
            read(context)
        } catch (e: Exception) {
        }
    }

    @RequiresApi(30)
    private fun read(context: Context) {
        val manager = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val seen = VoicePrefs.exitSeen(context)
        val fresh = manager.getHistoricalProcessExitReasons(null, 0, 16)
            .filter { it.timestamp > seen && it.processName == context.packageName }
            .sortedBy { it.timestamp }
        if (fresh.isEmpty()) return
        VoicePrefs.setExitSeen(context, fresh.last().timestamp)
        why = words(fresh.last().reason)
        val updatedAt = context.packageManager.getPackageInfo(context.packageName, 0).lastUpdateTime
        fresh.forEach {
            ListenLog.put(
                context,
                "exit-${it.timestamp}",
                it.timestamp,
                "exit",
                mapOf(
                    "why" to name(it.reason),
                    "status" to it.status,
                    "rank" to it.importance,
                    "mb" to it.pss / 1024,
                    "note" to it.description,
                    "on" to VoicePrefs.on(context),
                    "before_update" to (it.timestamp < updatedAt),
                )
            )
        }
    }

    @RequiresApi(30)
    private fun name(reason: Int): String = when (reason) {
        ApplicationExitInfo.REASON_LOW_MEMORY -> "low_memory"
        ApplicationExitInfo.REASON_USER_REQUESTED -> "user"
        ApplicationExitInfo.REASON_USER_STOPPED -> "user_stopped"
        ApplicationExitInfo.REASON_EXCESSIVE_RESOURCE_USAGE -> "resource"
        ApplicationExitInfo.REASON_CRASH -> "crash"
        ApplicationExitInfo.REASON_CRASH_NATIVE -> "crash_native"
        ApplicationExitInfo.REASON_ANR -> "anr"
        ApplicationExitInfo.REASON_SIGNALED -> "signal"
        ApplicationExitInfo.REASON_PERMISSION_CHANGE -> "permission"
        ApplicationExitInfo.REASON_DEPENDENCY_DIED -> "dependency"
        ApplicationExitInfo.REASON_EXIT_SELF -> "self"
        ApplicationExitInfo.REASON_INITIALIZATION_FAILURE -> "init"
        ApplicationExitInfo.REASON_OTHER -> "other"
        FREEZER -> "freezer"
        PACKAGE_CHANGED -> "package_changed"
        UPDATED -> "updated"
        else -> "reason_$reason"
    }

    @RequiresApi(30)
    private fun words(reason: Int): String = when (reason) {
        ApplicationExitInfo.REASON_LOW_MEMORY -> "폰 메모리가 모자라서 그래요."
        ApplicationExitInfo.REASON_CRASH, ApplicationExitInfo.REASON_CRASH_NATIVE, ApplicationExitInfo.REASON_ANR ->
            "앱이 멈춰서 그래요."
        ApplicationExitInfo.REASON_USER_REQUESTED, ApplicationExitInfo.REASON_USER_STOPPED -> "앱을 껐거나 업데이트해서 그래요."
        PACKAGE_CHANGED, UPDATED -> "앱을 업데이트해서 그래요."
        ApplicationExitInfo.REASON_PERMISSION_CHANGE -> "앱 권한이 바뀌어서 그래요."
        ApplicationExitInfo.REASON_EXCESSIVE_RESOURCE_USAGE, FREEZER -> "폰이 배터리를 아끼려고 껐어요."
        else -> "폰이 앱을 껐어요."
    }

    private const val FREEZER = 14
    private const val PACKAGE_CHANGED = 15
    private const val UPDATED = 16
}
