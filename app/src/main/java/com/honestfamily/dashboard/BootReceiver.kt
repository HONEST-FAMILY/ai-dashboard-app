package com.honestfamily.dashboard

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.honestfamily.dashboard.voice.VoiceNotices
import com.honestfamily.dashboard.voice.VoicePrefs
import com.honestfamily.dashboard.voice.VoiceService

// 재부팅하면 예약해둔 알람이 사라지므로 다시 맞춘다.
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED) {
            ReminderScheduler.sync(context)
        }
        if (intent.action == Intent.ACTION_BOOT_COMPLETED || intent.action == Intent.ACTION_MY_PACKAGE_REPLACED) {
            val why = if (intent.action == Intent.ACTION_BOOT_COMPLETED) "폰을 다시 시작해서 그래요." else "앱을 업데이트해서 그래요."
            if (VoicePrefs.on(context) && VoiceService.running == null) VoiceNotices(context).off(why)
        }
    }
}
