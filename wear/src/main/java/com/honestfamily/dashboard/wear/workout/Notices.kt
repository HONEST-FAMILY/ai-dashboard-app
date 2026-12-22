package com.honestfamily.dashboard.wear.workout

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.wear.ongoing.OngoingActivity
import androidx.wear.ongoing.Status
import com.honestfamily.dashboard.wear.R
import com.honestfamily.dashboard.wear.WorkoutActivity

object Notices {
    const val RUN_ID = 2919
    private const val GO_ID = 2920
    private const val RUN = "workout_run"
    private const val GO = "workout_go"

    fun channels(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(RUN, "운동 진행", NotificationManager.IMPORTANCE_LOW).apply {
                description = "쉬는 시간과 남은 운동을 시계 화면에 보여 줍니다"
                setShowBadge(false)
            },
        )
        manager.createNotificationChannel(
            NotificationChannel(GO, "쉬는 시간 끝", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "다른 화면을 보고 있을 때 다시 시작할 때를 알려 줍니다"
                setSound(null, null)
                enableVibration(false)
                setShowBadge(false)
            },
        )
    }

    fun allowed(context: Context): Boolean =
        Build.VERSION.SDK_INT < 33 ||
            context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    fun run(context: Context, home: Home, timer: WorkoutTimer?): Notification {
        val board = (home as? Home.Work)?.doc?.board
        val row = timer?.let { board?.row(it.key) }
        val left = board?.left?.size ?: 0
        val title = when {
            timer == null -> "운동 중"
            timer.rest -> "쉬는 중"
            else -> row?.title ?: "운동 중"
        }
        val text = when {
            timer != null && timer.rest -> board?.next?.let { "다음 ${RowText.line(it)}" }
            left > 0 -> "남은 ${left}개"
            else -> null
        }
        val builder = NotificationCompat.Builder(context, RUN)
            .setSmallIcon(R.drawable.workout_mark)
            .setContentTitle(title)
            .setContentText(text)
            .setCategory(NotificationCompat.CATEGORY_WORKOUT)
            .setContentIntent(open(context))
            .setOngoing(true)
            .setSilent(true)
            .setOnlyAlertOnce(true)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
        val status = Status.Builder()
        if (timer != null) {
            status.addTemplate("#time#").addPart("time", Status.TimerPart(timer.upEnd))
        } else {
            status.addTemplate("#text#").addPart("text", Status.TextPart(if (left > 0) "남은 ${left}개" else "운동 중"))
        }
        OngoingActivity.Builder(context, RUN_ID, builder)
            .setStaticIcon(R.drawable.workout_mark)
            .setTouchIntent(open(context))
            .setTitle("체력훈련")
            .setStatus(status.build())
            .build()
            .apply(context)
        return builder.build()
    }

    fun update(context: Context, notice: Notification) {
        if (allowed(context)) context.getSystemService(NotificationManager::class.java).notify(RUN_ID, notice)
    }

    fun go(context: Context, row: WorkoutRow?) {
        if (!allowed(context)) return
        val notice = NotificationCompat.Builder(context, GO)
            .setSmallIcon(R.drawable.workout_mark)
            .setContentTitle("시작")
            .setContentText(row?.let { RowText.line(it) })
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(open(context))
            .setAutoCancel(true)
            .setTimeoutAfter(60_000)
            .build()
        context.getSystemService(NotificationManager::class.java).notify(GO_ID, notice)
    }

    fun clearGo(context: Context) {
        context.getSystemService(NotificationManager::class.java).cancel(GO_ID)
    }

    private fun open(context: Context): PendingIntent = PendingIntent.getActivity(
        context,
        0,
        Intent(context, WorkoutActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )
}
