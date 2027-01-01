package com.honestfamily.finder

import android.content.Context
import android.media.AudioManager
import android.provider.CallLog

object Calls {
    private const val KEY = "calls"

    fun rang(context: Context, number: String) {
        val person = Family.find(context, number) ?: return
        if (talking(context)) return
        val before = now(context)
        val kept = if (!before.open && before.times.isNotEmpty() && refused(context, before.times.last())) before.forget() else before
        val next = kept.rang(System.currentTimeMillis())
        keep(context, next)
        if (next.last != before.last && next.enough && Quiet.now(context)) Ring.start(context, Why.CALL, person.name)
    }

    fun answered(context: Context) {
        keep(context, now(context).answered())
        Ring.stop(context)
    }

    fun ended(context: Context) {
        keep(context, now(context).ended())
        RingService.running?.callEnded()
    }

    fun forget(context: Context) = keep(context, now(context).forget())

    fun refused(context: Context, since: Long): Boolean = try {
        val latest = CallLog.Calls.CONTENT_URI.buildUpon().appendQueryParameter(CallLog.Calls.LIMIT_PARAM_KEY, "1").build()
        context.contentResolver.query(latest, arrayOf(CallLog.Calls.TYPE), "${CallLog.Calls.DATE} >= ?", arrayOf((since - SLACK_MS).toString()), "${CallLog.Calls.DATE} DESC")?.use {
            it.moveToFirst() && it.getInt(0) == CallLog.Calls.REJECTED_TYPE
        } ?: false
    } catch (e: Exception) {
        false
    }

    private fun talking(context: Context): Boolean {
        val mode = (context.getSystemService(Context.AUDIO_SERVICE) as AudioManager).mode
        return mode == AudioManager.MODE_IN_CALL || mode == AudioManager.MODE_IN_COMMUNICATION
    }

    private fun now(context: Context): CallRun = CallRun.of(Shelf.of(context).getString(KEY, null))

    private fun keep(context: Context, run: CallRun) = Shelf.of(context).edit().putString(KEY, run.text()).apply()

    private const val SLACK_MS = 5_000L
}
