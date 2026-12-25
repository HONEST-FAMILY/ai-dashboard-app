package com.honestfamily.dashboard

import android.app.AlarmManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.honestfamily.dashboard.act.Clocks
import com.honestfamily.dashboard.voice.VoiceNotices
import com.honestfamily.dashboard.voice.VoicePrefs
import com.honestfamily.dashboard.voice.VoiceService

// 재부팅하면 예약해둔 알람이 사라지므로 다시 맞춘다.
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action in ALARMS_LOST) {
            ReminderScheduler.restore(context)
            Clocks.restore(context)
            ReminderWorker.keep(context)
            ReminderWorker.soon(context)
        }
        if (intent.action == Intent.ACTION_BOOT_COMPLETED || intent.action == Intent.ACTION_MY_PACKAGE_REPLACED) {
            val why = if (intent.action == Intent.ACTION_BOOT_COMPLETED) "폰을 다시 시작해서 그래요." else "앱을 업데이트해서 그래요."
            if (VoicePrefs.on(context) && VoiceService.running == null) VoiceNotices(context).off(why)
        }
    }

    companion object {
        private val ALARMS_LOST = setOf(
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED,
        )
    }
}
