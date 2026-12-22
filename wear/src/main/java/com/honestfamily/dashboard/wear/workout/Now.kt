package com.honestfamily.dashboard.wear.workout

import android.content.Context
import android.os.SystemClock
import android.provider.Settings

object Now {
    private var boot = -1

    fun moment(context: Context): Moment {
        if (boot < 0) boot = Settings.Global.getInt(context.contentResolver, Settings.Global.BOOT_COUNT, 0)
        return Moment(System.currentTimeMillis(), SystemClock.elapsedRealtime(), boot)
    }
}
