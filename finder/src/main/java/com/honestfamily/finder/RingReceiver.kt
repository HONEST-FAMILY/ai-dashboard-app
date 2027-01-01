package com.honestfamily.finder

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class RingReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Ring.STOP) {
            RingService.running?.stop(true)
            return
        }
        if (!Ring.due(context, intent)) return
        try {
            context.startForegroundService(Intent(context, RingService::class.java).putExtras(intent))
        } catch (e: Exception) {
            Notices(context).alone()
        }
    }
}
