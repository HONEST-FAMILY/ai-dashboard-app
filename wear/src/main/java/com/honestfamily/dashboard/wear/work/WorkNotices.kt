package com.honestfamily.dashboard.wear.work

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.RemoteInput
import com.honestfamily.dashboard.wear.R
import com.honestfamily.dashboard.wear.WatchActivity
import com.honestfamily.dashboard.wear.workout.Notices

object WorkNotices {
    private const val TAG = "work"
    private const val LOST = "work_lost"
    private const val LOUD = "work_news"
    private const val OLD = "work_ended"
    private const val CALM = "work_quiet"
    private const val MANY = 3

    fun channels(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.deleteNotificationChannel(OLD)
        manager.createNotificationChannel(
            NotificationChannel(LOUD, "AI가 끝냈을 때", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "AI에게 맡긴 업무가 끝나면 알려 줍니다"
                setSound(null, null)
                enableVibration(false)
                setShowBadge(false)
            },
        )
        manager.createNotificationChannel(
            NotificationChannel(CALM, "AI가 끝냈을 때(조용히)", NotificationManager.IMPORTANCE_LOW).apply {
                description = "새벽에는 진동 없이 남겨 둡니다"
                setShowBadge(false)
            },
        )
    }

    fun allowed(context: Context): Boolean = Notices.allowed(context)

    fun ended(context: Context, items: List<WorkItem>, quiet: Boolean, pop: Pop? = null) {
        if (!allowed(context)) return
        channels(context)
        val manager = context.getSystemService(NotificationManager::class.java)
        items.take(MANY).reversed().forEach { manager.notify(TAG, number(it.id), notice(context, it, quiet, pop?.takeIf { p -> p.id == it.id })) }
    }

    fun clear(context: Context, id: Long) {
        context.getSystemService(NotificationManager::class.java).cancel(TAG, number(id))
    }

    fun clear(context: Context) = keep(context, emptySet())

    fun shown(context: Context): Boolean =
        context.getSystemService(NotificationManager::class.java).activeNotifications.any { it.tag == TAG || it.tag == LOST }

    fun clearLost(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.activeNotifications.filter { it.tag == LOST }.forEach { manager.cancel(LOST, it.id) }
    }

    fun lost(context: Context, id: Long, title: String, why: String, quiet: Boolean, pop: Pop? = null) {
        if (!allowed(context)) return
        channels(context)
        val notice = NotificationCompat.Builder(context, if (quiet) CALM else LOUD)
            .setSmallIcon(R.drawable.work_mark)
            .setContentTitle("안 됐어요")
            .setContentText(title)
            .setStyle(NotificationCompat.BigTextStyle().bigText("$title\n$why"))
            .setCategory(NotificationCompat.CATEGORY_ERROR)
            .setPriority(if (quiet) NotificationCompat.PRIORITY_LOW else NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(open(context, 0))
            .setAutoCancel(true)
            .apply { if (pop != null) setFullScreenIntent(WorkPop.pending(context, pop), true) }
            .build()
        context.getSystemService(NotificationManager::class.java).notify(LOST, number(id), notice)
    }

    fun keep(context: Context, ids: Set<Long>) {
        val manager = context.getSystemService(NotificationManager::class.java)
        val numbers = ids.map { number(it) }.toSet()
        manager.activeNotifications.filter { it.tag == TAG && it.id !in numbers }.forEach { manager.cancel(TAG, it.id) }
    }

    private fun notice(context: Context, item: WorkItem, quiet: Boolean, pop: Pop?): Notification {
        val ai = item.ai
        val status = ai?.let { WorkText.ended(it).text } ?: ""
        val text = listOfNotNull(status, ai?.summary).joinToString("\n")
        return NotificationCompat.Builder(context, if (quiet) CALM else LOUD)
            .setSmallIcon(R.drawable.work_mark)
            .setContentTitle(WorkText.named(item.project, item.title))
            .setContentText(status)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .setPriority(if (quiet) NotificationCompat.PRIORITY_LOW else NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(open(context, item.id))
            .setAutoCancel(true)
            .setWhen(ai?.until ?: System.currentTimeMillis())
            .setShowWhen(true)
            .apply { if (pop != null) setFullScreenIntent(WorkPop.pending(context, pop), true) }
            .addAction(NotificationCompat.Action.Builder(R.drawable.ic_check, (if (item.loose) Step.CHECK else Step.DONE).label, send(context, WorkReceiver.DONE, item.id, false)).build())
            .addAction(
                NotificationCompat.Action.Builder(R.drawable.ic_mic, "말로 시키기", send(context, WorkReceiver.ORDER, item.id, true))
                    .addRemoteInput(RemoteInput.Builder(WorkReceiver.TEXT).setLabel("무엇을 시킬까요?").build())
                    .build(),
            )
            .build()
    }

    private fun number(id: Long): Int = (id and 0x7fffffff).toInt()

    private fun open(context: Context, id: Long): PendingIntent = PendingIntent.getActivity(
        context,
        number(id),
        Intent(context, WatchActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            .putExtra(WorkReceiver.ITEM, id),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    private fun send(context: Context, action: String, id: Long, writes: Boolean): PendingIntent = PendingIntent.getBroadcast(
        context,
        number(id),
        Intent(context, WorkReceiver::class.java).setAction(action).putExtra(WorkReceiver.ITEM, id),
        (if (writes) PendingIntent.FLAG_MUTABLE else PendingIntent.FLAG_IMMUTABLE) or PendingIntent.FLAG_UPDATE_CURRENT,
    )
}
