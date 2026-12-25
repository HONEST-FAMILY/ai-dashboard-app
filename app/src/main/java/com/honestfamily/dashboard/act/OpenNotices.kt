package com.honestfamily.dashboard.act

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.honestfamily.dashboard.R

class OpenNotices(private val context: Context) {
    private val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

    fun show(door: Opener.Door) {
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL, "눌러서 앱 열기", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "말로 시킨 앱을 바로 열 수 없을 때 눌러서 여는 알림입니다"
                setSound(null, null)
                enableVibration(false)
                setShowBadge(false)
            }
        )
        val open = PendingIntent.getActivity(context, CODE, door.intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val notice = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_voice)
            .setColor(ContextCompat.getColor(context, R.color.ic_launcher_bg))
            .setContentTitle(if (door.name == null) "여기를 누르면 열려요" else "${door.name} 열기")
            .setContentText(if (door.name == null) "말씀하신 화면이에요" else "누르면 말씀하신 화면이 열려요")
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setAutoCancel(true)
            .setTimeoutAfter(KEEP_MS)
            .setContentIntent(open)
            .build()
        try {
            manager.notify(ID, notice)
        } catch (e: SecurityException) {
        }
    }

    fun hide() = manager.cancel(ID)

    companion object {
        private const val CHANNEL = "act_open"
        private const val ID = 2960
        private const val CODE = 51
        private const val KEEP_MS = 10 * 60_000L
    }
}
