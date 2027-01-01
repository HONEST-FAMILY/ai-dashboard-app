package com.honestfamily.finder

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class CareReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (RingService.running == null) Before.back(context)
        Given.take(context)
        if (intent.action != null) Care.plan(context)
        Care.check(context)
    }
}
