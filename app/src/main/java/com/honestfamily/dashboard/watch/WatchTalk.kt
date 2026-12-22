package com.honestfamily.dashboard.watch

import java.io.IOException
import java.io.InputStream

class WatchTalk(private val adb: AdbConnection, private val log: (String) -> Unit = {}) {
    val isWatch: Boolean
        get() = ask("cmd package has-feature android.hardware.type.watch") == "true" ||
            ask("getprop ro.build.characteristics").split(',').any { it.trim() == "watch" }

    fun name(): String {
        val given = ask("settings get global device_name").lines().first().trim()
        return if (given.isEmpty() || given == "null") adb.model else given
    }

    fun system(): Int = ask("getprop ro.build.version.sdk").toIntOrNull() ?: 0

    fun installedVersion(): Long? = versionIn(ask("cmd package list packages --show-versioncode $PACKAGE"))

    fun install(size: Long, content: InputStream, sent: (Long) -> Unit): Trouble? {
        val said = adb.send("cmd package install -r -S $size", size, content, sent)
        log("install: $said")
        return troubleIn(said)
    }

    fun remove(): Boolean = ask("cmd package uninstall $PACKAGE").startsWith("Success")

    fun wake() {
        ask("input keyevent KEYCODE_WAKEUP")
    }

    fun openApp(): Boolean {
        wake()
        if (started(ask("am start -n $PACKAGE/$WORKOUT"))) return true
        val first = ask("cmd package resolve-activity --brief -a android.intent.action.MAIN -c android.intent.category.LAUNCHER $PACKAGE")
            .lines().lastOrNull { it.startsWith("$PACKAGE/") } ?: return false
        return started(ask("am start -n ${first.trim()}"))
    }

    fun switchOff(): Boolean? = try {
        ask("settings put global adb_wifi_enabled 0")
        ask("settings get global adb_wifi_enabled") == "0"
    } catch (e: IOException) {
        null
    }

    private fun ask(command: String): String = adb.run(command).also { log("$command → ${it.take(300)}") }

    private fun started(said: String): Boolean = said.contains("Starting:") && !said.contains("Error")

    companion object {
        const val PACKAGE = "com.honestfamily.dashboard"
        private const val WORKOUT = "com.honestfamily.dashboard.wear.WorkoutActivity"
        private val NO_ROOM = listOf("INSUFFICIENT_STORAGE", "ENOSPC", "not enough space", "failed to allocate")

        fun versionIn(said: String): Long? = said.lines()
            .firstOrNull { it.trim().startsWith("package:$PACKAGE ") }
            ?.substringAfter("versionCode:", "")
            ?.trim()
            ?.takeWhile { it.isDigit() }
            ?.toLongOrNull()

        fun troubleIn(said: String): Trouble? = when {
            said.lines().any { it.trim() == "Success" } -> null
            NO_ROOM.any { said.contains(it, true) } -> Trouble.NO_ROOM
            said.contains("UPDATE_INCOMPATIBLE") || said.contains("SHARED_USER_INCOMPATIBLE") -> Trouble.OTHER_MAKER
            said.contains("VERSION_DOWNGRADE") -> Trouble.NEWER_THERE
            said.contains("OLDER_SDK") || said.contains("NO_MATCHING_ABIS") || said.contains("MISSING_FEATURE") -> Trouble.WATCH_TOO_OLD
            said.contains("VERIFICATION") || said.contains("USER_RESTRICTED") || said.contains("ABORTED") -> Trouble.BLOCKED
            said.contains("PARSE_FAILED") || said.contains("INVALID_APK") -> Trouble.BAD_FILE
            else -> Trouble.UNKNOWN
        }
    }
}
