package com.honestfamily.dashboard.voice

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtSession
import java.nio.FloatBuffer

class WakeReading(val phrase: Float, val call: Float, val from: Float, val to: Float)

interface WakeReader : AutoCloseable {
    fun read(sound: ShortArray): WakeReading
    override fun close() = Unit
}

class WakeCheck(model: ByteArray) : WakeReader {
    private val session: OrtSession = OrtSession.SessionOptions().use {
        it.setIntraOpNumThreads(1)
        it.setInterOpNumThreads(1)
        it.addConfigEntry("session.intra_op.allow_spinning", "0")
        Onnx.environment.createSession(model, it)
    }
    private val config = WakeConfig(melBins = BANDS, melHighHz = HIGH_HZ)
    private val front = MelFrontEnd(config)

    override fun read(sound: ShortArray): WakeReading {
        val samples = FloatArray(LENGTH)
        val take = minOf(sound.size, LENGTH)
        for (i in 0 until take) samples[LENGTH - take + i] = sound[sound.size - take + i].toFloat()
        val mel = FloatArray(FRAMES * BANDS)
        for (frame in 0 until FRAMES) front.frame(samples, frame * config.hopSize, mel, frame * BANDS)
        OnnxTensor.createTensor(Onnx.environment, FloatBuffer.wrap(mel), longArrayOf(1, FRAMES.toLong(), BANDS.toLong())).use { input ->
            session.run(mapOf("mel" to input)).use { result ->
                val cost = result.get("cost").get() as OnnxTensor
                val shape = cost.info.shape
                val steps = shape[1].toInt()
                val values = FloatArray(steps * shape[2].toInt()).also { cost.floatBuffer.get(it) }
                val call = FloatArray(1).also { (result.get("call").get() as OnnxTensor).floatBuffer.get(it) }
                val match = PhraseCost(shape[2].toInt() - 1).of(values, steps)
                val second = STEP / config.sampleRate
                return WakeReading(match.cost, call[0], match.from * second, (match.to + 1) * second)
            }
        }
    }

    override fun close() = session.close()

    companion object {
        const val LENGTH = 48_000
        private const val BANDS = 64
        private const val HIGH_HZ = 7600.0
        private const val FRAMES = (LENGTH - 512) / 160 + 1
        private const val STEP = 320f
    }
}
