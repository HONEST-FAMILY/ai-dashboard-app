package com.honestfamily.finder.ear

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtSession
import java.nio.FloatBuffer

class SoundModel(model: ByteArray) : AutoCloseable {
    class Look(val chances: FloatArray, val calls: FloatArray) {
        val steps: Int get() = chances.size / KoreanSounds.COUNT
    }

    private val mel = SpeechMel()
    private val session: OrtSession = OrtSession.SessionOptions().use {
        it.setIntraOpNumThreads(1)
        it.setInterOpNumThreads(1)
        it.addConfigEntry("session.intra_op.allow_spinning", "0")
        it.setCPUArenaAllocator(false)
        it.setMemoryPatternOptimization(false)
        Onnx.environment.createSession(model, it)
    }

    fun look(sound: ShortArray): Look {
        val shape = longArrayOf(1, SpeechMel.frames(sound.size).toLong(), SpeechMel.BANDS.toLong())
        return OnnxTensor.createTensor(Onnx.environment, FloatBuffer.wrap(mel.of(sound)), shape).use { input ->
            session.run(mapOf(INPUT to input)).use { result ->
                val chances = values(result.get(0) as OnnxTensor)
                Look(chances, if (result.size() > 1) values(result.get(1) as OnnxTensor) else FloatArray(chances.size / KoreanSounds.COUNT))
            }
        }
    }

    override fun close() = session.close()

    private fun values(tensor: OnnxTensor): FloatArray = tensor.floatBuffer.let { all -> FloatArray(all.remaining()).also { all.get(it) } }

    companion object {
        const val STEP = 320
        private const val INPUT = "mel"
    }
}
