package com.honestfamily.dashboard.act

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioFocusRequest
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import com.honestfamily.dashboard.voice.Outlets

class ClockSound(private val context: Context) {
    private val audio = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val vibrator: Vibrator = if (Build.VERSION.SDK_INT >= 31) {
        (context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager).defaultVibrator
    } else {
        @Suppress("DEPRECATION")
        context.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
    }
    private val attributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_ALARM)
        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
        .build()
    private val focus = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
        .setAudioAttributes(attributes)
        .setOnAudioFocusChangeListener { }
        .build()
    private val handler = Handler(Looper.getMainLooper())
    private var tracks = emptyList<AudioTrack>()
    private var going = false
    private var quiet = false
    private var level = 1f
    private var volume: Int? = null

    fun start(gently: Boolean, hushed: Boolean) {
        if (going) return hush(hushed)
        going = true
        quiet = hushed
        level = if (gently) SOFT else 1f
        raise()
        audio.requestAudioFocus(focus)
        if (!hushed) play()
        handler.postDelayed(::louder, LOUDER_MS)
    }

    fun hush(on: Boolean) {
        if (!going || quiet == on) return
        quiet = on
        if (on) silence() else play()
    }

    fun stop() {
        if (!going) return
        going = false
        handler.removeCallbacksAndMessages(null)
        silence()
        audio.abandonAudioFocusRequest(focus)
        volume?.let { set(it) }
        volume = null
    }

    private fun louder() {
        level = minOf(1f, level + SOFT)
        tracks.forEach { it.setVolume(loudness()) }
        handler.postDelayed(::louder, LOUDER_MS)
    }

    private fun loudness(): Float = if (onCall()) IN_CALL else level

    private fun onCall(): Boolean = audio.mode in CALLS

    private fun play() {
        val present = audio.getDevices(AudioManager.GET_DEVICES_OUTPUTS).toList()
        val used = Outlets(context).of(attributes).map { it.type }.toSet()
        val more = if (onCall()) emptySet() else Loud.unheard(used, present.map { it.type }.toSet())
        tracks = (listOf(null) + present.filter { it.type in more }.distinctBy { it.type }).mapNotNull { track(it) }
        tracks.forEach { it.play() }
        vibrate()
    }

    private fun silence() {
        tracks.forEach { track ->
            try {
                track.pause()
                track.flush()
            } catch (e: Exception) {
            }
            track.release()
        }
        tracks = emptyList()
        vibrator.cancel()
    }

    private fun track(device: AudioDeviceInfo?): AudioTrack? = try {
        val samples = ClockTone.samples()
        AudioTrack.Builder()
            .setAudioAttributes(attributes)
            .setAudioFormat(
                AudioFormat.Builder()
                    .setSampleRate(ClockTone.RATE)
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
                setVolume(loudness())
                device?.let { preferredDevice = it }
            }
    } catch (e: Exception) {
        null
    }

    private fun raise() {
        val now = audio.getStreamVolume(AudioManager.STREAM_ALARM)
        val least = Loud.aim(now, audio.getStreamMinVolume(AudioManager.STREAM_ALARM), audio.getStreamMaxVolume(AudioManager.STREAM_ALARM), null, LEAST)
        if (now >= least) return
        volume = now
        set(least)
    }

    private fun set(to: Int) {
        try {
            audio.setStreamVolume(AudioManager.STREAM_ALARM, to, 0)
        } catch (e: SecurityException) {
        }
    }

    private fun vibrate() {
        if (!vibrator.hasVibrator()) return
        val effect = VibrationEffect.createWaveform(BUZZ, 0)
        if (Build.VERSION.SDK_INT >= 33) {
            vibrator.vibrate(effect, VibrationAttributes.createForUsage(VibrationAttributes.USAGE_ALARM))
        } else {
            @Suppress("DEPRECATION")
            vibrator.vibrate(effect, attributes)
        }
    }

    companion object {
        private const val SOFT = 0.25f
        private const val LOUDER_MS = 4_000L
        private const val LEAST = 45
        private const val IN_CALL = 0.12f
        private val CALLS = setOf(AudioManager.MODE_RINGTONE, AudioManager.MODE_IN_CALL, AudioManager.MODE_IN_COMMUNICATION)
        private val BUZZ = longArrayOf(0, 350, 150, 350, 150, 350, 1_350)
    }
}
