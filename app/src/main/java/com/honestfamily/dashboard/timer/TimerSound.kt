package com.honestfamily.dashboard.timer

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.os.Build
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager

class TimerSound(context: Context) {
    private val audio = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val vibrator: Vibrator = if (Build.VERSION.SDK_INT >= 31) {
        (context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager).defaultVibrator
    } else {
        @Suppress("DEPRECATION")
        context.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
    }
    private val attributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_MEDIA)
        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
        .build()
    private val focus = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
        .setAudioAttributes(attributes)
        .setOnAudioFocusChangeListener { }
        .build()
    private var track: AudioTrack? = null
    val playing: Boolean get() = track != null

    fun start(leftMs: Long) {
        stop()
        val samples = CountdownTone.samples()
        val made = try {
            AudioTrack.Builder()
                .setAudioAttributes(attributes)
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setSampleRate(CountdownTone.RATE)
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build()
                )
                .setTransferMode(AudioTrack.MODE_STATIC)
                .setBufferSizeInBytes(samples.size * 2)
                .build()
        } catch (e: Exception) {
            return
        }
        made.write(samples, 0, samples.size)
        made.setPlaybackHeadPosition(CountdownTone.skipFrames(leftMs).coerceAtMost(samples.size - 1))
        try {
            made.play()
            track = made
        } catch (e: Exception) {
            made.release()
        }
    }

    fun duck() {
        audio.requestAudioFocus(focus)
    }

    fun stop() {
        track?.let {
            try {
                it.pause()
                it.flush()
            } catch (e: Exception) {
            }
            it.release()
        }
        track = null
        audio.abandonAudioFocusRequest(focus)
    }

    fun tick() = vibrate(VibrationEffect.createOneShot(60, 160))

    fun end() = vibrate(VibrationEffect.createWaveform(longArrayOf(0, 450, 140, 450, 140, 650), -1))

    private fun vibrate(effect: VibrationEffect) {
        if (!vibrator.hasVibrator()) return
        if (Build.VERSION.SDK_INT >= 33) {
            vibrator.vibrate(effect, VibrationAttributes.createForUsage(VibrationAttributes.USAGE_ALARM))
        } else {
            @Suppress("DEPRECATION")
            vibrator.vibrate(
                effect,
                AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).build()
            )
        }
    }
}
