package com.honestfamily.finder

import android.app.NotificationManager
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

class Loudly(private val context: Context) {
    private val audio = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val notices = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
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
    private var track: AudioTrack? = null
    private var held = false
    private var gentle = true
    private var raised = 0

    fun start() {
        gentle = true
        held = false
        Before.keep(context, audio.getStreamVolume(AudioManager.STREAM_ALARM), notices.currentInterruptionFilter)
        openUp()
        raised = audio.getStreamMaxVolume(AudioManager.STREAM_ALARM)
        volume(raised)
        audio.requestAudioFocus(focus)
        track = sound()
        track?.play()
        vibrate()
        handler.postDelayed({
            gentle = false
            level()
        }, GENTLE_MS)
    }

    fun soften(on: Boolean) {
        held = on
        level()
    }

    fun touched(stream: Int, value: Int): Boolean = stream != AudioManager.STREAM_ALARM || value != raised

    fun stop() {
        handler.removeCallbacksAndMessages(null)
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
        audio.abandonAudioFocusRequest(focus)
        Before.back(context)
    }

    private fun level() {
        track?.setVolume(if (held) HELD else if (gentle) GENTLE else 1f)
    }

    private fun openUp() {
        if (!notices.isNotificationPolicyAccessGranted) return
        val filter = notices.currentInterruptionFilter
        val barred = filter == NotificationManager.INTERRUPTION_FILTER_NONE ||
            filter == NotificationManager.INTERRUPTION_FILTER_PRIORITY && !alarmsAllowed()
        if (barred) notices.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_ALARMS)
    }

    private fun alarmsAllowed(): Boolean =
        Build.VERSION.SDK_INT < 28 || notices.notificationPolicy.priorityCategories and NotificationManager.Policy.PRIORITY_CATEGORY_ALARMS != 0

    private fun volume(to: Int) {
        try {
            audio.setStreamVolume(AudioManager.STREAM_ALARM, to, 0)
        } catch (e: SecurityException) {
        }
    }

    private fun sound(): AudioTrack? = try {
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
                setVolume(GENTLE)
                speaker()?.let { preferredDevice = it }
            }
    } catch (e: Exception) {
        null
    }

    private fun speaker(): AudioDeviceInfo? =
        audio.getDevices(AudioManager.GET_DEVICES_OUTPUTS).firstOrNull { it.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER }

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

    private companion object {
        const val GENTLE_MS = 2_500L
        const val GENTLE = 0.25f
        const val HELD = 0.1f
        val BUZZ = longArrayOf(0, 500, 300)
    }
}
