package com.honestfamily.finder

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioFocusRequest
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.os.Build
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager

class Loudly(private val context: Context) {
    private val audio = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val vibrator: Vibrator = if (Build.VERSION.SDK_INT >= 31) {
        (context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager).defaultVibrator
    } else {
        @Suppress("DEPRECATION")
        context.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
    }
    private var focus: AudioFocusRequest? = null
    private var track: AudioTrack? = null
    private var stream = AudioManager.STREAM_ALARM
    private var raised = 0
    private var music = 0

    fun start(): AudioAttributes {
        open(AudioManager.STREAM_ALARM)
        val barred = audio.isStreamMute(AudioManager.STREAM_ALARM)
        if (barred) {
            Before.back(context)
            open(AudioManager.STREAM_VOICE_CALL)
        }
        val attributes = AudioAttributes.Builder()
            .setUsage(if (barred) AudioAttributes.USAGE_VOICE_COMMUNICATION else AudioAttributes.USAGE_ALARM)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()
        music = audio.getStreamVolume(AudioManager.STREAM_MUSIC)
        focus = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
            .setAudioAttributes(attributes)
            .setOnAudioFocusChangeListener { }
            .build()
            .also { audio.requestAudioFocus(it) }
        track = sound(attributes)
        track?.play()
        vibrate(attributes, barred)
        return attributes
    }

    fun keep() {
        if (audio.getStreamVolume(stream) < raised) raise()
    }

    fun touched(stream: Int, value: Int): Boolean = when (stream) {
        this.stream -> value != raised
        AudioManager.STREAM_MUSIC -> value != music
        else -> false
    }

    fun stop() {
        track?.let {
            try {
                it.pause()
                it.flush()
            } catch (e: IllegalStateException) {
            }
            it.release()
        }
        track = null
        vibrator.cancel()
        focus?.let { audio.abandonAudioFocusRequest(it) }
        focus = null
        Before.back(context)
    }

    private fun open(stream: Int) {
        this.stream = stream
        raised = audio.getStreamMaxVolume(stream)
        Before.keep(context, stream, audio.getStreamVolume(stream))
        raise()
    }

    private fun raise() {
        try {
            audio.setStreamVolume(stream, raised, 0)
        } catch (e: SecurityException) {
        }
    }

    private fun sound(attributes: AudioAttributes): AudioTrack? = try {
        val samples = Tone.read(context)
        AudioTrack.Builder()
            .setAudioAttributes(attributes)
            .setAudioFormat(
                AudioFormat.Builder()
                    .setSampleRate(Tone.RATE)
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build()
            )
            .setTransferMode(AudioTrack.MODE_STATIC)
            .setBufferSizeInBytes(samples.size * 2)
            .build()
            .apply {
                write(samples, 0, samples.size)
                setLoopPoints(0, samples.size, -1)
                speaker()?.let { preferredDevice = it }
            }
    } catch (e: Exception) {
        null
    }

    private fun speaker(): AudioDeviceInfo? =
        audio.getDevices(AudioManager.GET_DEVICES_OUTPUTS).firstOrNull { it.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER }

    private fun vibrate(attributes: AudioAttributes, barred: Boolean) {
        if (!vibrator.hasVibrator()) return
        val effect = VibrationEffect.createWaveform(BUZZ, 0)
        if (Build.VERSION.SDK_INT >= 33) {
            val usage = if (barred) VibrationAttributes.USAGE_ACCESSIBILITY else VibrationAttributes.USAGE_ALARM
            vibrator.vibrate(effect, VibrationAttributes.createForUsage(usage))
        } else {
            @Suppress("DEPRECATION")
            vibrator.vibrate(effect, attributes)
        }
    }

    private companion object {
        val BUZZ = longArrayOf(0, 500, 300)
    }
}
