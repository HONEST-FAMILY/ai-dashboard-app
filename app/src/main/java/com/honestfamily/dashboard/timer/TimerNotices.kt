package com.honestfamily.dashboard.timer

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.honestfamily.dashboard.AppConfig
import com.honestfamily.dashboard.MainActivity
import com.honestfamily.dashboard.R

class TimerNotices(private val context: Context) {
    private val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

    init {
        manager.createNotificationChannel(
            NotificationChannel(RUNNING, "운동 타이머", NotificationManager.IMPORTANCE_LOW).apply {
                description = "쉬는 시간이 얼마나 남았는지 보여 줍니다"
                setShowBadge(false)
            }
        )
        manager.createNotificationChannel(
            NotificationChannel(TURN, "쉬는 시간 끝 알림", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "쉬는 시간이 끝나면 다음에 할 것을 보여 줍니다"
                setSound(null, null)
                enableVibration(false)
                setShowBadge(false)
            }
        )
    }

    fun running(timer: WorkoutTimer?, view: TimerView?): Notification {
        val builder = NotificationCompat.Builder(context, RUNNING)
            .setSmallIcon(R.drawable.ic_stat_timer)
            .setContentTitle(view?.title ?: "운동 타이머")
            .setContentText(view?.detail ?: "")
            .setColor(ContextCompat.getColor(context, R.color.ic_launcher_bg))
            .setCategory(NotificationCompat.CATEGORY_STOPWATCH)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setContentIntent(open())
            .setRequestPromotedOngoing(true)
        if (timer != null && view != null) {
            builder.setWhen(view.partEndsAt).setShowWhen(true).setUsesChronometer(true).setChronometerCountDown(true)
            if (timer.rest) {
                builder.addAction(0, "−5초", service(TimerService.ACTION_ADJUST, 1, -5))
                builder.addAction(0, "+5초", service(TimerService.ACTION_ADJUST, 2, 5))
                builder.addAction(0, "건너뛰기", service(TimerService.ACTION_SKIP, 3))
            } else {
                builder.addAction(0, "타이머 끄기", service(TimerService.ACTION_SKIP, 3))
            }
        }
        return builder.build()
    }

    fun turn(turn: Turn?, loud: Boolean) {
        val row = turn?.queue?.firstOrNull()
        val builder = NotificationCompat.Builder(context, if (loud) TURN else RUNNING)
            .setSmallIcon(R.drawable.ic_stat_timer)
            .setColor(ContextCompat.getColor(context, R.color.ic_launcher_bg))
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setAutoCancel(true)
            .setContentIntent(open())
            .setTimeoutAfter(TURN_KEEP_MS)
        if (row != null) {
            builder.setContentTitle(if (loud) "쉬는 시간 끝, 시작하세요" else "지금 할 차례")
                .setContentText(row.text)
                .addAction(0, "세트 완료", done(row.key))
        } else if (loud) {
            builder.setContentTitle("시간 끝").setContentText("체력훈련으로 돌아가기")
        } else {
            builder.setContentTitle("체크할 것을 다 했어요").setContentText("눌러서 완료를 누르면 다음 운동이 짜여요")
        }
        notify(TURN_ID, builder.build())
    }

    fun clearTurn() = manager.cancel(TURN_ID)

    fun notify(id: Int, notification: Notification) {
        try {
            manager.notify(id, notification)
        } catch (e: SecurityException) {
        }
    }

    private fun open(): PendingIntent {
        val intent = Intent(context, MainActivity::class.java)
            .putExtra(AppConfig.EXTRA_OPEN_URL, AppConfig.BASE_WEB + PAGE)
            .putExtra(MainActivity.EXTRA_KEEP_PAGE, PAGE)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        return PendingIntent.getActivity(context, 5, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    private fun service(action: String, code: Int, seconds: Int = 0): PendingIntent =
        service(code, Intent(context, TimerService::class.java).setAction(action).putExtra(TimerService.EXTRA_SECONDS, seconds))

    private fun done(key: String): PendingIntent = service(
        4,
        Intent(context, TimerService::class.java).setAction(TimerService.ACTION_SET_DONE)
            .setData(Uri.fromParts("set", key, null))
            .putExtra(TimerService.EXTRA_KEY, key)
    )

    private fun service(code: Int, intent: Intent): PendingIntent = PendingIntent.getForegroundService(
        context,
        code,
        intent,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )

    companion object {
        const val RUNNING_ID = 2919
        const val TURN_ID = 2920
        private const val RUNNING = "workout_timer"
        private const val TURN = "workout_timer_turn"
        private const val TURN_KEEP_MS = 10 * 60 * 1000L
        private const val PAGE = "/fitness"
    }
}
