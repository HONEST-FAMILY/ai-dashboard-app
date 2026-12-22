package com.honestfamily.dashboard.voice

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioFocusRequest
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.os.SystemClock
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import java.util.Locale
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

class Speaker(private val context: Context) {
    private val audio = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val clips = HashMap<String, Sound?>()
    private var focus: AudioFocusRequest? = null
    private var lastPlayedAt = 0L

    @Volatile private var stop = false
    @Volatile private var reader: TextToSpeech? = null
    @Volatile private var readerReady = false

    @Volatile
    var throughEarphoneMic = false

    fun take() {
        stop = false
        if (focus != null) return
        val request = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_EXCLUSIVE)
            .setAudioAttributes(attributes())
            .setOnAudioFocusChangeListener { }
            .build()
        if (audio.requestAudioFocus(request) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED) focus = request
    }

    fun give() {
        focus?.let { audio.abandonAudioFocusRequest(it) }
        focus = null
    }

    fun cut() {
        stop = true
    }

    fun close() {
        cut()
        give()
        reader?.shutdown()
        reader = null
        readerReady = false
    }

    fun warm() {
        clip(VoiceTalk.READY)
        if (reader == null) {
            reader = TextToSpeech(context) { status ->
                readerReady = status == TextToSpeech.SUCCESS &&
                    (reader?.setLanguage(Locale.KOREAN) ?: TextToSpeech.LANG_NOT_SUPPORTED) >= TextToSpeech.LANG_AVAILABLE
            }
        }
    }

    fun clip(name: String): Sound? = synchronized(clips) {
        clips.getOrPut(name) {
            try {
                context.assets.open("voice/replies/$name.wav").use { Sound.wav(it.readBytes()) }
            } catch (e: Exception) {
                null
            }
        }
    }

    fun play(name: String) {
        clip(name)?.let { play(it) }
    }

    fun play(sound: Sound) {
        if (stop || sound.samples.isEmpty()) return
        val lead = ShortArray((sound.rate * leadMs() / 1000).toInt())
        val total = lead.size + sound.samples.size
        val track = AudioTrack.Builder()
            .setAudioAttributes(attributes())
            .setAudioFormat(
                AudioFormat.Builder()
                    .setSampleRate(sound.rate)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .build()
            )
            .setTransferMode(AudioTrack.MODE_STATIC)
            .setBufferSizeInBytes(total * 2)
            .build()
        try {
            track.write(lead + sound.samples, 0, total)
            track.play()
            val limit = SystemClock.elapsedRealtime() + total * 1000L / sound.rate + 1_500
            while (!stop && track.playbackHeadPosition < total && SystemClock.elapsedRealtime() < limit) {
                SystemClock.sleep(20)
            }
            if (!stop) SystemClock.sleep(TAIL_MS)
        } finally {
            lastPlayedAt = SystemClock.elapsedRealtime()
            track.release()
        }
    }

    fun readAloud(text: String) {
        val tts = reader ?: return
        if (stop || !readerReady) return
        val done = CountDownLatch(1)
        tts.setAudioAttributes(attributes())
        tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(id: String?) = Unit
            override fun onDone(id: String?) = done.countDown()

            @Deprecated("Deprecated in Java")
            override fun onError(id: String?) = done.countDown()
            override fun onStop(id: String?, interrupted: Boolean) = done.countDown()
        })
        if (tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, "voice-order") != TextToSpeech.SUCCESS) return
        val until = SystemClock.elapsedRealtime() + READ_MAX_MS
        while (!stop && SystemClock.elapsedRealtime() < until && !done.await(50, TimeUnit.MILLISECONDS)) Unit
        if (stop) tts.stop()
        lastPlayedAt = SystemClock.elapsedRealtime()
    }

    private fun leadMs(): Long {
        if (throughEarphoneMic) return 120
        val awake = SystemClock.elapsedRealtime() - lastPlayedAt < STILL_AWAKE_MS
        return if (awake || !wireless()) 30 else WAKE_EARPHONE_MS
    }

    private fun wireless(): Boolean = audio.getDevices(AudioManager.GET_DEVICES_OUTPUTS).any {
        it.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP || it.type == AudioDeviceInfo.TYPE_BLE_HEADSET
    }

    private fun attributes(): AudioAttributes = AudioAttributes.Builder()
        .setUsage(usage())
        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
        .build()

    private fun usage(): Int = when {
        throughEarphoneMic -> AudioAttributes.USAGE_VOICE_COMMUNICATION
        loudness(ASSISTANT) < QUIET && loudness(AudioManager.STREAM_MUSIC) > loudness(ASSISTANT) -> AudioAttributes.USAGE_MEDIA
        else -> AudioAttributes.USAGE_ASSISTANT
    }

    private fun loudness(stream: Int): Float = try {
        audio.getStreamVolume(stream).toFloat() / audio.getStreamMaxVolume(stream)
    } catch (e: Exception) {
        1f
    }

    companion object {
        private const val ASSISTANT = 11
        private const val QUIET = 0.25f
        private const val TAIL_MS = 120L
        private const val WAKE_EARPHONE_MS = 450L
        private const val STILL_AWAKE_MS = 1_500L
        private const val READ_MAX_MS = 20_000L
    }
}
