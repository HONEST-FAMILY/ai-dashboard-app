package com.honestfamily.dashboard.act

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtSession
import android.content.Context
import com.honestfamily.dashboard.voice.Onnx
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.nio.FloatBuffer
import java.util.concurrent.TimeUnit
import java.util.concurrent.locks.ReentrantLock
import kotlin.concurrent.withLock
import kotlin.math.max

class KoreanMoveEar(private val read: (String) -> ByteArray, private val shelf: GraphShelf, private val book: () -> String?) : MoveEar {
    private inner class Known(val text: String?, val lines: Map<String, List<String>>, rules: JSONObject?) {
        val ids = lines.keys.toList()
        val graph = shelf.graph(lines.values.toList(), rules, around)

        fun covers(moves: List<Move>): Boolean = moves.all { lines[it.id] == it.words }
    }

    private val lock = ReentrantLock()
    private val mel = SpeechMel()
    private var session: OrtSession? = null
    private var limits: MoveLimits? = null
    private var around: JSONObject? = null
    private var known: Known? = null

    override fun ready() = lock.withLock {
        quietly {
            val cold = session == null
            val session = open()
            val text = book()
            if (text != null && text != known?.text) known = JSONObject(text).let { Known(text, lines(it.optJSONArray("moves")), it.optJSONObject("rules")) }
            if (cold) known?.graph?.costs(chances(session, ShortArray(PRACTICE)))
        }
        Unit
    }

    override fun hear(sound: ShortArray, moves: List<Move>): Caught? {
        if (moves.isEmpty() || sound.size < SHORTEST || sound.size > LONGEST || !free()) return null
        try {
            return quietly {
                val session = open()
                val known = knowing(moves)
                val costs = known.graph.costs(chances(session, sound))
                val at = moves.map { known.ids.indexOf(it.id) }
                limits!!.choose(at.map { costs.each[it] }, at.map { max(costs.before[it], costs.after[it]) }, costs.other, costs.silence)?.let { Caught(moves[it.index], it.sure) }
            }
        } finally {
            lock.unlock()
        }
    }

    override fun close() = lock.withLock {
        quietly { session?.close() }
        session = null
    }

    private fun free(): Boolean = try {
        lock.tryLock(PATIENCE, TimeUnit.MILLISECONDS)
    } catch (e: InterruptedException) {
        Thread.currentThread().interrupt()
        false
    }

    private fun chances(session: OrtSession, sound: ShortArray): FloatArray {
        val whole = ShortArray(LEAD) + sound
        val shape = longArrayOf(1, SpeechMel.frames(whole.size).toLong(), SpeechMel.BANDS.toLong())
        return OnnxTensor.createTensor(Onnx.environment, FloatBuffer.wrap(mel.of(whole)), shape).use { input ->
            session.run(mapOf(INPUT to input)).use { result ->
                val values = (result.get(0) as OnnxTensor).floatBuffer
                FloatArray(values.remaining()).also { values.get(it) }
            }
        }
    }

    private fun open(): OrtSession {
        session?.let { return it }
        val meta = JSONObject(String(read(META), Charsets.UTF_8))
        limits = MoveLimits(meta.getJSONObject("limits"))
        around = meta.optJSONObject("around")
        val model = read(meta.getString("model"))
        return OrtSession.SessionOptions().use {
            it.setIntraOpNumThreads(THREADS)
            it.setInterOpNumThreads(1)
            it.setOptimizationLevel(OrtSession.SessionOptions.OptLevel.NO_OPT)
            it.addConfigEntry("session.intra_op.allow_spinning", "0")
            it.setCPUArenaAllocator(false)
            it.setMemoryPatternOptimization(false)
            Onnx.environment.createSession(model, it)
        }.also { session = it }
    }

    private fun knowing(moves: List<Move>): Known {
        val old = known
        if (old != null && old.covers(moves)) return old
        val text = book()
        val rules = text?.let { JSONObject(it).optJSONObject("rules") }
        return Known(text, old?.lines.orEmpty() + moves.associate { it.id to it.words }, rules).also { known = it }
    }

    private inline fun <T> quietly(work: () -> T): T? = try {
        work()
    } catch (e: Throwable) {
        null
    }

    companion object {
        private const val FOLDER = "voice/move"
        private const val META = "meta.json"
        private const val BOOK = "moves.json"
        private const val SHELF = "moves.graph"
        private const val INPUT = "mel"
        private const val THREADS = 2
        private const val LEAD = 4_800
        private const val PRACTICE = 8_000
        private const val PATIENCE = 100L
        private const val SHORTEST = 4_000
        private const val LONGEST = 128_000

        fun of(context: Context): KoreanMoveEar {
            val app = context.applicationContext
            return KoreanMoveEar({ name -> app.assets.open("$FOLDER/$name").use { it.readBytes() } }, GraphShelf(File(app.codeCacheDir, SHELF))) { book(app) }
        }

        private fun book(context: Context): String? {
            val sent = File(context.noBackupFilesDir, BOOK)
            return whole { sent.readText() } ?: whole { context.assets.open(BOOK).bufferedReader().use { it.readText() } }
        }

        private fun whole(text: () -> String): String? = try {
            text().takeIf { JSONObject(it).has("moves") }
        } catch (e: Exception) {
            null
        }

        private fun lines(moves: JSONArray?): Map<String, List<String>> = (0 until (moves?.length() ?: 0)).mapNotNull { moves!!.optJSONObject(it) }.associate { move ->
            val words = move.optJSONArray("words")
            move.optString("id") to (0 until (words?.length() ?: 0)).map { words!!.optString(it) }
        }
    }
}
