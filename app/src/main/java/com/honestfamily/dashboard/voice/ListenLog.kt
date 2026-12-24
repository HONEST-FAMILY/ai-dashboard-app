package com.honestfamily.dashboard.voice

import android.content.Context
import android.os.Build
import android.util.Log
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.Worker
import androidx.work.WorkerParameters
import com.honestfamily.dashboard.BuildConfig
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

object ListenLog {
    private const val NAME = "voice-listening-log"
    private const val AT_ONCE = 200
    private const val SOON_SECONDS = 30L
    private const val LATER_SECONDS = 600L
    private val urgent = setOf("exit", "error", "mic_fail", "talk", "stop", "mic_test", "learn")
    private val writer = Executors.newSingleThreadExecutor()
    private var book: LogBook? = null

    fun add(context: Context, event: String, vararg detail: Pair<String, Any?>) =
        put(context, UUID.randomUUID().toString(), System.currentTimeMillis(), event, detail.toMap())

    fun late(context: Context, by: String, reply: VoiceApi.Reply?, tookMs: Long) = add(
        context,
        "talk",
        "result" to when {
            reply == null || reply.offline -> "offline"
            reply.unreadable -> "misheard"
            reply.limit != null -> "limit"
            reply.signedOut -> "signed_out"
            else -> reply.turn?.takeIf { !it.failed && !it.pending }?.kind ?: "refused"
        },
        "by" to by,
        "answer_ms" to tookMs,
        "net" to Net.kind(context),
        "idle" to Net.idle(context).takeIf { it },
    )

    fun look(context: Context, turn: Long, asks: JSONArray, tookMs: Long, seen: Map<String, Any?>?) {
        val what = (0 until asks.length()).mapNotNull { asks.optJSONObject(it)?.text("what") }.distinct().joinToString(",")
        val detail = mapOf("what" to what, "ms" to tookMs, "status" to "failed".takeIf { seen == null }, "turn" to turn)
        put(context, UUID.randomUUID().toString(), System.currentTimeMillis(), "look", detail + seen.orEmpty())
    }

    fun put(context: Context, key: String, at: Long, event: String, detail: Map<String, Any?>) {
        val app = context.applicationContext
        writer.execute {
            try {
                open(app).add(key, at, event, detail)
                schedule(app, event in urgent)
            } catch (e: Exception) {
                Log.w("HonestVoice", "listening log", e)
            }
        }
    }

    fun send(context: Context): Boolean {
        val rows = open(context)
        while (true) {
            val batch = rows.oldest(AT_ONCE)
            if (batch.isEmpty()) return true
            val body = JSONObject()
                .put("device", Build.MODEL)
                .put("os", Build.VERSION.RELEASE)
                .put("app", BuildConfig.VERSION_NAME)
                .put("rows", JSONArray(batch))
            if (!VoiceApi.listening(context, body)) return false
            rows.drop(batch.map { it.optString("key") }.toSet())
        }
    }

    @Synchronized
    private fun open(context: Context): LogBook =
        book ?: LogBook(File(context.noBackupFilesDir, "voice-listening.log")).also { book = it }

    private fun schedule(context: Context, soon: Boolean) {
        val request = OneTimeWorkRequestBuilder<LogWorker>()
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .setInitialDelay(if (soon) SOON_SECONDS else LATER_SECONDS, TimeUnit.SECONDS)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 5, TimeUnit.MINUTES)
            .build()
        val policy = if (soon) ExistingWorkPolicy.REPLACE else ExistingWorkPolicy.KEEP
        WorkManager.getInstance(context).enqueueUniqueWork(NAME, policy, request)
    }
}

class LogWorker(context: Context, params: WorkerParameters) : Worker(context, params) {
    override fun doWork(): Result = if (ListenLog.send(applicationContext)) Result.success() else Result.retry()
}
