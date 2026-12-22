package com.honestfamily.dashboard.voice

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.widget.Toast

class OrderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext
        val id = intent.getLongExtra(EXTRA_ID, 0)
        val cancel = intent.action == ACTION_CANCEL
        if (id <= 0) return
        val pending = goAsync()
        Thread {
            val done = (if (cancel) VoiceApi.cancel(app, id) else VoiceApi.start(app, id)) != null
            Handler(Looper.getMainLooper()).post {
                if (done) VoiceNotices(app).hideResult()
                val text = when {
                    !done -> "연결이 안 돼서 못 했어요. 이슈 화면에서 해 주세요"
                    cancel -> "취소했어요"
                    else -> "바로 시작했어요"
                }
                Toast.makeText(app, text, Toast.LENGTH_SHORT).show()
                pending.finish()
            }
        }.start()
    }

    companion object {
        const val ACTION_CANCEL = "com.honestfamily.dashboard.voice.CANCEL_ORDER"
        const val ACTION_START = "com.honestfamily.dashboard.voice.START_ORDER"
        const val EXTRA_ID = "id"
    }
}
