package com.honestfamily.dashboard.voice

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtSession
import java.nio.FloatBuffer
import kotlin.math.sqrt

class VoicePrint(model: ByteArray) : VoiceMeter {
    private val session: OrtSession = OrtSession.SessionOptions().use {
        it.setIntraOpNumThreads(1)
        it.setInterOpNumThreads(1)
        it.addConfigEntry("session.intra_op.allow_spinning", "0")
        Onnx.environment.createSession(model, it)
    }

    override fun of(pcm: ShortArray, length: Int): FloatArray? {
        if (length < LEAST || (0 until length).all { pcm[it].toInt() == 0 }) return null
        val count = (length + MOST - 1) / MOST
        val size = length / count
        val total = FloatArray(SIZE)
        for (i in 0 until count) {
            val piece = unit(measure(pcm, i * size, size)) ?: return null
            for (k in total.indices) total[k] += piece[k]
        }
        return unit(total)
    }

    override fun close() = session.close()

    private fun measure(pcm: ShortArray, from: Int, size: Int): FloatArray {
        val sound = FloatBuffer.allocate(size)
        for (i in 0 until size) sound.put(i, pcm[from + i] / 32768f)
        OnnxTensor.createTensor(Onnx.environment, sound, longArrayOf(1, size.toLong())).use { input ->
            session.run(mapOf("pcm" to input)).use { result ->
                return FloatArray(SIZE).also { (result.get(0) as OnnxTensor).floatBuffer.get(it) }
            }
        }
    }

    companion object {
        const val SIZE = 192
        private const val LEAST = 2_048
        private const val MOST = 96_000

        fun alike(a: FloatArray, b: FloatArray): Float {
            val left = unit(a) ?: return 0f
            val right = unit(b) ?: return 0f
            var sum = 0f
            for (i in left.indices) sum += left[i] * right[i]
            return sum.coerceIn(-1f, 1f)
        }

        fun sum(vararg voices: FloatArray): FloatArray = FloatArray(SIZE) { at -> voices.fold(0f) { all, one -> all + one[at] } }

        fun unit(values: FloatArray): FloatArray? {
            var sum = 0.0
            for (v in values) sum += v.toDouble() * v
            val size = sqrt(sum).toFloat()
            return if (size.isFinite() && size > 0f) FloatArray(values.size) { values[it] / size } else null
        }
    }
}
