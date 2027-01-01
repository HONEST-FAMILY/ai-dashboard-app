package com.honestfamily.finder.ear

import org.json.JSONObject
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sqrt

class TalkWatch(model: ByteArray, rules: JSONObject) : AutoCloseable {
    fun interface Look {
        fun at(upTo: Int, over: Boolean)
    }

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
    private val past = ShortArray(PAST * BLOCK)
    private var filled = 0
    private var gate = SoundGate(least, most, over)
    private var bright = 0.0
    private var dark = 0.0
    private var awake = 0
    private var open = false
    private var spoken = 0L
    private var since = 0L
    private var quiet = 0L
    private var count = 0L
    private var kept = 0
    private var place = 0L

    var began = 0L
        private set

    init {
        reset()
    }

    fun accept(pcm: ShortArray, from: Int, length: Int, look: Look) {
        var at = from
        val end = from + length
        while (at < end) {
            val take = minOf(end - at, BLOCK - filled)
            System.arraycopy(pcm, at, block, filled, take)
            filled += take
            at += take
            if (filled == BLOCK) {
                filled = 0
                listen(at, look)
                count += BLOCK
            }
        }
    }

    fun warm() {
        detector.accept(ShortArray(SpeechDetector.FRAME), SpeechDetector.FRAME) {}
        detector.reset(louder)
    }

    fun reset() {
        filled = 0
        count = 0
        began = 0
        bright = 0.0
        dark = 0.0
        gate = SoundGate(least, most, over)
        rest()
    }

    override fun close() = detector.close()

    private fun rest() {
        detector.reset(louder)
        awake = 0
        open = false
        quiet = 0
        kept = 0
    }

    private fun listen(at: Int, look: Look) {
        if (gate.opens(loudness())) {
            if (awake == 0) remember()
            awake = HOLD
        } else if (awake > 0 && --awake == 0) {
            val missed = open && spoken >= enough
            rest()
            if (missed) look.at(at, true)
            return
        }
        if (awake == 0) {
            keep()
            return
        }
        place = count
        detector.accept(block, BLOCK, ::frame)
        if (!open) return
        if (quiet >= after) {
            open = false
            if (spoken >= enough) look.at(at, true)
        } else if (since >= every) {
            since = 0
            look.at(at, false)
        }
    }

    private fun keep() {
        System.arraycopy(block, 0, past, kept % PAST * BLOCK, BLOCK)
        kept++
    }

    private fun remember() {
        for (k in (kept - PAST).coerceAtLeast(0) until kept) {
            place = count - (kept - k) * BLOCK
            detector.accept(past, k % PAST * BLOCK, BLOCK, ::frame)
        }
        kept = 0
    }

    private fun frame(chance: Float) {
        if (chance >= speech) {
            if (!open) {
                open = true
                began = place
                spoken = 0
                since = 0
            }
            spoken += SpeechDetector.FRAME_MS
            quiet = 0
        } else {
            quiet += SpeechDetector.FRAME_MS
        }
        since += SpeechDetector.FRAME_MS
    }

    private fun loudness(): Double {
        var all = 0.0
        for (one in block) {
            bright += (one - bright) * BRIGHT
            dark += (bright - dark) * DARK
            val voice = bright - dark
            all += voice * voice
        }
        return sqrt(all / BLOCK)
    }

    private companion object {
        const val BLOCK = 1_280
        const val HOLD = 12
        const val PAST = 12
        val BRIGHT = 1 - exp(-2 * PI * 2_000 / 16_000)
        val DARK = 1 - exp(-2 * PI * 200 / 16_000)
    }
}
