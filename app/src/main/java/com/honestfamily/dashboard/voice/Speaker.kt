package com.honestfamily.dashboard.voice

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioFocusRequest
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTimestamp
import android.media.AudioTrack
import android.os.Build
import android.os.SystemClock
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.core.content.ContextCompat
import java.util.Locale
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.random.Random

class Speaker(private val context: Context) {
    enum class Heard { ALL, PART, NONE, CUT, LEAKED }

    private val audio = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val outlets = Outlets(context)
    private val clips = HashMap<String, Sound?>()
    private val cue: Sound by lazy { Sound.cue(RATE) }
    private val lining = Any()
    private val stamp = AudioTimestamp()
    @Volatile private var focus: AudioFocusRequest? = null
    private var line: AudioTrack? = null
    private var linedAt = 0L
    @Volatile private var lastPlayedAt = 0L

    @Volatile private var stop = false
    @Volatile private var noisy = false
    @Volatile private var reader: TextToSpeech? = null
    @Volatile private var readerReady = false

    @Volatile
    var throughEarphoneMic = false

    @Volatile
    var sounded: ((Long) -> Unit)? = null

    val focused: Boolean get() = focus != null

    private val unplugged = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            noisy = true
        }
    }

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

    fun stayAwake() = synchronized(lining) {
        if (line != null || stop || focus == null || throughEarphoneMic || !wireless()) return@synchronized
        val faint = ShortArray(RATE / 2) { Random.nextInt(-FAINT, FAINT + 1).toShort() }
        val track = try {
            track(RATE, AudioTrack.MODE_STATIC, faint.size * 2)
        } catch (e: Exception) {
            return@synchronized
        }
        track.write(faint, 0, faint.size)
        track.setLoopPoints(0, faint.size, -1)
        track.play()
        line = track
        linedAt = SystemClock.elapsedRealtime()
    }

    fun rest() = synchronized(lining) {
        val track = line ?: return@synchronized
        line = null
        lastPlayedAt = SystemClock.elapsedRealtime()
        track.release()
    }

    fun close() {
        cut()
        rest()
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

    fun wasAwake() {
        lastPlayedAt = SystemClock.elapsedRealtime()
    }

    fun play(name: String, hurry: () -> Boolean = { false }, over: () -> Boolean = { false }): Boolean =
        clip(name)?.let { play(it, over, hurry) } ?: false

    fun cue(hurry: () -> Boolean) {
        play(cue, hurry = hurry)
    }

    fun play(sound: Sound, over: () -> Boolean = { false }, hurry: () -> Boolean = { false }): Boolean {
        if (stop || sound.samples.isEmpty()) return false
        val lead = ShortArray((sound.rate * leadMs() / 1000).toInt())
        val total = lead.size + sound.samples.size
        val track = track(sound.rate, AudioTrack.MODE_STATIC, total * 2)
        try {
            track.write(lead + sound.samples, 0, total)
            track.play()
            val limit = SystemClock.elapsedRealtime() + total * 1000L / sound.rate + 1_500
            var told = false
            while (!stop && track.playbackHeadPosition < total && SystemClock.elapsedRealtime() < limit) {
                if (over()) return false
                told = told || heard(track, lead.size, sound.rate)
                SystemClock.sleep(20)
            }
            val still = SystemClock.elapsedRealtime() + TAIL_MS
            while (!stop && !hurry() && SystemClock.elapsedRealtime() < still) SystemClock.sleep(10)
            return !stop
        } finally {
            lastPlayedAt = SystemClock.elapsedRealtime()
            track.release()
        }
    }

    fun play(feed: SpeechFeed, waitMs: Long, secret: Boolean): Heard {
        if (stop) return Heard.CUT
        val until = SystemClock.elapsedRealtime() + waitMs
        while (!stop && !feed.ready(FIRST_PIECE_MS) && SystemClock.elapsedRealtime() < until) feed.await(FIRST_PIECE_MS, 50)
        if (stop) return Heard.CUT
        if (feed.total == 0) return Heard.NONE
        if (secret) noisy = false
        val smallest = AudioTrack.getMinBufferSize(RATE, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT)
        val track = track(RATE, AudioTrack.MODE_STREAM, maxOf(smallest, RATE * 2 * BUFFER_MS / 1_000))
        if (secret) ContextCompat.registerReceiver(context, unplugged, NOISY, ContextCompat.RECEIVER_NOT_EXPORTED)
        try {
            if (Build.VERSION.SDK_INT >= 31) track.setStartThresholdInFrames(RATE * START_MS / 1_000)
            track.play()
            var sent = 0
            val lead = ShortArray((RATE * maxOf(leadMs(), if (secret) SECRET_LEAD_MS else 0L) / 1_000).toInt())
            val part = ShortArray(RATE * PART_MS / 1_000)
            var from = lead
            var count = lead.size
            var fedAt = SystemClock.elapsedRealtime()
            var told = false
            while (true) {
                var at = 0
                while (at < count) {
                    if (stop) return Heard.CUT
                    told = told || heard(track, lead.size, RATE)
                    if (secret && leaking(track)) return Heard.LEAKED
                    val done = track.write(from, at, count - at, AudioTrack.WRITE_NON_BLOCKING)
                    if (done < 0) return Heard.PART
                    at += done
                    if (at < count) SystemClock.sleep(10)
                }
                sent += count
                from = part
                count = feed.take(part)
                if (count > 0) {
                    fedAt = SystemClock.elapsedRealtime()
                    continue
                }
                if (feed.ended) break
                if (SystemClock.elapsedRealtime() - fedAt > STARVED_MS) return Heard.PART
                feed.await(PART_MS.toLong(), 50)
            }
            track.write(ShortArray(RATE * START_MS / 1_000), 0, RATE * START_MS / 1_000, AudioTrack.WRITE_BLOCKING)
            val limit = SystemClock.elapsedRealtime() + BUFFER_MS + 1_500
            while (track.playbackHeadPosition < sent && SystemClock.elapsedRealtime() < limit) {
                if (stop) return Heard.CUT
                told = told || heard(track, lead.size, RATE)
                if (secret && leaking(track)) return Heard.LEAKED
                SystemClock.sleep(20)
            }
            SystemClock.sleep(TAIL_MS)
            return if (stop) Heard.CUT else if (feed.whole) Heard.ALL else Heard.PART
        } finally {
            if (secret) context.unregisterReceiver(unplugged)
            lastPlayedAt = SystemClock.elapsedRealtime()
            track.pause()
            track.flush()
            track.release()
        }
    }

    fun readAloud(text: String, secret: Boolean = false): Heard {
        val tts = reader ?: return Heard.NONE
        if (stop) return Heard.CUT
        if (!readerReady) return Heard.NONE
        val done = CountDownLatch(1)
        var whole = false
        tts.setAudioAttributes(attributes())
        tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(id: String?) {
                sounded?.invoke(SystemClock.elapsedRealtime())
            }

            override fun onDone(id: String?) {
                whole = true
                done.countDown()
            }

            @Deprecated("Deprecated in Java")
            override fun onError(id: String?) = done.countDown()
            override fun onStop(id: String?, interrupted: Boolean) = done.countDown()
        })
        if (tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, "voice-answer") != TextToSpeech.SUCCESS) return Heard.NONE
        val until = SystemClock.elapsedRealtime() + READ_MAX_MS
        var leaked = false
        while (!stop && !leaked && SystemClock.elapsedRealtime() < until && !done.await(50, TimeUnit.MILLISECONDS)) {
            leaked = secret && !onlyMine()
        }
        if (!whole) tts.stop()
        lastPlayedAt = SystemClock.elapsedRealtime()
        return when {
            stop -> Heard.CUT
            leaked -> Heard.LEAKED
            whole -> Heard.ALL
            else -> Heard.PART
        }
    }

    fun onlyMine(): Boolean = outlets.onlyMine(attributes())

    fun outlet(): String = when (val type = outlets.of(attributes()).firstOrNull()?.type) {
        null -> "unknown"
        AudioDeviceInfo.TYPE_BUILTIN_SPEAKER, AudioDeviceInfo.TYPE_BUILTIN_SPEAKER_SAFE -> "speaker"
        AudioDeviceInfo.TYPE_BUILTIN_EARPIECE -> "earpiece"
        AudioDeviceInfo.TYPE_BLUETOOTH_A2DP -> "a2dp"
        AudioDeviceInfo.TYPE_BLUETOOTH_SCO -> "sco"
        AudioDeviceInfo.TYPE_BLE_HEADSET -> "ble"
        AudioDeviceInfo.TYPE_WIRED_HEADPHONES, AudioDeviceInfo.TYPE_WIRED_HEADSET, AudioDeviceInfo.TYPE_USB_HEADSET -> "wired"
        else -> "type_$type"
    }

    fun volume(): Int = (100 * outlets.volume(if (usage() == AudioAttributes.USAGE_ASSISTANT) ASSISTANT else stream())).toInt()

    private fun stream(): Int = if (throughEarphoneMic) AudioManager.STREAM_VOICE_CALL else AudioManager.STREAM_MUSIC

    private fun leaking(track: AudioTrack): Boolean = noisy || track.routedDevice?.let { !outlets.onEar(it) } ?: false

    private fun track(rate: Int, mode: Int, bytes: Int): AudioTrack = AudioTrack.Builder()
        .setAudioAttributes(attributes())
        .setAudioFormat(
            AudioFormat.Builder()
                .setSampleRate(rate)
                .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                .build()
        )
        .setTransferMode(mode)
        .setBufferSizeInBytes(bytes)
        .build()

    private fun heard(track: AudioTrack, lead: Int, rate: Int): Boolean {
        val tell = sounded ?: return true
        if (track.playbackHeadPosition <= lead) return false
        val now = SystemClock.elapsedRealtime()
        val at = if (track.getTimestamp(stamp)) {
            now - (System.nanoTime() - stamp.nanoTime) / 1_000_000 + (lead - stamp.framePosition) * 1_000 / rate
        } else {
            now
        }
        tell(if (at in now - NEAR_MS..now + NEAR_MS) at else now)
        return true
    }

    private fun leadMs(): Long {
        if (throughEarphoneMic) return 120
        val now = SystemClock.elapsedRealtime()
        if (now - lastPlayedAt < STILL_AWAKE_MS || !wireless()) return AWAKE_LEAD_MS
        val lined = synchronized(lining) { if (line == null) 0 else now - linedAt }
        return maxOf(AWAKE_LEAD_MS, WAKE_EARPHONE_MS - lined)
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
        outlets.volume(ASSISTANT) < QUIET && outlets.volume(AudioManager.STREAM_MUSIC) > outlets.volume(ASSISTANT) -> AudioAttributes.USAGE_MEDIA
        else -> AudioAttributes.USAGE_ASSISTANT
    }

    companion object {
        const val RATE = 24_000
        private const val ASSISTANT = 11
        private const val QUIET = 0.25f
        private const val TAIL_MS = 120L
        private const val WAKE_EARPHONE_MS = 450L
        private const val AWAKE_LEAD_MS = 30L
        private const val NEAR_MS = 2_000L
        private const val FAINT = 2
        private const val SECRET_LEAD_MS = 400L
        private const val STILL_AWAKE_MS = 1_500L
        private const val READ_MAX_MS = 40_000L
        private const val FIRST_PIECE_MS = 180L
        private const val PART_MS = 40
        private const val START_MS = 100
        private const val BUFFER_MS = 400
        private const val STARVED_MS = 6_000L
        private val NOISY = IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY)
    }
}
