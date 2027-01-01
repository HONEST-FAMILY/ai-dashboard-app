package com.honestfamily.finder

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Process
import android.os.SystemClock

class Mic(private val opened: () -> Unit, private val hear: (ShortArray, Int) -> Unit) {
    @Volatile private var thread: Thread? = null

    val open: Boolean get() = thread != null

    fun open() {
        if (open) return
        thread = Thread(::run, "finder-mic").apply { start() }
    }

    fun close() {
        thread = null
    }

    private fun run() {
        Process.setThreadPriority(Process.THREAD_PRIORITY_AUDIO)
        val me = Thread.currentThread()
        val block = ShortArray(BLOCK)
        while (thread === me) {
            val record = start()
            if (record != null) {
                opened()
                while (thread === me) {
                    val count = record.read(block, 0, block.size)
                    if (count <= 0) break
                    if (thread === me) hear(block, count)
                }
                try {
                    record.stop()
                } catch (e: IllegalStateException) {
                }
                record.release()
            }
            if (thread === me) SystemClock.sleep(AGAIN_MS)
        }
    }

    @SuppressLint("MissingPermission")
    private fun start(): AudioRecord? {
        var record: AudioRecord? = null
        return try {
            val least = AudioRecord.getMinBufferSize(RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
            record = AudioRecord.Builder()
                .setAudioSource(MediaRecorder.AudioSource.VOICE_RECOGNITION)
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setSampleRate(RATE)
                        .setChannelMask(AudioFormat.CHANNEL_IN_MONO)
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .build()
                )
                .setBufferSizeInBytes(maxOf(least, RATE * 4))
                .build()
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

    private companion object {
        const val RATE = 16_000
        const val BLOCK = 2_560
        const val AGAIN_MS = 3_000L
    }
}
