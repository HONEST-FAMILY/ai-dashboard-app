package com.honestfamily.dashboard.voice

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import com.honestfamily.dashboard.R

class ChangeReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext
        val id = intent.getLongExtra(EXTRA_ID, 0)
        if (id <= 0) return
        if (intent.action != NO && Press.needsUnlock(app)) return
        if (VoiceCenter.talking && VoiceCenter.state.turn?.question?.id == id) VoiceService.running?.hush()
        val act = when (intent.action) {
            YES -> Press.Act.YES
            UNDO -> Press.Act.UNDO
            else -> Press.Act.NO
        }
        val pending = goAsync()
        Thread {
            val reply = VoiceApi.press(app, Press(act, id, intent.getStringExtra(EXTRA_CODE)), false)
            val turn = reply.turn
            val notices = VoiceNotices(app)
            if (turn != null) {
                VoiceCenter.settled(turn)
                if (intent.action == NO) notices.hideQuestion() else notices.turn(turn, true)
                if (intent.action == UNDO) notices.hideAnswer()
            }
            Handler(Looper.getMainLooper()).post {
                val text = when {
                    turn == null -> reply.why ?: app.getString(R.string.voice_not_done)
                    turn.question != null -> null
                    else -> turn.words ?: "다 했어요"
                }
                if (text != null) Toast.makeText(app, text, Toast.LENGTH_LONG).show()
                pending.finish()
            }
        }.start()
    }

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
