package com.honestfamily.dashboard.voice

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.Worker
import androidx.work.WorkerParameters
import java.util.concurrent.TimeUnit

class OrderWorker(context: Context, params: WorkerParameters) : Worker(context, params) {

    override fun doWork(): Result {
        if (VoiceCenter.talking) return Result.retry()
        var again = false
        OrderStore.waiting(applicationContext).forEach { stored ->
            if (!OrderStore.begin(stored.clientId)) return@forEach
            val reply = VoiceApi.settled(applicationContext, VoiceApi.send(applicationContext, stored, true), WAIT_MS)
            val turn = reply.turn
            when {
                turn != null && !turn.thinking -> {
                    OrderStore.remove(applicationContext, stored.clientId)
                    VoiceCenter.remember(turn)
                    VoiceNotices(applicationContext).late(turn, stored.cut)
                }
                reply.unreadable -> {
                    OrderStore.remove(applicationContext, stored.clientId)
                    VoiceNotices(applicationContext).unreadable()
                }
                else -> again = true
            }
            OrderStore.end(stored.clientId)
        }
        return if (again) Result.retry() else Result.success()
    }

    companion object {
        private const val NAME = "voice-orders"
        private const val WAIT_MS = 2 * 60_000L

        fun schedule(context: Context) {
            val request = OneTimeWorkRequestBuilder<OrderWorker>()
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .setInitialDelay(20, TimeUnit.SECONDS)
                .setBackoffCriteria(BackoffPolicy.LINEAR, 30, TimeUnit.SECONDS)
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork(NAME, ExistingWorkPolicy.REPLACE, request)
        }
    }
}
