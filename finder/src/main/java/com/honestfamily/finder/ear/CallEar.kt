package com.honestfamily.finder.ear

import org.json.JSONObject

class CallEar(read: (String) -> ByteArray) : AutoCloseable {
    private val book = JSONObject(String(read("$FOLDER/call.json"), Charsets.UTF_8))
    private val rules = book.getJSONObject("score")
    private val phrases = CallGraph(book.getJSONArray("phrases"))
    private val watch = TalkWatch(read("$FOLDER/${book.getString("speech")}"), book.getJSONObject("watch"))
    private val model = SoundModel(read("$FOLDER/${book.getString("sounds")}"))
    private val tape = Tape(KEEP)
    private val stream = TalkStream(watch, model, tape, book.getJSONObject("stream"))
    private val scout = CallScout(phrases, rules)
    private val proof = CallProof(phrases, CallGraph(book.getJSONArray("others")), rules)
    private val judge = CallJudge(book.getJSONObject("limits"))
    private val maybe = book.getJSONObject("limits").getDouble("maybe").toFloat()
    private val around = rules.getLong("aroundMs") * 16

    init {
        watch.warm()
        model.look(ShortArray(RATE))
    }

    fun accept(pcm: ShortArray, length: Int, nowMs: Long): Heard? {
        var heard: Heard? = null
        stream.accept(pcm, 0, length) { start, look, from, to ->
            val hint = scout.hear(look.chances, (start / SoundModel.STEP).toInt(), from, to)
            if (hint != null && hint.score >= maybe) heard = check(hint, nowMs) ?: heard
        }
        return heard
    }

    fun reset() {
        stream.reset()
        scout.reset()
        judge.reset()
    }

    override fun close() {
        watch.close()
        model.close()
    }

    private fun check(hint: CallScout.Hint, nowMs: Long): Heard? {
        val start = (hint.from.toLong() * SoundModel.STEP - around).coerceAtLeast(tape.first)
        val look = model.look(tape.piece(start, hint.to.toLong() * SoundModel.STEP + around + AFTER))
        val facts = proof.of(look, hint.score) ?: return null
        val score = judge.score(facts.values)
        val from = start + facts.from * SoundModel.STEP
        val to = start + facts.to * SoundModel.STEP
        return if (judge.twice(score, from, to, nowMs)) Heard(score) else null
    }

    companion object {
        const val RATE = 16_000
        const val KEEP = 7 * RATE
        const val AFTER = 720
        private const val FOLDER = "ear"
    }
}
