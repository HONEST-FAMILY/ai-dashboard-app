package com.honestfamily.finder

import android.content.Context
import android.media.AudioManager

object Before {
    private const val STREAM = "before_stream"
    private const val VOLUME = "before_volume"

    fun keep(context: Context, stream: Int, volume: Int) {
        val shelf = Shelf.of(context)
        if (shelf.contains(VOLUME)) return
        shelf.edit().putInt(STREAM, stream).putInt(VOLUME, volume).commit()
    }

    fun waiting(context: Context): Boolean = RingService.running == null && Shelf.of(context).contains(VOLUME)

    fun back(context: Context) {
        val shelf = Shelf.of(context)
        if (!shelf.contains(VOLUME)) return
        val audio = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val stream = shelf.getInt(STREAM, AudioManager.STREAM_ALARM)
        val volume = shelf.getInt(VOLUME, 0)
        try {
            audio.setStreamVolume(stream, volume, 0)
        } catch (e: SecurityException) {
        }
        if (audio.getStreamVolume(stream) == volume) shelf.edit().remove(STREAM).remove(VOLUME).commit()
    }
}
