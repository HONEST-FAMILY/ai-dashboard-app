package com.honestfamily.finder

import android.app.NotificationManager
import android.content.Context
import android.media.AudioManager

object Before {
    private const val VOLUME = "before_volume"
    private const val FILTER = "before_filter"

    fun keep(context: Context, volume: Int, filter: Int) {
        val shelf = Shelf.of(context)
        if (shelf.contains(VOLUME)) return
        shelf.edit().putInt(VOLUME, volume).putInt(FILTER, filter).commit()
    }

    fun back(context: Context) {
        val shelf = Shelf.of(context)
        if (!shelf.contains(VOLUME)) return
        val volume = shelf.getInt(VOLUME, 0)
        val filter = shelf.getInt(FILTER, NotificationManager.INTERRUPTION_FILTER_UNKNOWN)
        val audio = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val notices = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        try {
            audio.setStreamVolume(AudioManager.STREAM_ALARM, volume, 0)
            if (filter != NotificationManager.INTERRUPTION_FILTER_UNKNOWN && filter != notices.currentInterruptionFilter && notices.isNotificationPolicyAccessGranted) {
                notices.setInterruptionFilter(filter)
            }
        } catch (e: SecurityException) {
        }
        shelf.edit().remove(VOLUME).remove(FILTER).commit()
    }
}
