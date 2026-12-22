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

class Ear(private val hear: (ShortArray, Int) -> Unit) {
    @Volatile private var thread: Thread? = null
    @Volatile private var device: AudioDeviceInfo? = null
    @Volatile private var turn = 0

    @Volatile
    var working = false
        private set

    @Volatile
    var silenced = false
        private set

    val open: Boolean get() = thread != null

    @Synchronized
    fun open(from: AudioDeviceInfo?) {
        if (thread != null && device?.id == from?.id) return
        device = from
        turn++
        if (thread == null) {
            thread = Thread({ run() }, "voice-ear").apply { start() }
        }
    }

    fun awaitWorking(limitMs: Long) {
        val until = SystemClock.uptimeMillis() + limitMs
        while (thread != null && !working && SystemClock.uptimeMillis() < until) SystemClock.sleep(20)
    }

    @Synchronized
    fun close(): Boolean {
        val before = thread
        thread = null
        turn++
        working = false
        if (before == null || before === Thread.currentThread()) return before == null
        before.join(1_000)
        return !before.isAlive
    }

    private fun run() {
        Process.setThreadPriority(Process.THREAD_PRIORITY_URGENT_AUDIO)
        val block = ShortArray(BLOCK)
        val me = Thread.currentThread()
        while (thread === me) {
            val mine = turn
            val began = SystemClock.uptimeMillis()
            val record = start()
            android.util.Log.d("HonestTrace", "mic open ${record != null} in ${SystemClock.uptimeMillis() - began} ms")
            if (record == null) {
                working = false
                pause(me)
                continue
            }
            working = true
            var blocks = 0
            while (thread === me && turn == mine) {
                val count = fill(record, block, me, mine)
                if (count <= 0) break
                if (blocks++ % CHECK_EVERY == 0) silenced = isSilenced(record)
                try {
                    hear(block, count)
                } catch (e: Exception) {
                    Log.w(TAG, "voice sound", e)
                }
            }
            working = false
            try {
                record.stop()
            } catch (e: IllegalStateException) {
            }
            record.release()
            if (turn == mine) pause(me)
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
                android.util.Log.d("HonestTrace", "mic stalled")
                return 0
            }
            if (filled < BLOCK) SystemClock.sleep(maxOf(LEAST_NAP_MS, (BLOCK - filled) / 2L * 1_000 / RATE))
        }
        return filled
    }

    private fun pause(me: Thread) {
        val until = SystemClock.uptimeMillis() + RETRY_MS
        val mine = turn
        while (thread === me && turn == mine && SystemClock.uptimeMillis() < until) SystemClock.sleep(100)
    }

    @SuppressLint("MissingPermission")
    private fun start(): AudioRecord? {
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
            val record = builder.build()
            device?.let { record.setPreferredDevice(it) }
            record.startRecording()
            if (record.recordingState == AudioRecord.RECORDSTATE_RECORDING) {
                record
            } else {
                record.release()
                null
            }
        } catch (e: Exception) {
            null
        }
    }

    private fun isSilenced(record: AudioRecord): Boolean =
        Build.VERSION.SDK_INT >= 29 && record.activeRecordingConfiguration?.isClientSilenced == true

    companion object {
        const val RATE = 16_000
        const val BLOCK = 1_280
        private const val TAG = "HonestVoice"
        private const val CHECK_EVERY = 12
        private const val RETRY_MS = 2_000L
        private const val STALL_MS = 4_000L
        private const val LEAST_NAP_MS = 10L
    }
}
