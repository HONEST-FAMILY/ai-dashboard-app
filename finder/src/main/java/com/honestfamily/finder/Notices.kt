package com.honestfamily.finder

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.net.Uri
import androidx.core.app.NotificationCompat

class Notices(private val context: Context) {
    private val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

    fun ringing(why: Why, who: String): Notification {
        val dark = why == Why.VOICE || why == Why.CALL && Quiet.undisturbed(context)
        val channel = if (dark) RINGING else if (why == Why.CALL) CALLING else TRYING
        when (channel) {
            RINGING -> channel(RINGING, R.string.channel_ringing, NotificationManager.IMPORTANCE_HIGH)
            CALLING -> channel(CALLING, R.string.channel_calling, NotificationManager.IMPORTANCE_LOW)
            TRYING -> channel(TRYING, R.string.channel_trying, NotificationManager.IMPORTANCE_LOW)
        }
        val found = PendingIntent.getActivity(context, 3, FoundActivity.intent(context), PendingIntent.FLAG_IMMUTABLE)
        return NotificationCompat.Builder(context, channel)
            .setSmallIcon(R.drawable.ic_notice)
            .setColor(context.getColor(R.color.ink))
            .setContentTitle(context.getString(R.string.here))
            .setContentText(reason(why, who))
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .setOngoing(true)
            .setFullScreenIntent(if (dark) found else null, dark)
            .setContentIntent(Ring.stopIntent(context))
            .setDeleteIntent(Ring.stopIntent(context))
            .addAction(0, context.getString(if (why == Why.CALL) R.string.hush else R.string.found), Ring.stopIntent(context))
            .build()
    }

    fun listening(): Notification {
        channel(LISTENING, R.string.channel_listening, NotificationManager.IMPORTANCE_MIN)
        return NotificationCompat.Builder(context, LISTENING)
            .setSmallIcon(R.drawable.ic_notice)
            .setColor(context.getColor(R.color.ink))
            .setContentTitle(context.getString(R.string.listening_title))
            .setContentText(context.getString(R.string.listening_text))
            .setPriority(NotificationCompat.PRIORITY_MIN)
            .setOngoing(true)
            .setShowWhen(false)
            .setContentIntent(home())
            .build()
    }

    fun care(title: Int, text: Int) {
        channel(CARE, R.string.channel_care, NotificationManager.IMPORTANCE_DEFAULT)
        val words = context.getString(text)
        manager.notify(
            CARE_ID,
            NotificationCompat.Builder(context, CARE)
                .setSmallIcon(R.drawable.ic_notice)
                .setColor(context.getColor(R.color.ink))
                .setContentTitle(context.getString(title))
                .setContentText(words)
                .setStyle(NotificationCompat.BigTextStyle().bigText(words))
                .setAutoCancel(true)
                .setOnlyAlertOnce(true)
                .setContentIntent(home())
                .build(),
        )
    }

    fun caring(): Boolean = manager.activeNotifications.any { it.id == CARE_ID }

    fun cared() = manager.cancel(CARE_ID)

    fun alone() {
        val sound = Uri.parse("android.resource://${context.packageName}/${R.raw.here}")
        val alarm = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()
        manager.createNotificationChannel(
            NotificationChannel(ALONE, context.getString(R.string.channel_alone), NotificationManager.IMPORTANCE_HIGH).apply {
                setSound(sound, alarm)
                enableVibration(true)
            },
        )
        val notice = NotificationCompat.Builder(context, ALONE)
            .setSmallIcon(R.drawable.ic_notice)
            .setColor(context.getColor(R.color.ink))
            .setContentTitle(context.getString(R.string.here))
            .setContentText(context.getString(R.string.alone_text))
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setAutoCancel(true)
            .setContentIntent(home())
            .setTimeoutAfter(RingService.LENGTH_MS)
            .build()
        notice.flags = notice.flags or Notification.FLAG_INSISTENT
        manager.notify(ALONE_ID, notice)
    }

    fun notAlone() = manager.cancel(ALONE_ID)

    fun reason(why: Why, who: String): String = when (why) {
        Why.CALL -> context.getString(R.string.ring_call, who)
        Why.VOICE -> context.getString(R.string.ring_voice)
        Why.TRY -> context.getString(R.string.ring_try)
    }

    private fun home(): PendingIntent =
        PendingIntent.getActivity(context, 4, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)

    private fun channel(id: String, name: Int, importance: Int) {
        manager.createNotificationChannel(
            NotificationChannel(id, context.getString(name), importance).apply {
                setSound(null, null)
                enableVibration(false)
                setShowBadge(false)
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            },
        )
    }

    companion object {
        const val RING = 11
        const val EAR = 12
        private const val CARE_ID = 13
        private const val ALONE_ID = 14
        private const val RINGING = "ringing"
        private const val CALLING = "calling"
        private const val TRYING = "trying"
        private const val LISTENING = "listening"
        private const val CARE = "care"
        private const val ALONE = "alone"
    }
}
