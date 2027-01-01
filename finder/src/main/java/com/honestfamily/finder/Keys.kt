package com.honestfamily.finder

import android.content.Context
import android.media.AudioAttributes
import android.media.VolumeProvider
import android.media.session.MediaSession
import android.media.session.PlaybackState

class Keys(private val context: Context, private val pressed: () -> Unit) {
    private var sessions = emptyList<MediaSession>()

    fun start(sound: AudioAttributes) {
        sessions = listOfNotNull(
            open { setPlaybackToLocal(sound) },
            open { setPlaybackToRemote(SideKeys()) },
        )
    }

    fun stop() {
        sessions.forEach { it.release() }
        sessions = emptyList()
    }

    private fun open(place: MediaSession.() -> Unit): MediaSession? = try {
        MediaSession(context, "finder").apply {
            setCallback(object : MediaSession.Callback() {})
            place()
            setPlaybackState(PlaybackState.Builder().setState(PlaybackState.STATE_PLAYING, 0L, 1f).build())
            isActive = true
        }
    } catch (e: Exception) {
        null
    }

    private inner class SideKeys : VolumeProvider(VOLUME_CONTROL_RELATIVE, MOST, MIDDLE) {
        override fun onAdjustVolume(direction: Int) {
            if (direction != 0) pressed()
        }
    }

    private companion object {
        const val MOST = 10
        const val MIDDLE = 5
    }
}
