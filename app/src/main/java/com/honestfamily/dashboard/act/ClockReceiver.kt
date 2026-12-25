package com.honestfamily.dashboard.act

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class ClockReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.data?.schemeSpecificPart
        when (intent.action) {
            RING -> id?.let { Clocks.due(context, it) }
            STOP -> id?.let { Clocks.stop(context, it, false) }
            Intent.ACTION_LOCKED_BOOT_COMPLETED -> Clocks.restore(context)
        }
    }

    companion object {
        const val RING = "com.honestfamily.dashboard.act.RING"
        const val STOP = "com.honestfamily.dashboard.act.STOP"
    }
}
