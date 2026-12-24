package com.honestfamily.dashboard.voice

import android.content.Context
import android.os.SystemClock
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.Data
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.Worker
import androidx.work.WorkerParameters
import com.honestfamily.dashboard.look.PhoneLook
import java.util.concurrent.TimeUnit

enum class Sent {
    DONE, DROPPED, AGAIN, FAILED;

    companion object {
        const val TOO_BIG = 413
        private const val DAY_MS = 24 * 60 * 60_000L
        private const val MISSING_TRIES = 3
        private const val MB = 1024L * 1024

        fun of(code: Int, tries: Int, ageMs: Long): Sent = when {
            code in 200..299 -> DONE
            code == 409 || code == 410 -> DROPPED
            code == 404 || code == TOO_BIG || code == 422 -> FAILED
            ageMs >= DAY_MS || (code == VoiceApi.NO_FILE && tries >= MISSING_TRIES) -> FAILED
            else -> AGAIN
        }

        fun most(what: String): Long = (if (what == "recording") 200 else 50) * MB
    }
}

class SendWorker(context: Context, params: WorkerParameters) : Worker(context, params) {

    override fun doWork(): Result {
        val app = applicationContext
        val file = TurnFile(text(REF), text(KEY), text(TO), text(WHAT))
        if (VoicePrefs.sent(app, file.key)) return Result.success()
        val began = SystemClock.elapsedRealtime()
        val source = try {
            PhoneLook.source(app, file.ref)
        } catch (e: Exception) {
            null
        }
        val code = when {
            source == null -> VoiceApi.NO_FILE
            source.size > Sent.most(file.what) -> Sent.TOO_BIG
            else -> VoiceApi.attach(app, file, source) { isStopped }
        }
        val tries = runAttemptCount + 1
        val sent = Sent.of(code, tries, System.currentTimeMillis() - inputData.getLong(AT, 0))
        if (sent == Sent.AGAIN) return Result.retry()
        if (sent == Sent.DONE) VoicePrefs.setSent(app, file.key)
        ListenLog.add(
            app,
            "send",
            "what" to file.what,
            "ms" to SystemClock.elapsedRealtime() - began,
            "size" to source?.size,
            "code" to code,
            "tries" to tries,
        )
        if (sent == Sent.FAILED) VoiceNotices(app).unattached(file.what, inputData.getString(PAGE) ?: page(app, file))
        return Result.success()
    }

    private fun page(context: Context, file: TurnFile): String? =
        VoiceApi.orders(context)?.firstOrNull { "/orders/${it.id}/" in file.to }?.issueUrl

    private fun text(name: String): String = inputData.getString(name).orEmpty()

    companion object {
        private const val NAME = "voice-file-"
        private const val REF = "ref"
        private const val KEY = "key"
        private const val TO = "to"
        private const val WHAT = "what"
        private const val PAGE = "page"
        private const val AT = "at"

        fun schedule(context: Context, file: TurnFile, page: String?) {
            if (VoicePrefs.sent(context, file.key)) return
            val input = Data.Builder()
                .putString(REF, file.ref)
                .putString(KEY, file.key)
                .putString(TO, file.to)
                .putString(WHAT, file.what)
                .putString(PAGE, page)
                .putLong(AT, System.currentTimeMillis())
                .build()
            val request = OneTimeWorkRequestBuilder<SendWorker>()
                .setInputData(input)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork(NAME + file.key, ExistingWorkPolicy.KEEP, request)
        }
    }
}
