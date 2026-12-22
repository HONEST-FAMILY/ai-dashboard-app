package com.honestfamily.dashboard.voice

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import ai.onnxruntime.TensorInfo
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

data class WakeConfig(
    val sampleRate: Int = 16000,
    val fftSize: Int = 512,
    val windowSize: Int = 400,
    val hopSize: Int = 160,
    val melBins: Int = 32,
    val melLowHz: Double = 60.0,
    val melHighHz: Double = 3800.0,
    val melWindow: Int = 76,
    val melStep: Int = 8,
    val threads: Int = 1,
)

class MelFrontEnd(private val config: WakeConfig) {
    private val n = config.fftSize
    private val half = n / 2
    private val window = DoubleArray(n)
    private val cosTable = DoubleArray(half)
    private val sinTable = DoubleArray(half)
    private val reversed = IntArray(n)
    private val re = DoubleArray(n)
    private val im = DoubleArray(n)
    private val power = DoubleArray(half + 1)
    private val firstBin = IntArray(config.melBins)
    private val weights: Array<DoubleArray>

    init {
        val offset = (n - config.windowSize) / 2
        for (i in 0 until config.windowSize) {
            window[offset + i] = 0.5 - 0.5 * cos(2.0 * PI * i / config.windowSize)
        }
        for (i in 0 until half) {
            cosTable[i] = cos(2.0 * PI * i / n)
            sinTable[i] = -sin(2.0 * PI * i / n)
        }
        var bits = 0
        while ((1 shl bits) < n) bits++
        for (i in 0 until n) reversed[i] = Integer.reverse(i) ushr (32 - bits)
        val low = hzToMel(config.melLowHz)
        val high = hzToMel(config.melHighHz)
        val edges = DoubleArray(config.melBins + 2) { melToHz(low + (high - low) * it / (config.melBins + 1)) }
        weights = Array(config.melBins) { band ->
            val a = edges[band]
            val b = edges[band + 1]
            val c = edges[band + 2]
            val all = DoubleArray(half + 1) { k ->
                val f = k.toDouble() * config.sampleRate / n
                max(0.0, min((f - a) / (b - a), (c - f) / (c - b))) * 2.0 / (c - a)
            }
            val start = all.indexOfFirst { it > 0.0 }.coerceAtLeast(0)
            val end = all.indexOfLast { it > 0.0 }
            firstBin[band] = start
            if (end < start) DoubleArray(0) else all.copyOfRange(start, end + 1)
        }
    }

    fun frame(samples: FloatArray, from: Int, out: FloatArray, at: Int) {
        for (i in 0 until n) {
            val j = reversed[i]
            re[i] = samples[from + j] * window[j]
            im[i] = 0.0
        }
        var size = 2
        while (size <= n) {
            val step = n / size
            val mid = size / 2
            var block = 0
            while (block < n) {
                var k = 0
                for (i in block until block + mid) {
                    val c = cosTable[k]
                    val s = sinTable[k]
                    val j = i + mid
                    val tr = re[j] * c - im[j] * s
                    val ti = re[j] * s + im[j] * c
                    re[j] = re[i] - tr
                    im[j] = im[i] - ti
                    re[i] += tr
                    im[i] += ti
                    k += step
                }
                block += size
            }
            size *= 2
        }
        for (k in 0..half) power[k] = re[k] * re[k] + im[k] * im[k]
        for (band in 0 until config.melBins) {
            val w = weights[band]
            val start = firstBin[band]
            var sum = 0.0
            for (k in w.indices) sum += w[k] * power[start + k]
            out[at + band] = (log10(max(sum, 1.0)) + 2.0).toFloat()
        }
    }

    private fun hzToMel(hz: Double): Double =
        if (hz >= 1000.0) 15.0 + ln(hz / 1000.0) / (ln(6.4) / 27.0) else hz / (200.0 / 3.0)

    private fun melToHz(mel: Double): Double =
        if (mel >= 15.0) 1000.0 * exp((ln(6.4) / 27.0) * (mel - 15.0)) else mel * (200.0 / 3.0)
}

