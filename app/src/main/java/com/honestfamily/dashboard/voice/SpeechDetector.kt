package com.honestfamily.dashboard.voice

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtSession
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.nio.LongBuffer

class SpeechDetector(model: ByteArray) : AutoCloseable {
    private val environment = Onnx.environment
    private val session: OrtSession = OrtSession.SessionOptions().use {
        it.setIntraOpNumThreads(1)
        it.setInterOpNumThreads(1)
        it.addConfigEntry("session.intra_op.allow_spinning", "0")
        environment.createSession(model, it)
    }
    private val soundBuffer = floats(CONTEXT + FRAME)
    private val memoryBuffer = floats(MEMORY)
    private val sound = OnnxTensor.createTensor(environment, soundBuffer, longArrayOf(1, (CONTEXT + FRAME).toLong()))
    private val memory = OnnxTensor.createTensor(environment, memoryBuffer, longArrayOf(2, 1, 128))
    private val rate = OnnxTensor.createTensor(environment, LongBuffer.wrap(longArrayOf(16000)), longArrayOf())
    private val feed = mapOf("input" to sound, "state" to memory, "sr" to rate)
    private val samples = FloatArray(CONTEXT + FRAME)
    private val kept = FloatArray(MEMORY)
    private var filled = CONTEXT
    private var gain = 1f / WHOLE

    fun accept(pcm: ShortArray, length: Int, onFrame: (Float) -> Unit) = accept(pcm, 0, length, onFrame)

    fun accept(pcm: ShortArray, from: Int, length: Int, onFrame: (Float) -> Unit) {
        var at = from
        val end = from + length
        while (at < end) {
            val take = minOf(end - at, samples.size - filled)
            for (i in 0 until take) samples[filled + i] = (pcm[at + i] * gain).coerceIn(-1f, 1f)
            filled += take
            at += take
            if (filled == samples.size) {
                onFrame(step())
                System.arraycopy(samples, FRAME, samples, 0, CONTEXT)
                filled = CONTEXT
            }
        }
    }

    fun reset(louder: Float = 1f) {
        gain = louder / WHOLE
        samples.fill(0f)
        kept.fill(0f)
        filled = CONTEXT
    }

    override fun close() {
        sound.close()
        memory.close()
        rate.close()
        session.close()
    }

    private fun step(): Float {
        fill(soundBuffer, samples)
        fill(memoryBuffer, kept)
        session.run(feed).use {
            (it.get(1) as OnnxTensor).floatBuffer.get(kept)
            return (it.get(0) as OnnxTensor).floatBuffer.get(0)
        }
    }

    private fun fill(buffer: FloatBuffer, values: FloatArray) {
        buffer.clear()
        buffer.put(values)
        buffer.rewind()
    }

    private fun floats(size: Int): FloatBuffer =
        ByteBuffer.allocateDirect(size * 4).order(ByteOrder.nativeOrder()).asFloatBuffer()

    companion object {
        const val FRAME = 512
        const val FRAME_MS = 32L
        private const val CONTEXT = 64
        private const val MEMORY = 2 * 128
        private const val WHOLE = 32_768f
        private const val CLEAR = 150.0
        private const val MOST = 12.0

        fun louder(call: Double): Float = if (call <= 0) 1f else (CLEAR / call).coerceIn(1.0, MOST).toFloat()
    }
}
