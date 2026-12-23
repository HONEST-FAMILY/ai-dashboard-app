package com.honestfamily.dashboard.voice

import android.app.KeyguardManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.widget.Toast

class ChangeReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext
        val id = intent.getLongExtra(EXTRA_ID, 0)
        if (id <= 0) return
        if (intent.action != NO && Build.VERSION.SDK_INT < 31 && locked(app)) {
            Toast.makeText(app, "잠금을 푼 뒤에 눌러 주세요", Toast.LENGTH_LONG).show()
            return
        }
        val pending = goAsync()
        Thread {
            val reply = when (intent.action) {
                YES -> VoiceApi.approve(app, id, intent.getStringExtra(EXTRA_CODE))
                UNDO -> VoiceApi.undo(app, id)
                else -> VoiceApi.decline(app, id)
            }
            val turn = reply.turn
            val notices = VoiceNotices(app)
            if (turn != null) {
                VoiceCenter.remember(turn)
                if (intent.action == NO) notices.hideQuestion() else notices.turn(turn, true)
                if (intent.action == UNDO) notices.hideAnswer()
            }
            Handler(Looper.getMainLooper()).post {
                val text = when {
                    turn == null -> "연결이 안 돼서 못 했어요. 다시 눌러 주세요"
                    intent.action == NO -> "그대로 뒀어요"
                    turn.question != null -> null
                    else -> turn.say ?: "다 했어요"
                }
                if (text != null) Toast.makeText(app, text, Toast.LENGTH_LONG).show()
                pending.finish()
            }
        }.start()
    }

    private fun locked(context: Context): Boolean =
        (context.getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager).isKeyguardLocked

    companion object {
        const val YES = "com.honestfamily.dashboard.voice.APPROVE_CHANGE"
        const val NO = "com.honestfamily.dashboard.voice.DECLINE_CHANGE"
        const val UNDO = "com.honestfamily.dashboard.voice.UNDO_CHANGE"
        private const val EXTRA_ID = "id"
        private const val EXTRA_CODE = "code"

        fun intent(context: Context, action: String, change: VoiceChange): Intent =
            Intent(context, ChangeReceiver::class.java).setAction(action)
                .putExtra(EXTRA_ID, change.id)
                .putExtra(EXTRA_CODE, change.code)
    }
}
