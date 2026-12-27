package com.honestfamily.dashboard.wear.stretch

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.media.SoundPool
import android.os.Build
import android.os.SystemClock
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator

class StretchVoice(private val app: Context, private val store: StretchStore) {
    private val audio = app.getSystemService(AudioManager::class.java)
    private val vibrator = app.getSystemService(Vibrator::class.java)
    private val kind = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_MEDIA)
        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
        .build()
    private val focus = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
        .setAudioAttributes(kind)
        .setWillPauseWhenDucked(false)
        .setOnAudioFocusChangeListener { }
        .build()
    private val clips = HashMap<String, Int>()
    private val loaded = HashSet<Int>()

    private var pool: SoundPool? = null
    private var silence: AudioTrack? = null
    private var focused = false
    private var late: Pair<Int, Long>? = null

    fun open(names: Collection<String>) {
        if (!store.options.value.sound) return
        val pool = pool ?: SoundPool.Builder().setMaxStreams(2).setAudioAttributes(kind).build().also { made ->
            made.setOnLoadCompleteListener { from, id, status ->
                if (status == 0) loaded += id
                late?.takeIf { it.first == id }?.let { (_, at) ->
                    late = null
                    if (SystemClock.elapsedRealtime() - at < LATE_MS) from.play(id, 1f, 1f, 1, 0, 1f)
                }
            }
            pool = made
        }
        names.filter { it !in clips }.forEach { name ->
            try {
                app.assets.openFd("stretch/$name.ogg").use { clips[name] = pool.load(it, 1) }
            } catch (e: Exception) {
            }
        }
        hum()
    }

    fun say(name: String?) {
        if (name == null || !store.options.value.sound) return
        open(listOf(name))
        val id = clips[name] ?: return
        if (!focused) focused = audio.requestAudioFocus(focus) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
        if (id in loaded) pool?.play(id, 1f, 1f, 1, 0, 1f) else late = id to SystemClock.elapsedRealtime()
    }

    fun letGo() {
        if (!focused) return
        audio.abandonAudioFocusRequest(focus)
        focused = false
    }

    fun close() {
        letGo()
        try {
            pool?.release()
            silence?.release()
        } catch (e: Exception) {
        }
        pool = null
        silence = null
        late = null
        clips.clear()
        loaded.clear()
    }

    fun change() = buzz(VibrationEffect.createWaveform(longArrayOf(0, 170, 90, 230), intArrayOf(0, 255, 0, 255), -1))

    fun turn() = buzz(VibrationEffect.createOneShot(80, 210))

    fun end() = buzz(VibrationEffect.createWaveform(longArrayOf(0, 320, 110, 320, 110, 620), intArrayOf(0, 255, 0, 255, 0, 255), -1))

    fun touch() = buzz(VibrationEffect.createOneShot(28, 150))

    fun muted(): Boolean = audio.getStreamVolume(AudioManager.STREAM_MUSIC) == 0

    private fun hum() {
        if (silence != null) return
        silence = try {
            AudioTrack.Builder()
                .setAudioAttributes(kind)
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(RATE)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build(),
                )
                .setBufferSizeInBytes(RATE)
                .setTransferMode(AudioTrack.MODE_STATIC)
                .build()
                .also {
                    it.write(ShortArray(RATE / 2), 0, RATE / 2)
                    it.setLoopPoints(0, RATE / 2, -1)
                    it.play()
                }
        } catch (e: Exception) {
            null
        }
    }

    private fun buzz(effect: VibrationEffect) {
        if (!store.options.value.vibration || !vibrator.hasVibrator()) return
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

    private companion object {
        const val RATE = 48000
        const val LATE_MS = 1_500L
    }
}
