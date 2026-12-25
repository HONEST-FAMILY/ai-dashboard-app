package com.honestfamily.dashboard.voice

import android.content.Context
import android.os.SystemClock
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
        val app = applicationContext
        OrderStore.settle(WAIT_MS) { isStopped }
        if (VoiceCenter.talking) return Result.retry()
        if (limited(app) > 0) {
            schedule(app)
            return Result.success()
        }
        var again = false
        for (stored in OrderStore.waiting(app)) {
            if (!OrderStore.begin(stored.clientId)) continue
            val began = SystemClock.elapsedRealtime()
            val reply = VoiceApi.settled(app, VoiceApi.send(app, stored, null), WAIT_MS, stopped = { isStopped })
            val turn = reply.turn
            ListenLog.late(app, "stored", reply, SystemClock.elapsedRealtime() - began)
            when {
                turn != null && !turn.pending && !turn.failed -> {
                    answered(app)
                    OrderStore.remove(app, stored.clientId)
                    VoiceCenter.remember(turn)
                    if (!turn.misheard || stored.trigger != VoiceService.WAKE) VoiceNotices(app).late(turn, stored.cut)
                }
                reply.unreadable -> {
                    OrderStore.remove(app, stored.clientId)
                    VoiceNotices(app).unreadable()
                }
                else -> again = true
            }
            OrderStore.end(stored.clientId)
            if (reply.limit != null) {
                limit(app)
                VoiceNotices(app).limit(reply.limit, false)
                schedule(app)
                return Result.success()
            }
        }
        return if (again) Result.retry() else Result.success()
    }

    companion object {
        private const val NAME = "voice-orders"
        private const val WAIT_MS = 2 * 60_000L
        private const val SOON_MS = 20_000L
        private const val LIMIT_MS = 30 * 60_000L

        fun limit(context: Context) = VoicePrefs.setLimitedUntil(context, System.currentTimeMillis() + LIMIT_MS)

        fun answered(context: Context) {
            VoicePrefs.setLimitedUntil(context, 0)
            if (VoicePrefs.limitTold(context) == null) return
            VoicePrefs.setLimitTold(context, null)
            VoiceNotices(context).hideLimit()
        }

        fun limited(context: Context): Long =
            (VoicePrefs.limitedUntil(context) - System.currentTimeMillis()).coerceIn(0, LIMIT_MS)

        fun schedule(context: Context, afterMs: Long = SOON_MS) {
            val request = OneTimeWorkRequestBuilder<OrderWorker>()
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .setInitialDelay(maxOf(afterMs, limited(context)), TimeUnit.MILLISECONDS)
                .setBackoffCriteria(BackoffPolicy.LINEAR, 30, TimeUnit.SECONDS)
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork(NAME, ExistingWorkPolicy.REPLACE, request)
        }
    }
}
