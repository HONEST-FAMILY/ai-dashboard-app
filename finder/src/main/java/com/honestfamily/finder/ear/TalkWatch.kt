package com.honestfamily.finder.ear

import org.json.JSONObject
import kotlin.math.sqrt

class TalkWatch(model: ByteArray, rules: JSONObject) : AutoCloseable {
    private val detector = SpeechDetector(model)
    private val least = rules.getDouble("quietest")
    private val most = rules.getDouble("loudest")
    private val over = rules.getDouble("over")
    private val louder = rules.getDouble("louder").toFloat()
    private val speech = rules.getDouble("speech").toFloat()
    private val every = rules.getLong("everyMs")
    private val after = rules.getLong("afterMs")
    private val enough = rules.getLong("enoughMs")
    private val block = ShortArray(BLOCK)
    private var filled = 0
    private var gate = SoundGate(least, most, over)
    private var awake = 0
    private var spoken = 0L
    private var since = 0L
    private var quiet = 0L
    private var due = false

    init {
        reset()
    }

    fun accept(pcm: ShortArray, from: Int, length: Int, look: (Int) -> Unit) {
        var at = from
        val end = from + length
        while (at < end) {
            val take = minOf(end - at, BLOCK - filled)
            System.arraycopy(pcm, at, block, filled, take)
            filled += take
            at += take
            if (filled == BLOCK) {
                filled = 0
                if (listen()) look(at)
            }
        }
    }

    fun reset() {
        filled = 0
        gate = SoundGate(least, most, over)
        rest()
    }

    override fun close() = detector.close()

    private fun rest() {
        detector.reset(louder)
        awake = 0
        spoken = 0
        since = 0
        quiet = 0
    }

    private fun listen(): Boolean {
        if (gate.opens(loudness())) {
            awake = HOLD
        } else if (awake > 0 && --awake == 0) {
            val missed = spoken >= enough
            rest()
            return missed
        }
        if (awake == 0) return false
        due = false
        detector.accept(block, BLOCK, ::frame)
        return due
    }

    private fun frame(chance: Float) {
        since += SpeechDetector.FRAME_MS
        if (chance >= speech) {
            spoken += SpeechDetector.FRAME_MS
            quiet = 0
        } else {
            quiet += SpeechDetector.FRAME_MS
        }
        if (spoken >= enough && (quiet >= after || since >= every)) {
            due = true
            spoken = 0
            since = 0
        }
    }

    private fun loudness(): Double {
        var sum = 0.0
        var all = 0.0
        for (one in block) {
            sum += one
            all += one.toDouble() * one
        }
        val mean = sum / BLOCK
        return sqrt((all / BLOCK - mean * mean).coerceAtLeast(0.0))
    }

    private companion object {
        const val BLOCK = 1_280
        const val HOLD = 12
    }
}
