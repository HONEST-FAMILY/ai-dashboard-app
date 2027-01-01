package com.honestfamily.finder.ear

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtSession
import java.nio.FloatBuffer

class SoundModel(model: ByteArray) : AutoCloseable {
    private val mel = SpeechMel()
    private val session: OrtSession = OrtSession.SessionOptions().use {
        it.setIntraOpNumThreads(1)
        it.setInterOpNumThreads(1)
        it.addConfigEntry("session.intra_op.allow_spinning", "0")
        it.setCPUArenaAllocator(false)
        it.setMemoryPatternOptimization(false)
        Onnx.environment.createSession(model, it)
    }

    fun chances(sound: ShortArray): FloatArray {
        val shape = longArrayOf(1, SpeechMel.frames(sound.size).toLong(), SpeechMel.BANDS.toLong())
        return OnnxTensor.createTensor(Onnx.environment, FloatBuffer.wrap(mel.of(sound)), shape).use { input ->
            session.run(mapOf(INPUT to input)).use { result ->
                val values = (result.get(0) as OnnxTensor).floatBuffer
                FloatArray(values.remaining()).also { values.get(it) }
            }
        }
    }

    override fun close() = session.close()

    companion object {
        const val STEP = 320
        private const val INPUT = "mel"
    }
}
