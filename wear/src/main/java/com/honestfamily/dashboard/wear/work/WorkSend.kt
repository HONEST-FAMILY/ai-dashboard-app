package com.honestfamily.dashboard.wear.work

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.SystemClock
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import android.media.AudioAttributes
import android.os.Build
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import java.util.concurrent.TimeUnit

object WorkSend {
    fun send(context: Context) {
        val request = OneTimeWorkRequestBuilder<WorkSendWorker>()
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork("work-send", ExistingWorkPolicy.KEEP, request)
    }
}

class WorkSendWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result =
        if (WorkRepo.get(applicationContext).sync(false)) Result.success() else Result.retry()
}

object WorkAlarm {
    fun set(context: Context, wait: Long) {
        val manager = context.getSystemService(AlarmManager::class.java)
        manager.setAndAllowWhileIdle(
            AlarmManager.ELAPSED_REALTIME_WAKEUP,
            SystemClock.elapsedRealtime() + wait,
            PendingIntent.getBroadcast(
                context,
                0,
                Intent(context, WorkReceiver::class.java).setAction(WorkReceiver.LOOK),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            ),
        )
    }
}

object WorkBuzz {
    private val ended = VibrationEffect.createWaveform(longArrayOf(0, 110, 90, 220), intArrayOf(0, 200, 0, 255), -1)
    private val done = VibrationEffect.createOneShot(28, 150)

    fun news(context: Context) = buzz(context, ended)

    fun done(context: Context) = buzz(context, done)

    private fun buzz(context: Context, effect: VibrationEffect) {
        val vibrator = context.getSystemService(Vibrator::class.java) ?: return
        if (!vibrator.hasVibrator()) return
        try {
            if (Build.VERSION.SDK_INT >= 33) {
                vibrator.vibrate(effect, VibrationAttributes.createForUsage(VibrationAttributes.USAGE_NOTIFICATION))
            } else {
                @Suppress("DEPRECATION")
                vibrator.vibrate(
                    effect,
                    AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_NOTIFICATION)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build(),
                )
            }
        } catch (e: Exception) {
        }
    }
}
