package com.honestfamily.dashboard

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.Worker
import androidx.work.WorkerParameters
import java.util.concurrent.TimeUnit

class ReminderWorker(context: Context, params: WorkerParameters) : Worker(context, params) {

    override fun doWork(): Result =
        if (ReminderScheduler.syncNow(applicationContext) || runAttemptCount >= TRIES) Result.success() else Result.retry()

    companion object {
        private const val EVERY = "reminders_every"
        private const val SOON = "reminders_soon"
        private const val EVERY_HOURS = 6L
        private const val TRIES = 6
        private val ONLINE = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()

        fun keep(context: Context) {
            val request = PeriodicWorkRequestBuilder<ReminderWorker>(EVERY_HOURS, TimeUnit.HOURS).setConstraints(ONLINE).build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(EVERY, ExistingPeriodicWorkPolicy.KEEP, request)
        }

        fun soon(context: Context) {
            val request = OneTimeWorkRequestBuilder<ReminderWorker>()
                .setConstraints(ONLINE)
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork(SOON, ExistingWorkPolicy.REPLACE, request)
        }
    }
}
