package com.honestfamily.dashboard.wear.work

import android.app.AlarmManager
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioManager
import android.os.Build
import android.os.SystemClock
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import android.provider.Settings
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.honestfamily.dashboard.wear.workout.Ring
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
    override suspend fun doWork(): Result {
        val repo = WorkRepo.get(applicationContext)
        return if (repo.sync(repo.behind)) Result.success() else Result.retry()
    }
}

object WorkAlarm {
    fun set(context: Context, wait: Long) {
        val manager = context.getSystemService(AlarmManager::class.java)
        val at = SystemClock.elapsedRealtime() + wait
        val look = PendingIntent.getBroadcast(
            context,
            0,
            Intent(context, WorkReceiver::class.java).setAction(WorkReceiver.LOOK),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        if (Build.VERSION.SDK_INT < 31 || manager.canScheduleExactAlarms()) {
            manager.setExactAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, at, look)
        } else {
            manager.setAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, at, look)
        }
    }
}

object WorkBuzz {
    private val done = VibrationEffect.createOneShot(28, 150)

    fun ring(context: Context, rounds: Int): Long {
        if (silent(context)) return 0
        val times = Ring.times(rounds)
        buzz(context, VibrationEffect.createWaveform(times, Ring.force(rounds), -1))
        return times.sum()
    }

    fun stop(context: Context) {
        context.getSystemService(Vibrator::class.java)?.cancel()
    }

    fun done(context: Context) = buzz(context, done)

    fun silent(context: Context): Boolean =
        context.getSystemService(NotificationManager::class.java).currentInterruptionFilter > NotificationManager.INTERRUPTION_FILTER_ALL ||
            context.getSystemService(AudioManager::class.java).ringerMode == AudioManager.RINGER_MODE_SILENT ||
            Settings.Global.getInt(context.contentResolver, THEATER, 0) == 1

    private fun buzz(context: Context, effect: VibrationEffect) {
        val vibrator = context.getSystemService(Vibrator::class.java) ?: return
        if (!vibrator.hasVibrator()) return
        try {
            if (Build.VERSION.SDK_INT >= 33) {
                vibrator.vibrate(effect, VibrationAttributes.createForUsage(VibrationAttributes.USAGE_ALARM))
            } else {
                @Suppress("DEPRECATION")
                vibrator.vibrate(
                    effect,
                    AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build(),
                )
            }
        } catch (e: Exception) {
        }
    }

    private const val THEATER = "theater_mode_on"
}
