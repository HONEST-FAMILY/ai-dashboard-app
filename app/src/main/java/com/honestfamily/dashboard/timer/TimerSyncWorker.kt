package com.honestfamily.dashboard.timer

import android.content.Context
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.Worker
import androidx.work.WorkerParameters

class TimerSyncWorker(context: Context, params: WorkerParameters) : Worker(context, params) {

    override fun doWork(): Result = if (TimerCenter.sendNow(applicationContext)) Result.success() else Result.retry()

    companion object {
        private const val NAME = "workout_timer_checks"

        fun schedule(context: Context) {
            val request = OneTimeWorkRequestBuilder<TimerSyncWorker>()
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork(NAME, ExistingWorkPolicy.REPLACE, request)
        }
    }
}
