package com.honestfamily.dashboard.voice

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioAttributes
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.media.AudioPlaybackConfiguration
import android.media.AudioRecordingConfiguration
import android.media.MediaRecorder
import android.os.Build
import android.os.Handler
import android.os.PowerManager
import android.os.SystemClock
import androidx.core.content.ContextCompat
import com.honestfamily.dashboard.timer.TimerService

class Around(
    private val context: Context,
    private val handler: Handler,
    private val earphone: EarphoneMic,
    private val changed: () -> Unit,
) {
    private val audio = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val power = context.getSystemService(Context.POWER_SERVICE) as PowerManager
    private val outlets = Outlets(context)
    private var mediaAt = LONG_AGO
    private var workoutAt = LONG_AGO

    @Volatile
    var speaking = false

    private val screen = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) = changed()
    }

    private val link = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            val now = intent.getIntExtra(AudioManager.EXTRA_SCO_AUDIO_STATE, AudioManager.SCO_AUDIO_STATE_ERROR)
            val before = intent.getIntExtra(AudioManager.EXTRA_SCO_AUDIO_PREVIOUS_STATE, AudioManager.SCO_AUDIO_STATE_ERROR)
            if (now == AudioManager.SCO_AUDIO_STATE_DISCONNECTED && before == AudioManager.SCO_AUDIO_STATE_CONNECTED) earphone.linkDropped()
        }
    }

    private val devices = object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(added: Array<out AudioDeviceInfo>?) = changed()

        override fun onAudioDevicesRemoved(removed: Array<out AudioDeviceInfo>?) = changed()
    }

    private val playback = object : AudioManager.AudioPlaybackCallback() {
        override fun onPlaybackConfigChanged(configs: MutableList<AudioPlaybackConfiguration>?) = changed()
    }

    private val recording = object : AudioManager.AudioRecordingCallback() {
        override fun onRecordingConfigChanged(configs: MutableList<AudioRecordingConfiguration>?) = changed()
    }

    private val mode: Any? = if (Build.VERSION.SDK_INT >= 31) AudioManager.OnModeChangedListener { changed() } else null

    fun watch() {
        ContextCompat.registerReceiver(
            context,
            screen,
            IntentFilter(Intent.ACTION_SCREEN_ON).apply { addAction(Intent.ACTION_SCREEN_OFF) },
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        ContextCompat.registerReceiver(
            context,
            link,
            IntentFilter(AudioManager.ACTION_SCO_AUDIO_STATE_UPDATED),
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        audio.registerAudioDeviceCallback(devices, handler)
        audio.registerAudioPlaybackCallback(playback, handler)
        audio.registerAudioRecordingCallback(recording, handler)
        if (Build.VERSION.SDK_INT >= 31) {
            audio.addOnModeChangedListener({ handler.post(it) }, mode as AudioManager.OnModeChangedListener)
        }
    }

    fun unwatch() {
        context.unregisterReceiver(screen)
        context.unregisterReceiver(link)
        audio.unregisterAudioDeviceCallback(devices)
        audio.unregisterAudioPlaybackCallback(playback)
        audio.unregisterAudioRecordingCallback(recording)
        if (Build.VERSION.SDK_INT >= 31) audio.removeOnModeChangedListener(mode as AudioManager.OnModeChangedListener)
    }

    fun look(own: Set<Int>): Surroundings {
        val now = SystemClock.elapsedRealtime()
        if (!speaking && sounding()) mediaAt = now
        if (TimerService.running != null) workoutAt = now
        val name = if (VoicePrefs.earphone(context)) earphone.connected()?.let { EarphoneMic.nameOf(it) } else null
        val others = audio.activeRecordingConfigurations.filter { others(it, own) }
        return Surroundings(
            inCall = audio.mode != AudioManager.MODE_NORMAL,
            earphone = name != null,
            screenOn = power.isInteractive,
            otherRecording = others.any { it.clientAudioSource !in ALWAYS_ON },
            mediaAt = mediaAt,
            workoutAt = workoutAt,
            earphoneName = name,
            alone = others.isEmpty(),
        )
    }

    fun playing(ours: Boolean = speaking): Playing {
        val volume = (100 * outlets.volume(AudioManager.STREAM_MUSIC)).toInt()
        val kind = when {
            ours -> null
            sounding() -> "media"
            audio.isMusicActive -> "music"
            else -> null
        }
        val outlet = when {
            kind == null -> Outlet.NONE
            outlets.onlyMine(MEDIA_SOUND) -> Outlet.EARPHONE
            else -> Outlet.SPEAKER
        }
        return Playing(kind, outlet, volume)
    }

    fun sounding(): Boolean = audio.activePlaybackConfigurations.any { it.audioAttributes.usage in MEDIA }

    private fun others(config: AudioRecordingConfiguration, own: Set<Int>): Boolean =
        config.clientAudioSessionId !in own && !(Build.VERSION.SDK_INT >= 29 && config.isClientSilenced)

    companion object {
        private const val LONG_AGO = -24 * 60 * 60 * 1000L
        private val ALWAYS_ON = setOf(MediaRecorder.AudioSource.REMOTE_SUBMIX, 1997, 1998, 1999, 2000)
        private val MEDIA_SOUND = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).build()
        private val MEDIA = setOf(
            AudioAttributes.USAGE_MEDIA,
            AudioAttributes.USAGE_GAME,
            AudioAttributes.USAGE_UNKNOWN,
            AudioAttributes.USAGE_ASSISTANCE_NAVIGATION_GUIDANCE,
        )
    }
}
