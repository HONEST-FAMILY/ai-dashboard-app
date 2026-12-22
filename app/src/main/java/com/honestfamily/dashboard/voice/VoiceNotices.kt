package com.honestfamily.dashboard.voice

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.honestfamily.dashboard.AppConfig
import com.honestfamily.dashboard.MainActivity
import com.honestfamily.dashboard.R

class VoiceNotices(private val context: Context) {
    private val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

    init {
        manager.createNotificationChannel(
            NotificationChannel(LISTENING, "헤이 어니스트 듣는 중", NotificationManager.IMPORTANCE_LOW).apply {
                description = "부르면 대답하려고 듣고 있을 때 보여 줍니다"
                setShowBadge(false)
            }
        )
        manager.createNotificationChannel(
            NotificationChannel(RESULT, "말로 시킨 이슈", NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = "말로 시킨 것이 이슈로 등록되면 알려 줍니다"
            }
        )
        manager.createNotificationChannel(
            NotificationChannel(STOPPED, "헤이 어니스트가 꺼졌을 때", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "폰을 껐다 켜서 듣기가 멈추면 알려 줍니다"
                setSound(null, null)
                setShowBadge(false)
            }
        )
    }

    fun listening(state: VoiceState): Notification = base(LISTENING)
        .setContentTitle("헤이 어니스트")
        .setContentText(words(state))
        .setCategory(NotificationCompat.CATEGORY_SERVICE)
        .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
        .setOngoing(true)
        .setOnlyAlertOnce(true)
        .setSilent(true)
        .setContentIntent(screen(VoiceSettingsActivity::class.java, 11))
        .addAction(0, "말하기", screen(VoiceTalkActivity::class.java, 12))
        .addAction(0, "끄기", service(VoiceService.ACTION_OFF, 13))
        .build()

    fun update(state: VoiceState) = notify(LISTENING_ID, listening(state))

    fun result(order: VoiceOrder) = show(order, true)

    fun late(order: VoiceOrder, cut: Boolean = false) {
        if (order.status == "empty") unreadable() else show(order, false, cut)
    }

    fun unreadable() {
        val notice = base(RESULT)
            .setContentTitle("말씀을 알아듣지 못했어요")
            .setContentText("저장해 둔 말을 글로 옮기지 못했어요. 누르면 다시 말할 수 있어요")
            .setAutoCancel(true)
            .setContentIntent(screen(VoiceTalkActivity::class.java, 16))
            .build()
        notify(UNREADABLE_ID, notice)
    }

    fun hideResult() = manager.cancel(RESULT_ID)

    fun off(why: String? = null) {
        val notice = base(STOPPED)
            .setContentTitle("헤이 어니스트가 꺼졌어요")
            .setContentText(listOfNotNull(why, "누르면 다시 켜져요").joinToString(" "))
            .setAutoCancel(true)
            .setContentIntent(screen(VoiceWakeUpActivity::class.java, 14))
            .build()
        notify(OFF_ID, notice)
    }

    fun clearOff() = manager.cancel(OFF_ID)

    private fun show(order: VoiceOrder, spoken: Boolean, cut: Boolean = false) {
        val builder = base(RESULT).setAutoCancel(true).setSilent(spoken)
        when {
            order.status == "cancelled" -> {
                manager.cancel(RESULT_ID)
                return
            }
            order.made -> {
                val made = context.getString(if (cut) R.string.voice_cut else R.string.voice_made)
                val where = listOfNotNull(made, order.project).joinToString(" · ")
                builder.setContentTitle(order.title ?: made)
                    .setContentText(where)
                    .setContentIntent(page(order.issueUrl))
                if (order.status == "created" || order.status == "need_project") {
                    if (!spoken) builder.addAction(0, "바로 시작", order(OrderReceiver.ACTION_START, order.id, 21))
                    builder.addAction(0, context.getString(R.string.voice_cancel), order(OrderReceiver.ACTION_CANCEL, order.id, 22))
                }
                order.transcript?.let { builder.setStyle(NotificationCompat.BigTextStyle().bigText("$where\n“$it”")) }
            }
            else -> return
        }
        notify(RESULT_ID, builder.build())
    }

    private fun words(state: VoiceState): String = when (state.phase) {
        Phase.ANSWERING, Phase.HEARING -> "말씀하세요, 듣고 있어요"
        Phase.THINKING -> "정리하고 있어요"
        Phase.RESTING -> "통화가 끝나면 다시 들어요"
        else -> when {
            state.silenced -> "다른 앱이 마이크를 쓰는 동안 쉬어요"
            state.mic == Mic.EARPHONE -> "부르면 대답해요 · 이어폰으로 듣는 중"
            else -> "부르면 대답해요"
        }
    }

    private fun base(channel: String): NotificationCompat.Builder = NotificationCompat.Builder(context, channel)
        .setSmallIcon(R.drawable.ic_stat_voice)
        .setColor(ContextCompat.getColor(context, R.color.ic_launcher_bg))
        .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)

    private fun notify(id: Int, notice: Notification) {
        try {
            manager.notify(id, notice)
        } catch (e: SecurityException) {
        }
    }

    private fun page(url: String?): PendingIntent {
        val intent = Intent(context, MainActivity::class.java)
            .putExtra(AppConfig.EXTRA_OPEN_URL, url ?: AppConfig.BASE_WEB)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        return PendingIntent.getActivity(context, 15, intent, FLAGS)
    }

    private fun screen(activity: Class<*>, code: Int): PendingIntent = PendingIntent.getActivity(
        context,
        code,
        Intent(context, activity).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        FLAGS
    )

    private fun service(action: String, code: Int): PendingIntent =
        PendingIntent.getService(context, code, Intent(context, VoiceService::class.java).setAction(action), FLAGS)

    private fun order(action: String, id: Long, code: Int): PendingIntent = PendingIntent.getBroadcast(
        context,
        code,
        Intent(context, OrderReceiver::class.java).setAction(action).putExtra(OrderReceiver.EXTRA_ID, id),
        FLAGS
    )

    companion object {
        const val LISTENING_ID = 2930
        private const val RESULT_ID = 2931
        private const val OFF_ID = 2932
        private const val UNREADABLE_ID = 2933
        private const val LISTENING = "voice_listening"
        private const val RESULT = "voice_result"
        private const val STOPPED = "voice_stopped"
        private const val FLAGS = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    }
}
