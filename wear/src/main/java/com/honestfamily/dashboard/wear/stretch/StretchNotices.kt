package com.honestfamily.dashboard.wear.stretch

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.SystemClock
import androidx.core.app.NotificationCompat
import androidx.wear.ongoing.OngoingActivity
import androidx.wear.ongoing.Status
import com.honestfamily.dashboard.wear.R
import com.honestfamily.dashboard.wear.StretchActivity
import com.honestfamily.dashboard.wear.workout.Now
import com.honestfamily.dashboard.wear.workout.Notices

object StretchNotices {
    const val ID = 1781
    private const val RUN = "stretch_run"

    fun channel(context: Context) {
        context.getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(RUN, "스트레칭 진행", NotificationManager.IMPORTANCE_LOW).apply {
                description = "지금 동작과 남은 시간을 시계 화면에 보여 줍니다"
                setShowBadge(false)
            },
        )
    }

    fun of(context: Context, run: StretchRun?, course: Course?): Notification {
        val elapsed = run?.elapsed(Now.moment(context)) ?: 0
        val scene = course?.scene(elapsed)
        val builder = NotificationCompat.Builder(context, RUN)
            .setSmallIcon(R.drawable.stretch_mark)
            .setContentTitle(if (run?.held == true) "멈춰 뒀어요" else scene?.move?.called ?: "스트레칭")
            .setContentText(scene?.next?.let { "다음 ${it.called}" })
            .setCategory(NotificationCompat.CATEGORY_WORKOUT)
            .setContentIntent(open(context))
            .setOngoing(true)
            .setSilent(true)
            .setOnlyAlertOnce(true)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
        val status = Status.Builder()
        if (run != null && course != null && !run.held) {
            status.addTemplate("#time#").addPart("time", Status.TimerPart(SystemClock.elapsedRealtime() + course.total - elapsed))
        } else {
            status.addTemplate("#text#").addPart("text", Status.TextPart(if (run?.held == true) "멈춤" else "스트레칭"))
        }
        OngoingActivity.Builder(context, ID, builder)
            .setStaticIcon(R.drawable.stretch_mark)
            .setTouchIntent(open(context))
            .setTitle("스트레칭")
            .setStatus(status.build())
            .build()
            .apply(context)
        return builder.build()
    }

    fun update(context: Context, notice: Notification) {
        if (Notices.allowed(context)) context.getSystemService(NotificationManager::class.java).notify(ID, notice)
    }

    private fun open(context: Context): PendingIntent = PendingIntent.getActivity(
        context,
        ID,
        Intent(context, StretchActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )
}
