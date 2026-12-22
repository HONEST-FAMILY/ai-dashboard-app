package com.honestfamily.dashboard.wear.workout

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
import kotlin.math.PI
import kotlin.math.min
import kotlin.math.sin

class Signals(context: Context, private val prefs: Prefs) {
    private val audio = context.getSystemService(AudioManager::class.java)
    private val vibrator = context.getSystemService(Vibrator::class.java)
    private val voice = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_MEDIA)
        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
        .build()
    private val focus = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
        .setAudioAttributes(voice)
        .setWillPauseWhenDucked(false)
        .setOnAudioFocusChangeListener { }
        .build()

    private var silence: AudioTrack? = null
    private var short: AudioTrack? = null
    private var long: AudioTrack? = null
    private var focused = false

    fun warm() {
        if (!prefs.options.value.sound || silence != null) return
        short = track(tone(880.0, 90))
        long = track(tone(1320.0, 600))
        silence = track(ShortArray(RATE / 2))?.apply {
            try {
                setLoopPoints(0, RATE / 2, -1)
                play()
            } catch (e: Exception) {
            }
        }
    }

    fun tick() {
        if (prefs.options.value.sound) {
            warm()
            hold()
            play(short)
        }
        buzz(VibrationEffect.createOneShot(70, 190))
    }

    fun end() {
        if (prefs.options.value.sound) {
            warm()
            hold()
            play(long)
        }
        buzz(VibrationEffect.createWaveform(END_TIMES, END_FORCE, -1))
    }

    fun touch() {
        buzz(VibrationEffect.createOneShot(28, 150))
    }

    fun quiet() {
        listOf(silence, short, long).forEach { track ->
            try {
                track?.release()
            } catch (e: Exception) {
            }
        }
        silence = null
        short = null
        long = null
        letGo()
    }

    fun letGo() {
        if (!focused) return
        audio.abandonAudioFocusRequest(focus)
        focused = false
    }

    fun muted(): Boolean = audio.getStreamVolume(AudioManager.STREAM_MUSIC) == 0

    private fun hold() {
        if (focused) return
        focused = audio.requestAudioFocus(focus) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
    }

    private fun play(track: AudioTrack?) {
        if (track == null) return
        try {
            if (track.playState != AudioTrack.PLAYSTATE_STOPPED) track.stop()
            track.reloadStaticData()
            track.play()
        } catch (e: Exception) {
        }
    }

    private fun buzz(effect: VibrationEffect) {
        if (!prefs.options.value.vibration || !vibrator.hasVibrator()) return
        try {
            if (Build.VERSION.SDK_INT >= 33) {
                vibrator.vibrate(effect, VibrationAttributes.createForUsage(VibrationAttributes.USAGE_ALARM))
            } else {
                @Suppress("DEPRECATION")
                vibrator.vibrate(
                    effect,
                    AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build(),
                )
            }
        } catch (e: Exception) {
        }
    }

    private fun track(samples: ShortArray): AudioTrack? = try {
        AudioTrack.Builder()
            .setAudioAttributes(voice)
            .setAudioFormat(
                AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(RATE)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build(),
            )
            .setBufferSizeInBytes(samples.size * 2)
            .setTransferMode(AudioTrack.MODE_STATIC)
            .build()
            .also { it.write(samples, 0, samples.size) }
    } catch (e: Exception) {
        null
    }

    private fun tone(hertz: Double, ms: Int): ShortArray {
        val size = RATE * ms / 1000
        val edge = RATE * 6 / 1000
        return ShortArray(size) { i ->
            val gain = min(1.0, min(i, size - 1 - i).toDouble() / edge)
            (sin(2 * PI * hertz * i / RATE) * gain * 0.92 * Short.MAX_VALUE).toInt().toShort()
        }
    }

    private companion object {
        const val RATE = 48000
        val END_TIMES = longArrayOf(0, 320, 110, 320, 110, 620)
        val END_FORCE = intArrayOf(0, 255, 0, 255, 0, 255)
    }
}
