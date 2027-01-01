package com.honestfamily.finder.ear

import org.json.JSONObject
import kotlin.math.max

class TalkStream(private val watch: TalkWatch, private val model: SoundModel, private val tape: Tape, rules: JSONObject) {
    fun interface Piece {
        fun at(start: Long, look: SoundModel.Look, from: Int, to: Int)
    }

    private val lead = samples(rules, "leadMs")
    private val overlap = samples(rules, "overlapMs")
    private val ahead = (samples(rules, "aheadMs") / SoundModel.STEP).toInt()
    private var done = 0L

    fun accept(pcm: ShortArray, from: Int, length: Int, piece: Piece) {
        var put = from
        watch.accept(pcm, from, length) { upTo, over ->
            tape.put(pcm, put, upTo - put)
            put = upTo
            look(over, piece)
        }
        tape.put(pcm, put, from + length - put)
    }

    fun reset() {
        tape.clear()
        watch.reset()
        done = 0
    }

    private fun look(over: Boolean, piece: Piece) {
        val wanted = max(max(watch.began - lead, done - overlap), tape.first)
        val start = (wanted + SoundModel.STEP - 1) / SoundModel.STEP * SoundModel.STEP
        if (tape.count - start < SHORTEST) return
        val look = model.look(tape.piece(start, tape.count))
        val from = ((done - start) / SoundModel.STEP).coerceAtLeast(0).toInt()
        val to = if (over) look.steps else look.steps - ahead
        if (to <= from) return
        piece.at(start, look, from, to)
        done = start + to * SoundModel.STEP
    }

    private companion object {
        const val SHORTEST = 8_000

        fun samples(rules: JSONObject, name: String): Long = rules.getLong(name) * 16
    }
}
