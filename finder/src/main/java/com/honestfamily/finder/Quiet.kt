package com.honestfamily.finder

import android.app.NotificationManager
import android.content.Context
import android.media.AudioManager

object Quiet {
    private const val FAINT = 3

    fun now(context: Context): Boolean {
        val audio = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val notices = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        return quiet(
            audio.ringerMode == AudioManager.RINGER_MODE_NORMAL,
            notices.currentInterruptionFilter,
            audio.getStreamVolume(AudioManager.STREAM_RING),
            audio.getStreamMaxVolume(AudioManager.STREAM_RING),
        )
    }

    fun quiet(loud: Boolean, filter: Int, ring: Int, most: Int): Boolean = !loud || hushed(filter) || ring * FAINT < most

    private fun hushed(filter: Int) = filter == NotificationManager.INTERRUPTION_FILTER_PRIORITY ||
        filter == NotificationManager.INTERRUPTION_FILTER_ALARMS ||
        filter == NotificationManager.INTERRUPTION_FILTER_NONE
}
