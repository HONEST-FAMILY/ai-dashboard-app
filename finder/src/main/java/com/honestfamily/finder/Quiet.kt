package com.honestfamily.finder

import android.app.NotificationManager
import android.content.Context
import android.media.AudioManager

object Quiet {
    private const val FAINT = 3

    fun now(context: Context): Boolean {
        val audio = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        return quiet(
            audio.ringerMode == AudioManager.RINGER_MODE_NORMAL,
            filter(context),
            audio.getStreamVolume(AudioManager.STREAM_RING),
            audio.getStreamMaxVolume(AudioManager.STREAM_RING),
        )
    }

    fun undisturbed(context: Context): Boolean = hushed(filter(context))

    fun quiet(loud: Boolean, filter: Int, ring: Int, most: Int): Boolean = !loud || hushed(filter) || ring * FAINT < most

    private fun filter(context: Context) = (context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager).currentInterruptionFilter

    private fun hushed(filter: Int) = filter == NotificationManager.INTERRUPTION_FILTER_PRIORITY ||
        filter == NotificationManager.INTERRUPTION_FILTER_ALARMS ||
        filter == NotificationManager.INTERRUPTION_FILTER_NONE
}
