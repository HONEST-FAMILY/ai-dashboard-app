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
        if (intent.action == ACTION_LATE) {
            VoiceNotices(app).closeCancel()
            return
        }
        if (cancel && Press.needsUnlock(app)) return
        if (cancel) VoiceService.running?.leaveOut(id)
        val pending = goAsync()
        Thread {
            val after = if (cancel) VoiceApi.cancel(app, id) else VoiceApi.start(app, id)
            Handler(Looper.getMainLooper()).post {
                when {
                    after == null -> Unit
                    cancel -> afterCancel(app, after)
                    after.say != null -> placed(app, after)
                    else -> VoiceNotices(app).hideResult()
                }
                val text = when {
                    after == null -> "연결이 안 돼서 못 했어요. 이슈 화면에서 해 주세요"
                    !cancel -> after.say ?: "바로 시작했어요"
                    after.cancelled -> "취소했어요"
                    else -> after.say ?: "취소하지 못했어요. 이슈 화면에서 해 주세요"
                }
                Toast.makeText(app, text, Toast.LENGTH_LONG).show()
                pending.finish()
            }
        }.start()
    }

    companion object {
        const val ACTION_CANCEL = "com.honestfamily.dashboard.voice.CANCEL_ORDER"
        const val ACTION_START = "com.honestfamily.dashboard.voice.START_ORDER"
        const val ACTION_LATE = "com.honestfamily.dashboard.voice.ORDER_LATE"
        const val EXTRA_ID = "id"

        fun afterCancel(context: Context, order: VoiceOrder) {
            placed(context, order)
            if (!order.cancelled && VoiceCenter.talking) VoiceService.running?.answer(order)
        }

        fun placed(context: Context, order: VoiceOrder) {
            VoiceNotices(context).placed(order)
            VoiceCenter.change { it.copy(turn = it.turn?.after(order)) }
        }
    }
}
