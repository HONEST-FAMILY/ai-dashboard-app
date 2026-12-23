package com.honestfamily.dashboard.voice

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtSession
import java.nio.FloatBuffer
import kotlin.math.sqrt

class VoicePrint(model: ByteArray) {
    private val session: OrtSession = OrtSession.SessionOptions().use {
        it.setIntraOpNumThreads(1)
        it.setInterOpNumThreads(1)
        it.addConfigEntry("session.intra_op.allow_spinning", "0")
        Onnx.environment.createSession(model, it)
    }

    fun of(pcm: ShortArray, length: Int = pcm.size): FloatArray? {
        if (length < LEAST) return null
        val sound = FloatArray(length) { pcm[it] / 32768f }
        OnnxTensor.createTensor(Onnx.environment, FloatBuffer.wrap(sound), longArrayOf(1, length.toLong())).use { input ->
            session.run(mapOf(session.inputNames.first() to input)).use { result ->
                val buffer = (result.get(0) as OnnxTensor).floatBuffer
                return FloatArray(buffer.remaining()).also { buffer.get(it) }
            }
        }
    }

    fun close() = session.close()

    companion object {
        private const val LEAST = 1_600

        fun alike(a: FloatArray, b: FloatArray): Float {
            var dot = 0.0
            var left = 0.0
            var right = 0.0
            for (i in a.indices) {
                dot += a[i] * b[i]
                left += a[i] * a[i]
                right += b[i] * b[i]
            }
            return (dot / sqrt(left * right).coerceAtLeast(1e-9)).toFloat()
        }
    }
}