class WakeWordEngine(embedding: ByteArray, head: ByteArray, private val config: WakeConfig = WakeConfig()) : AutoCloseable {
    private val environment: OrtEnvironment = OrtEnvironment.getEnvironment()
    private val embeddingSession: OrtSession = session(embedding)
    private val headSession: OrtSession = session(head)
    private val embeddingInput = embeddingSession.inputNames.first()
    private val headInput = headSession.inputNames.first()
    private val headShape = (headSession.inputInfo.getValue(headInput).info as TensorInfo).shape
    private val contextFrames = headShape[1].toInt()
    private val embeddingSize = headShape[2].toInt()
    private val mel = MelFrontEnd(config)
    private val samples = FloatArray(config.fftSize)
    private var filled = 0
    private val melWindow = FloatArray(config.melWindow * config.melBins)
    private var pendingFrames = 0
    private val context = FloatArray(contextFrames * embeddingSize)
    private val quietEmbedding = FloatArray(embeddingSize)
    private val embeddingBuffer = floats(melWindow.size)
    private val headBuffer = floats(context.size)
    private val embeddingTensor = OnnxTensor.createTensor(
        environment,
        embeddingBuffer,
        longArrayOf(1, config.melWindow.toLong(), config.melBins.toLong(), 1),
    )
    private val headTensor = OnnxTensor.createTensor(
        environment,
        headBuffer,
        longArrayOf(1, contextFrames.toLong(), embeddingSize.toLong()),
    )
    private val embeddingFeed = mapOf(embeddingInput to embeddingTensor)
    private val headFeed = mapOf(headInput to headTensor)

    init {
        melWindow.fill(QUIET)
        embed(quietEmbedding, 0)
        reset()
    }

    fun accept(pcm: ShortArray, length: Int): Float = accept(pcm, length, null)

    fun accept(pcm: ShortArray, length: Int, onScore: ((Float) -> Unit)?): Float {
        var best = -1f
        var at = 0
        val end = min(length, pcm.size)
        while (at < end) {
            val take = min(end - at, samples.size - filled)
            for (i in 0 until take) samples[filled + i] = pcm[at + i].toFloat()
            filled += take
            at += take
            if (filled == samples.size) {
                System.arraycopy(melWindow, config.melBins, melWindow, 0, melWindow.size - config.melBins)
                mel.frame(samples, 0, melWindow, melWindow.size - config.melBins)
                System.arraycopy(samples, config.hopSize, samples, 0, samples.size - config.hopSize)
                filled -= config.hopSize
                pendingFrames++
                if (pendingFrames == config.melStep) {
                    pendingFrames = 0
                    val score = step()
                    onScore?.invoke(score)
                    if (score > best) best = score
                }
            }
        }
        return best
    }

    fun reset() {
        filled = 0
        pendingFrames = 0
        melWindow.fill(QUIET)
        for (i in 0 until contextFrames) System.arraycopy(quietEmbedding, 0, context, i * embeddingSize, embeddingSize)
    }

    override fun close() {
        embeddingTensor.close()
        headTensor.close()
        embeddingSession.close()
        headSession.close()
    }

    private fun step(): Float {
        System.arraycopy(context, embeddingSize, context, 0, context.size - embeddingSize)
        embed(context, context.size - embeddingSize)
        headBuffer.clear()
        headBuffer.put(context)
        headBuffer.rewind()
        headSession.run(headFeed).use { return (it.get(0) as OnnxTensor).floatBuffer.get(0) }
    }

    private fun embed(target: FloatArray, at: Int) {
        embeddingBuffer.clear()
        embeddingBuffer.put(melWindow)
        embeddingBuffer.rewind()
        embeddingSession.run(embeddingFeed).use { (it.get(0) as OnnxTensor).floatBuffer.get(target, at, embeddingSize) }
    }

    private fun session(model: ByteArray): OrtSession = OrtSession.SessionOptions().use {
        it.setIntraOpNumThreads(config.threads)
        it.setInterOpNumThreads(1)
        it.addConfigEntry("session.intra_op.allow_spinning", "0")
        environment.createSession(model, it)
    }

    private fun floats(size: Int): FloatBuffer =
        ByteBuffer.allocateDirect(size * 4).order(ByteOrder.nativeOrder()).asFloatBuffer()

    private companion object {
        const val QUIET = 2f
    }
}
