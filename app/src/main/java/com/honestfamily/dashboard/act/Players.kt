package com.honestfamily.dashboard.act

import android.content.ComponentName
import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.SystemClock
import android.view.KeyEvent
import com.honestfamily.dashboard.ChatNotificationListener

class Players(private val context: Context) {
    class Mark(val song: String, val state: Int, val at: Long)

    private val audio = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val sessions = context.getSystemService(Context.MEDIA_SESSION_SERVICE) as MediaSessionManager

    fun press(code: Int) {
        val now = SystemClock.uptimeMillis()
        audio.dispatchMediaKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_DOWN, code, 0))
        audio.dispatchMediaKeyEvent(KeyEvent(now, SystemClock.uptimeMillis(), KeyEvent.ACTION_UP, code, 0))
    }

    fun sounding(): Boolean = audio.activePlaybackConfigurations.any { it.audioAttributes.usage in MUSIC }

    fun all(): List<MediaController>? = try {
        sessions.getActiveSessions(ComponentName(context, ChatNotificationListener::class.java)).filter { it.packageName != context.packageName }
    } catch (e: SecurityException) {
        null
    }

    fun main(rows: List<MediaController>): MediaController? = rows.firstOrNull { going(it) } ?: rows.firstOrNull()

    fun going(player: MediaController): Boolean = player.playbackState?.state in GOING

    fun mark(player: MediaController): Mark {
        val state = player.playbackState
        val data = player.metadata
        val song = listOf(
            data?.getString(MediaMetadata.METADATA_KEY_MEDIA_ID),
            title(player),
            artist(player),
            data?.getLong(MediaMetadata.METADATA_KEY_DURATION),
            state?.activeQueueItemId,
        ).joinToString("|")
        val since = if (state?.state == PlaybackState.STATE_PLAYING) SystemClock.elapsedRealtime() - state.lastPositionUpdateTime else 0L
        return Mark(song, state?.state ?: 0, (state?.position ?: 0L) + (since * (state?.playbackSpeed ?: 1f)).toLong())
    }

    fun title(player: MediaController): String? =
        text(player, MediaMetadata.METADATA_KEY_TITLE) ?: text(player, MediaMetadata.METADATA_KEY_DISPLAY_TITLE)

    fun artist(player: MediaController): String? =
        text(player, MediaMetadata.METADATA_KEY_ARTIST) ?: text(player, MediaMetadata.METADATA_KEY_ALBUM_ARTIST)
            ?: text(player, MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE)

    private fun text(player: MediaController, key: String): String? = player.metadata?.getText(key)?.toString()?.takeIf { it.isNotBlank() }

    companion object {
        private val MUSIC = setOf(AudioAttributes.USAGE_MEDIA, AudioAttributes.USAGE_UNKNOWN)
        private val GOING = setOf(
            PlaybackState.STATE_PLAYING,
            PlaybackState.STATE_BUFFERING,
            PlaybackState.STATE_CONNECTING,
            PlaybackState.STATE_FAST_FORWARDING,
            PlaybackState.STATE_REWINDING,
            PlaybackState.STATE_SKIPPING_TO_NEXT,
            PlaybackState.STATE_SKIPPING_TO_PREVIOUS,
            PlaybackState.STATE_SKIPPING_TO_QUEUE_ITEM,
        )
    }
}
