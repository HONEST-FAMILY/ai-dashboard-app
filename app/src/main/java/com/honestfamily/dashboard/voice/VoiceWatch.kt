package com.honestfamily.dashboard.voice

import android.content.Context
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.Worker
import androidx.work.WorkerParameters
import java.util.concurrent.TimeUnit

class VoiceWatch(context: Context, params: WorkerParameters) : Worker(context, params) {
    override fun doWork(): Result {
        val app = applicationContext
        if (!VoicePrefs.on(app)) {
            WorkManager.getInstance(app).cancelUniqueWork(NAME)
            return Result.success()
        }
        if (VoiceService.running != null || !VoiceCenter.micAllowed(app)) return Result.success()
        LastExit.look(app)
        if (!VoiceService.wakeUp(app, "watch")) VoiceNotices(app).off(LastExit.why)
        return Result.success()
    }

    companion object {
        private const val NAME = "voice-watch"

        fun keep(context: Context) {
            val request = PeriodicWorkRequestBuilder<VoiceWatch>(15, TimeUnit.MINUTES).setInitialDelay(15, TimeUnit.MINUTES).build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(NAME, ExistingPeriodicWorkPolicy.KEEP, request)
        }
    }
}
