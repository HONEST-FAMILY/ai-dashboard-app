package com.honestfamily.dashboard.voice

import android.annotation.SuppressLint
import android.media.AudioDeviceInfo
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Build
import android.os.Process
import android.os.SystemClock
import android.util.Log

class Ear(
    private val name: String,
    private val broken: ((LineFault) -> Unit)?,
    private val hear: (ShortArray, Int) -> Unit,
) : MicLine {
    @Volatile private var thread: Thread? = null
    @Volatile private var device: AudioDeviceInfo? = null
    @Volatile private var turn = 0
    private val pulse = LinePulse()
    private val pace = LinePace()
    @Volatile private var aliveAt = 0L
    private var tries = 0

    @Volatile
    override var refused = false
        private set

    @Volatile
    override var startedAt = 0L
        private set

    @Volatile
    override var blockAt = 0L
        private set

    @Volatile
    override var soundAt = 0L
        private set

    @Volatile
    override var sounds = 0
        private set

    @Volatile
    override var route = Route.UNKNOWN
        private set

    @Volatile
    var silenced = false
        private set

    @Volatile
    var sessions = emptySet<Int>()
        private set

    @Volatile
    var blocks = 0L
        private set

    @Volatile
    var hollow = 0L
        private set

    @Volatile
    var revived = 0L
        private set

    @Volatile
    var loudness = 0.0
        private set

    val open: Boolean get() = thread != null

    @Synchronized
    fun open(from: AudioDeviceInfo?) {
        if (thread?.isAlive == true && device?.id == from?.id) return
        device = from
        forget()
        turn++
        if (thread?.isAlive != true) {
            thread = Thread({ run() }, name).apply { start() }
        }
    }

    @Synchronized
    fun close(): Boolean {
        val before = thread
        thread = null
        turn++
        silenced = false
        if (before == null || before === Thread.currentThread()) return before == null
        before.join(1_000)
        return !before.isAlive
    }

    fun mute(now: Long): Boolean = open && !silenced && now - aliveAt > MUTE_MS

    private fun forget() {
        aliveAt = SystemClock.elapsedRealtime()
        refused = false
        startedAt = 0
        blockAt = 0
        soundAt = 0
        sounds = 0
        route = Route.UNKNOWN
        silenced = false
    }

    private fun run() {
        Process.setThreadPriority(Process.THREAD_PRIORITY_URGENT_AUDIO)
        val block = ShortArray(BLOCK)
        val me = Thread.currentThread()
        while (thread === me) {
            val mine = turn
            val record = start()
            if (record == null) {
                refused = true
                rest(me, mine)
                continue
            }
            refused = false
            startedAt = SystemClock.elapsedRealtime()
            pulse.opened(startedAt)
            pace.opened(startedAt, record.bufferSizeInFrames * 1_000L / RATE)
            var count = 0
            while (thread === me && turn == mine) {
                val length = fill(record, block, me, mine)
                if (length <= 0) break
                look(record, count++)
                note(block, length)
                try {
                    hear(block, length)
                } catch (e: Exception) {
                    Log.w(TAG, "voice sound", e)
                }
                val fault = fault(length)
                if (broken != null && fault != null) {
                    revived++
                    broken.invoke(fault)
                    break
                }
            }
            try {
                record.stop()
            } catch (e: IllegalStateException) {
            }
            record.release()
            if (turn == mine && thread === me) rest(me, mine)
        }
    }

    private fun fault(length: Int): LineFault? {
        val pace = pace.fault(length * 1_000L / RATE, blockAt)
        return if (pulse.gone(loudness > 0.0 || silenced, blockAt)) LineFault.SILENT else pace
    }

    private fun look(record: AudioRecord, count: Int) {
        if (count == WORKING) tries = 0
        if (count % (if (count < SETTLED) LOOK_EARLY else LOOK_LATER) != 0) return
        silenced = isSilenced(record)
        route = when (record.routedDevice?.type) {
            null -> Route.UNKNOWN
            AudioDeviceInfo.TYPE_BLUETOOTH_SCO, AudioDeviceInfo.TYPE_BLE_HEADSET -> Route.EARPHONE
            else -> Route.PHONE
        }
    }

    private fun note(block: ShortArray, length: Int) {
        val now = SystemClock.elapsedRealtime()
        loudness = WakeWatcher.loudnessOf(block, length)
        blockAt = now
        if (loudness > 0.0 || silenced) aliveAt = now
        blocks++
        if (loudness > 0.0) {
            soundAt = now
            sounds++
        } else {
            hollow++
        }
    }

    private fun fill(record: AudioRecord, block: ShortArray, me: Thread, mine: Int): Int {
        var filled = 0
        var last = SystemClock.uptimeMillis()
        while (filled < BLOCK) {
            if (thread !== me || turn != mine) return 0
            val count = record.read(block, filled, BLOCK - filled, AudioRecord.READ_NON_BLOCKING)
            if (count < 0) return count
            val now = SystemClock.uptimeMillis()
            if (count > 0) {
                filled += count
                last = now
            } else if (now - last > STALL_MS) {
                return 0
            }
            if (filled < BLOCK) SystemClock.sleep(maxOf(LEAST_NAP_MS, (BLOCK - filled) / 2L * 1_000 / RATE))
        }
        return filled
    }

    private fun rest(me: Thread, mine: Int) {
        val until = SystemClock.uptimeMillis() + RESTS_MS[minOf(tries++, RESTS_MS.size - 1)]
        while (thread === me && turn == mine && SystemClock.uptimeMillis() < until) SystemClock.sleep(50)
    }

    @SuppressLint("MissingPermission")
    private fun start(): AudioRecord? {
        var record: AudioRecord? = null
        return try {
            val smallest = AudioRecord.getMinBufferSize(RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
            val builder = AudioRecord.Builder()
                .setAudioSource(MediaRecorder.AudioSource.VOICE_RECOGNITION)
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setSampleRate(RATE)
                        .setChannelMask(AudioFormat.CHANNEL_IN_MONO)
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .build()
                )
                .setBufferSizeInBytes(maxOf(smallest, RATE * 2 * 2))
            if (Build.VERSION.SDK_INT >= 30) builder.setPrivacySensitive(false)
            record = builder.build()
            sessions = sessions.toList().takeLast(OWN_SESSIONS - 1).toSet() + record.audioSessionId
            device?.let { record.setPreferredDevice(it) }
            record.startRecording()
            if (record.recordingState == AudioRecord.RECORDSTATE_RECORDING) {
                record
            } else {
                record.release()
                null
            }
        } catch (e: Exception) {
            record?.release()
            null
        }
    }

    private fun isSilenced(record: AudioRecord): Boolean =
        Build.VERSION.SDK_INT >= 29 && record.activeRecordingConfiguration?.isClientSilenced == true

    companion object {
        const val RATE = 16_000
        const val BLOCK = 1_280
        const val BLOCK_MS = 80L
        private const val TAG = "HonestVoice"
        private const val WORKING = 12
        private const val SETTLED = 40
        private const val LOOK_EARLY = 3
        private const val LOOK_LATER = 12
        private const val OWN_SESSIONS = 4
        private const val STALL_MS = 1_500L
        private const val LEAST_NAP_MS = 10L
        private const val MUTE_MS = 20_000L
        private val RESTS_MS = longArrayOf(150, 400, 1_000, 2_000)
    }
}
