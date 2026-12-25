package com.honestfamily.dashboard.look

import android.content.Context
import android.os.CancellationSignal
import android.os.SystemClock
import android.provider.Telephony
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.Worker
import androidx.work.WorkerParameters
import com.honestfamily.dashboard.act.ActAccess
import com.honestfamily.dashboard.voice.ListenLog
import java.util.concurrent.TimeUnit

object LookNotes {
    private const val PERMS = "perms"
    private const val DAILY = "look_store"
    private const val EVERY_HOURS = 24L
    private const val WEEK_MS = 7 * 24 * 60 * 60_000L
    private const val HOUR_MS = 60 * 60_000L
    private const val LONG_MS = 20_000L
    private const val PIECE = 60
    private const val PIECES = 8

    @Synchronized
    fun check(context: Context) {
        val app = context.applicationContext
        val prefs = LookPermissions.prefs(app)
        val state = LookPermissions.ALL.map { it to LookPermissions.granted(app, it) } +
            listOf("some" to LookPermissions.partly(app), "blocked" to (LookPermissions.stuck(app, "messages") == LookPermissions.Stuck.RESTRICTED))
        val can = ActAccess.can(app)
        val now = state.joinToString(",") { (name, on) -> "$name=$on" } + ",can=$can"
        val before = prefs.getString(PERMS, null)
        if (now == before) return
        LookPermissions.forget(app)
        prefs.edit().putString(PERMS, now).apply()
        ListenLog.add(app, "perms", *state.toTypedArray(), "can" to can)
        if (LookPermissions.granted(app, "messages") && before?.contains("messages=true") != true) daily(app)
    }

    fun store(context: Context) {
        if (!LookPermissions.granted(context, "messages")) return
        val now = System.currentTimeMillis()
        val read = Reader(context, CancellationSignal(), SystemClock.elapsedRealtime() + LONG_MS)
        val tally = Messages(read, People(read, false)) { emptyList() }.tally(now - WEEK_MS)
        ListenLog.add(
            context,
            "store",
            "sms" to tally.sms,
            "mms" to tally.mms,
            "chat" to tally.chat,
            "app" to Telephony.Sms.getDefaultSmsPackage(context),
            "newest_h" to tally.newest?.let { (now - it).coerceAtLeast(0) / HOUR_MS },
            "im_why" to tally.why,
            *pieces("im_cols", tally.columns),
            *pieces("ft_cols", tally.files),
        )
    }

    fun pieces(name: String, words: List<String>): Array<Pair<String, String>> {
        val lines = ArrayList<String>()
        words.map { it.take(PIECE) }.forEach { word ->
            val last = lines.lastOrNull()
            if (last != null && last.length + 1 + word.length <= PIECE) lines[lines.lastIndex] = "$last,$word" else lines.add(word)
        }
        return lines.take(PIECES).mapIndexed { at, line -> (if (at == 0) name else "$name${at + 1}") to line }.toTypedArray()
    }

    private fun daily(context: Context) {
        val request = PeriodicWorkRequestBuilder<StoreWorker>(EVERY_HOURS, TimeUnit.HOURS).build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(DAILY, ExistingPeriodicWorkPolicy.CANCEL_AND_REENQUEUE, request)
    }
}

class StoreWorker(context: Context, params: WorkerParameters) : Worker(context, params) {
    override fun doWork(): Result {
        LookNotes.store(applicationContext)
        return Result.success()
    }
}
