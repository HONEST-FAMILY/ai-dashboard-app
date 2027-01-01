package com.honestfamily.finder

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioManager
import android.os.SystemClock
import android.telephony.TelephonyManager

object Calls {
    private val told = Told()

    fun rang(context: Context, number: String) {
        val person = Family.find(context, number) ?: return
        if (!ringing(context) || talking(context)) return
        if (told.first(person.number, SystemClock.elapsedRealtime()) && Quiet.now(context)) Ring.start(context, Why.CALL, person.name)
    }

    fun answered(context: Context) = Ring.stop(context)

    fun ended(context: Context) {
        told.over()
        Ring.callEnded(context)
    }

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
}
