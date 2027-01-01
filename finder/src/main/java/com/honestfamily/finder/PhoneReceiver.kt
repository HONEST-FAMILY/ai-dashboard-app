package com.honestfamily.finder

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.telephony.TelephonyManager

class PhoneReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != TelephonyManager.ACTION_PHONE_STATE_CHANGED) return
        if (RingService.running == null) Before.back(context)
        when (intent.getStringExtra(TelephonyManager.EXTRA_STATE)) {
            TelephonyManager.EXTRA_STATE_RINGING -> number(intent)?.let { Calls.rang(context, it) }
            TelephonyManager.EXTRA_STATE_OFFHOOK -> Calls.answered(context)
            TelephonyManager.EXTRA_STATE_IDLE -> Calls.ended(context)
        }
        EarService.running?.look()
    }

    @Suppress("DEPRECATION")
    private fun number(intent: Intent): String? = intent.getStringExtra(TelephonyManager.EXTRA_INCOMING_NUMBER)
}
