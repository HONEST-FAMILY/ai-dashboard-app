package com.honestfamily.dashboard.act

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.honestfamily.dashboard.R

class ClockNotices(private val context: Context) {
    private val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

    init {
        manager.createNotificationChannel(
            NotificationChannel(RINGING, "말로 맞춘 알람과 타이머", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "말로 맞춘 알람과 타이머가 울릴 때 화면에 띄웁니다"
                setSound(null, null)
                enableVibration(false)
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            }
        )
        manager.createNotificationChannel(
            NotificationChannel(COUNTING, "세고 있는 타이머", NotificationManager.IMPORTANCE_LOW).apply {
                description = "말로 맞춘 타이머가 얼마나 남았는지 보여 줍니다"
                setShowBadge(false)
            }
        )
        manager.createNotificationChannel(
            NotificationChannel(MISSED, "못 들은 알람과 타이머", NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = "울렸는데 끄지 않았거나 폰이 꺼져 있어 못 울렸을 때 알려 줍니다"
            }
        )
    }

    fun ringing(rows: List<Clock>): Notification {
        val screen = PendingIntent.getActivity(context, SCREEN, ClockRingActivity.intent(context), FLAGS)
        return base(RINGING)
            .setContentTitle(ClockWords.title(rows))
            .setContentText("지금 ${ClockWords.time(System.currentTimeMillis())}")
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .setOngoing(true)
            .setContentIntent(screen)
            .setFullScreenIntent(screen, true)
            .addAction(0, context.getString(R.string.clock_stop), press(ClockService.STOP, OFF))
            .addAction(0, context.getString(R.string.clock_again), press(ClockService.AGAIN, AGAIN))
            .build()
    }

    fun nothing(): Notification = base(COUNTING).setContentTitle(ClockWords.title(emptyList())).setSilent(true).build()

    fun alone(rows: List<Clock>) = notify(RING_ID, null, base(MISSED).setContentTitle(ClockWords.title(rows)).setAutoCancel(true).build())

    fun counting(clock: Clock) {
        val off = Intent(context, ClockReceiver::class.java).setAction(ClockReceiver.STOP).setData(Uri.fromParts("clock", clock.id, null))
        val notice = base(COUNTING)
            .setContentTitle(ClockWords.name(clock))
            .setContentText("${ClockWords.time(clock.at)}에 울려요")
            .setOngoing(true)
            .setSilent(true)
            .setOnlyAlertOnce(true)
            .setWhen(clock.at)
            .setShowWhen(true)
            .setUsesChronometer(true)
            .setChronometerCountDown(true)
            .setTimeoutAfter(maxOf(1_000, clock.at - System.currentTimeMillis() + GONE_MS))
            .addAction(0, context.getString(R.string.clock_stop), PendingIntent.getBroadcast(context, OFF, off, FLAGS))
        notify(COUNT_ID, clock.id, notice.build())
    }

    fun missed(clock: Clock, off: Boolean) {
        val why = if (off) "폰이 꺼져 있어서 못 울렸어요" else "울렸는데 끄지 않아 5분 뒤에 멈췄어요"
        val notice = base(MISSED)
            .setContentTitle("${ClockWords.time(clock.at)} ${ClockWords.name(clock)}")
            .setContentText(why)
            .setAutoCancel(true)
            .build()
        notify(MISSED_ID, clock.id, notice)
    }

    fun hide(clock: Clock) = manager.cancel(clock.id, COUNT_ID)

    private fun base(channel: String): NotificationCompat.Builder = NotificationCompat.Builder(context, channel)
        .setSmallIcon(R.drawable.ic_stat_timer)
        .setColor(ContextCompat.getColor(context, R.color.ic_launcher_bg))
        .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)

    private fun press(action: String, code: Int): PendingIntent =
        PendingIntent.getService(context, code, Intent(context, ClockService::class.java).setAction(action), FLAGS)

    private fun notify(id: Int, tag: String?, notice: Notification) {
        try {
            manager.notify(tag, id, notice)
        } catch (e: SecurityException) {
        }
    }

    companion object {
        const val RING_ID = 2961
        private const val COUNT_ID = 2962
        private const val MISSED_ID = 2963
        private const val SCREEN = 54
        private const val OFF = 55
        private const val AGAIN = 56
        private const val GONE_MS = 5_000L
        private const val RINGING = "clock_ringing"
        private const val COUNTING = "clock_counting"
        private const val MISSED = "clock_missed"
        private const val FLAGS = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    }
}
