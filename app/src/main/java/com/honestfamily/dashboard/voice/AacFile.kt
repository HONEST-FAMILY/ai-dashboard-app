package com.honestfamily.dashboard.voice

import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import java.io.File
import java.io.OutputStream

class AacFile(file: File, private val made: ((ByteArray) -> Unit)? = null) {
    private val out: OutputStream = file.outputStream().buffered()
    private val codec: MediaCodec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC)
    private val info = MediaCodec.BufferInfo()
    private var samples = 0L

    init {
        val format = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, Ear.RATE, 1).apply {
            setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
            setInteger(MediaFormat.KEY_BIT_RATE, BIT_RATE)
            setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, INPUT_BYTES)
        }
        codec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
        codec.start()
    }

    fun write(pcm: ShortArray, length: Int) {
        var at = 0
        while (at < length) {
            val index = codec.dequeueInputBuffer(WAIT_US)
            if (index >= 0) {
                val buffer = codec.getInputBuffer(index) ?: continue
                buffer.clear()
                val count = minOf(length - at, buffer.remaining() / 2)
                for (i in 0 until count) {
                    val v = pcm[at + i].toInt()
                    buffer.put((v and 0xFF).toByte())
                    buffer.put((v shr 8).toByte())
                }
                codec.queueInputBuffer(index, 0, count * 2, samples * 1_000_000L / Ear.RATE, 0)
                samples += count
                at += count
            }
            drain(false)
        }
    }

    fun flush() = drain(false)

    fun close() {
        try {
            var index = codec.dequeueInputBuffer(WAIT_US)
            var tries = 0
            while (index < 0 && tries++ < 50) {
                drain(false)
                index = codec.dequeueInputBuffer(WAIT_US)
            }
            if (index >= 0) {
                codec.queueInputBuffer(index, 0, 0, samples * 1_000_000L / Ear.RATE, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                drain(true)
            }
        } finally {
            codec.release()
            out.close()
        }
    }

    private fun drain(toEnd: Boolean) {
        var empty = 0
        while (true) {
            val index = codec.dequeueOutputBuffer(info, if (toEnd) WAIT_US else 0)
            if (index < 0) {
                if (index == MediaCodec.INFO_TRY_AGAIN_LATER && (!toEnd || empty++ > 50)) return
                continue
            }
            if (info.size > 0 && info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG == 0) {
                val head = header(info.size)
                val bytes = head.copyOf(head.size + info.size)
                codec.getOutputBuffer(index)?.apply {
                    position(info.offset)
                    get(bytes, head.size, info.size)
                }
                out.write(bytes)
                made?.invoke(bytes)
            }
            codec.releaseOutputBuffer(index, false)
            if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) return
        }
    }

    companion object {
        private const val BIT_RATE = 32_000
        private const val INPUT_BYTES = 8_192
        private const val WAIT_US = 10_000L
        private const val RATE_INDEX = 8

        fun header(size: Int): ByteArray {
            val length = size + 7
            return byteArrayOf(
                0xFF.toByte(),
                0xF1.toByte(),
                ((1 shl 6) or (RATE_INDEX shl 2)).toByte(),
                ((1 shl 6) or (length shr 11)).toByte(),
                (length shr 3).toByte(),
                (((length and 7) shl 5) or 0x1F).toByte(),
                0xFC.toByte(),
            )
        }
    }
}
