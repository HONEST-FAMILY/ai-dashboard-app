package com.honestfamily.finder.ear

import org.json.JSONObject

class CallEar(read: (String) -> ByteArray) : AutoCloseable {
    private val book = JSONObject(String(read("$FOLDER/call.json"), Charsets.UTF_8))
    private val window = (book.getDouble("windowSeconds") * RATE).toInt()
    private val tape = Tape(window)
    private val watch = TalkWatch(read("$FOLDER/${book.getString("speech")}"), book.getJSONObject("watch"))
    private val model = SoundModel(read("$FOLDER/${book.getString("sounds")}"))
    private val spotter = book.getJSONObject("score").let { CallSpotter(CallGraph.of(book), it.getDouble("reward").toFloat(), it.getDouble("worst").toFloat(), it.getInt("rest")) }
    private val judge = CallJudge(book.getJSONObject("limits"))

    fun accept(pcm: ShortArray, length: Int, nowMs: Long): Heard? {
        var heard: Heard? = null
        var put = 0
        watch.accept(pcm, 0, length) { upTo ->
            tape.put(pcm, put, upTo - put)
            put = upTo
            heard = look(nowMs) ?: heard
        }
        tape.put(pcm, put, length - put)
        return heard
    }

    fun reset() {
        tape.clear()
        watch.reset()
        judge.reset()
    }

    override fun close() {
        watch.close()
        model.close()
    }

    private fun look(nowMs: Long): Heard? {
        val sound = tape.latest(window)
        if (sound.size < SHORTEST) return null
        val find = spotter.best(model.chances(sound)) ?: return null
        val start = tape.count - sound.size
        val from = start + find.from * SoundModel.STEP
        val to = start + find.to * SoundModel.STEP
        return judge.judge(find.score, from, to, nowMs)?.let { Heard(it, find.score) }
    }

    companion object {
        const val RATE = 16_000
        private const val FOLDER = "ear"
        private const val SHORTEST = 8_000
    }
}
