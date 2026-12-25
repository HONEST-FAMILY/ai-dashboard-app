package com.honestfamily.dashboard.act

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtSession
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Debug
import android.os.SystemClock
import android.util.Log
import com.honestfamily.dashboard.voice.Onnx
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import kotlin.concurrent.thread

class EarProbe : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext
        val key = intent.getStringExtra("key").orEmpty()
        val rounds = intent.getStringExtra("rounds")?.toInt() ?: 2
        val mode = intent.getStringExtra("mode") ?: "ear"
        val part = intent.getStringExtra("part")?.toInt() ?: 0
        say(key, "begin")
        val hold = goAsync()
        thread {
            try {
                if (mode == "ear") listen(app, key, rounds, part) else model(app, key, mode)
            } catch (e: Throwable) {
                say(key, "error $e")
            }
            say(key, "end")
            hold.finish()
        }
    }

    private fun model(app: Context, key: String, mode: String) {
        var bytes = ByteArray(0)
        val read = took { bytes = app.assets.open("voice/move/ear.onnx").use { it.readBytes() } }
        say(key, "$mode asset ms ${read / 1000.0} size ${bytes.size}")
        val environment = Onnx.environment
        say(key, "$mode environment")
        val options = OrtSession.SessionOptions()
        options.setIntraOpNumThreads(if (mode == "one") 1 else 2)
        options.setInterOpNumThreads(1)
        options.setOptimizationLevel(if (mode == "basic") OrtSession.SessionOptions.OptLevel.BASIC_OPT else OrtSession.SessionOptions.OptLevel.NO_OPT)
        if (mode != "spin") options.addConfigEntry("session.intra_op.allow_spinning", "0")
        if (mode == "plain") options.addConfigEntry("session.disable_prepacking", "1")
        if (mode != "arena") {
            options.setCPUArenaAllocator(false)
            options.setMemoryPatternOptimization(false)
        }
        say(key, "$mode options, ${memory()}")
        lateinit var session: OrtSession
        val made = took { session = environment.createSession(bytes, options) }
        bytes = ByteArray(0)
        say(key, "$mode session ms ${made / 1000.0}, ${memory()}")
        val runs = LongArray(24) { i ->
            val frames = listOf(160, 300, 420, 600)[i % 4].toLong()
            took {
                OnnxTensor.createTensor(environment, FloatBuffer.allocate(frames.toInt() * 80), longArrayOf(1, frames, 80)).use { input ->
                    session.run(mapOf("mel" to input)).use { result -> (result.get(0) as OnnxTensor).floatBuffer.remaining() }
                }
            }
        }
        say(key, "$mode run ms by length " + (0 until 4).joinToString { n -> runs.filterIndexed { i, _ -> i % 4 == n }.sorted()[3].let { "${it / 1000.0}" } } + ", ${memory()}")
        Runtime.getRuntime().gc()
        Thread.sleep(3000)
        say(key, "$mode three seconds later ${memory()}")
        session.close()
    }

    private fun listen(app: Context, key: String, rounds: Int, part: Int) {
        val folder = File(app.filesDir, "ear")
        val book = JSONObject(File(app.noBackupFilesDir, "moves.json").readText())
        val rows = book.getJSONArray("moves")
        val all = (0 until rows.length()).map { i ->
            val row = rows.getJSONObject(i)
            val words = row.getJSONArray("words")
            Move(row.getString("id"), (0 until words.length()).map { words.getString(it) }, row.optBoolean("music"), Doing.parse(JSONObject().put("acts", row.getJSONArray("acts")))!!)
        }
        val index = JSONArray(File(folder, "sounds.json").readText())
        val begun = memory()
        if (kept == null) {
            say(key, "memory before $begun")
            val shelf = File(app.codeCacheDir, "moves.graph")
            val had = shelf.exists()
            val ear = KoreanMoveEar.of(app)
            val first = took { ear.ready() }
            say(key, "ready first ${first / 1000.0} graph file there $had, now ${shelf.length()} bytes, again ${took { ear.ready() } / 1000.0}")
            say(key, "memory ready ${memory()}")
            kept = ear
        }
        val ear = kept!!
        RandomAccessFile(File(folder, "sounds.i16"), "r").use { file ->
            for (i in part * PART until minOf((part + 1) * PART, index.length())) {
                val row = index.getJSONObject(i)
                val bytes = ByteArray(row.getInt("n") * 2)
                file.seek(row.getLong("at") * 2)
                file.readFully(bytes)
                val sound = ShortArray(row.getInt("n"))
                ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().get(sound)
                val ids = row.getJSONArray("ids").let { list -> (0 until list.length()).map { list.getString(it) } }
                val moves = ids.map { id -> all.first { it.id == id } }
                repeat(rounds) { round ->
                    var caught: Caught? = null
                    val us = took { caught = ear.hear(sound, moves) }
                    say(key, JSONObject().put("round", round).put("i", i).put("got", caught?.let { it.move.id + if (it.sure) "" else "?" } ?: "").put("us", us).toString())
                }
            }
        }
        say(key, "memory heard ${memory()}")
        if ((part + 1) * PART >= index.length()) {
            Runtime.getRuntime().gc()
            Thread.sleep(2000)
            say(key, "memory two seconds after the last sound, still open ${memory()}")
        }
        if ((part + 1) * PART >= index.length()) {
            val shut = took { ear.close() }
            Runtime.getRuntime().gc()
            Thread.sleep(1500)
            say(key, "close ms ${shut / 1000.0} memory closed ${memory()}")
            say(key, "ready after close ms ${took { ear.ready() } / 1000.0}")
            val sound = ShortArray(40_000) { ((it * 37) % 2000 - 1000).toShort() }
            say(key, "first hear after ready ms ${took { ear.hear(sound, all) } / 1000.0}")
            ear.close()
            val bare = took { MoveGraph(all.map { it.words }, book.optJSONObject("rules"), JSONObject(app.assets.open("voice/move/meta.json").bufferedReader().use { it.readText() }).optJSONObject("around")) }
            say(key, "graph built anew ms ${bare / 1000.0}")
        }
    }

    private fun memory(): String = Debug.MemoryInfo().also { Debug.getMemoryInfo(it) }.let { m ->
        "total ${m.totalPss / 1024} MB (java ${m.getMemoryStat("summary.java-heap").toInt() / 1024} native ${m.getMemoryStat("summary.native-heap").toInt() / 1024} code ${m.getMemoryStat("summary.code").toInt() / 1024} other ${m.getMemoryStat("summary.private-other").toInt() / 1024})"
    }

    private inline fun took(work: () -> Unit): Long {
        val began = SystemClock.elapsedRealtimeNanos()
        work()
        return (SystemClock.elapsedRealtimeNanos() - began) / 1000
    }

    private fun say(key: String, text: String) {
        Log.i("EarProbe", "$key $text")
    }

    private companion object {
        const val PART = 8
        var kept: KoreanMoveEar? = null
    }
}
