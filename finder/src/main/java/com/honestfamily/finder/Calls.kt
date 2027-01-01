package com.honestfamily.finder

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioManager
import android.telephony.TelephonyManager

object Calls {
    private const val KEY = "calls"
    private const val SLACK_MS = 15_000L

    fun rang(context: Context, number: String) {
        val person = Family.find(context, number) ?: return
        if (!ringing(context) || talking(context)) return
        val now = System.currentTimeMillis()
        val logged = CallBook.since(context, now - CallRun.WINDOW_MS).filter { Numbers.same(it.number, person.number) }
        val before = kept(context)
        val next = before.rang(now, person.number, logged)
        keep(context, next)
        if (next.last != before.last && next.enough && Quiet.now(context)) Ring.start(context, Why.CALL, person.name)
    }

    fun answered(context: Context) {
        keep(context, kept(context).answered(System.currentTimeMillis()))
        Ring.stop(context)
    }

    fun ended(context: Context) {
        keep(context, kept(context).ended())
        RingService.running?.callEnded()
    }

    fun forget(context: Context) = keep(context, kept(context).forget(System.currentTimeMillis()))

    fun settled(context: Context): Boolean = talking(context) || refused(context, System.currentTimeMillis())

    fun refused(context: Context, since: Long): Boolean = CallBook.since(context, since - SLACK_MS).lastOrNull()?.refused == true

    @SuppressLint("MissingPermission")
    @Suppress("DEPRECATION")
    fun ringing(context: Context): Boolean = try {
        (context.getSystemService(Context.TELEPHONY_SERVICE) as TelephonyManager).callState == TelephonyManager.CALL_STATE_RINGING
    } catch (e: SecurityException) {
        true
    }

    private fun talking(context: Context): Boolean {
        val mode = (context.getSystemService(Context.AUDIO_SERVICE) as AudioManager).mode
        return mode == AudioManager.MODE_IN_CALL || mode == AudioManager.MODE_IN_COMMUNICATION
    }

    private fun kept(context: Context): CallRun = CallRun.of(Shelf.of(context).getString(KEY, null))

    private fun keep(context: Context, run: CallRun) = Shelf.of(context).edit().putString(KEY, run.text()).apply()
}
