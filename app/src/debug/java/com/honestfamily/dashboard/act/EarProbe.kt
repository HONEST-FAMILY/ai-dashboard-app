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
        say(key, "begin")
        val hold = goAsync()
        thread {
            try {
                if (mode == "ear") listen(app, key, rounds) else model(app, key, mode)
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
        options.setOptimizationLevel(if (mode == "none") OrtSession.SessionOptions.OptLevel.NO_OPT else OrtSession.SessionOptions.OptLevel.BASIC_OPT)
        if (mode != "spin") options.addConfigEntry("session.intra_op.allow_spinning", "0")
        if (mode == "plain") options.addConfigEntry("session.disable_prepacking", "1")
        say(key, "$mode options")
        lateinit var session: OrtSession
        val made = took { session = environment.createSession(bytes, options) }
        say(key, "$mode session ms ${made / 1000.0}")
        repeat(3) {
            val run = took {
                OnnxTensor.createTensor(environment, FloatBuffer.allocate(300 * 80), longArrayOf(1, 300, 80)).use { input ->
                    session.run(mapOf("mel" to input)).use { result -> (result.get(0) as OnnxTensor).floatBuffer.remaining() }
                }
            }
            say(key, "$mode run ms ${run / 1000.0}")
        }
        session.close()
    }

    private fun listen(app: Context, key: String, rounds: Int) {
        val folder = File(app.filesDir, "ear")
        val book = JSONObject(File(app.noBackupFilesDir, "moves.json").readText())
        val rows = book.getJSONArray("moves")
        val all = (0 until rows.length()).map { i ->
            val row = rows.getJSONObject(i)
            val words = row.getJSONArray("words")
            Move(row.getString("id"), (0 until words.length()).map { words.getString(it) }, row.optBoolean("music"), Doing.parse(JSONObject().put("acts", row.getJSONArray("acts")))!!)
        }
        val index = JSONArray(File(folder, "sounds.json").readText())
        val bytes = File(folder, "sounds.i16").readBytes()
        val memory = memory()
        say(key, "files read, sounds ${index.length()}")
        val meta = JSONObject(app.assets.open("voice/move/meta.json").bufferedReader().use { it.readText() })
        repeat(4) {
            val built = took { MoveGraph(all.map { it.words }, book.optJSONObject("rules"), meta.optJSONObject("around")) }
            say(key, "graph $it ms ${built / 1000.0}")
        }
        val bare = KoreanMoveEar({ name -> app.assets.open("voice/move/$name").use { it.readBytes() } }, MoveShelf(File(app.codeCacheDir, "none"))) { null }
        val model = took { bare.ready() }
        bare.close()
        say(key, "model alone ms ${model / 1000.0}")
        val ear = KoreanMoveEar.of(app)
        val first = took { ear.ready() }
        val again = took { ear.ready() }
        val fresh = KoreanMoveEar.of(app)
        val shelf = took { fresh.ready() }
        fresh.close()
        say(key, "ready first ${first / 1000.0} again ${again / 1000.0} new ear with the kept graph ${shelf / 1000.0}")
        repeat(rounds) { round ->
            for (i in 0 until index.length()) {
                val row = index.getJSONObject(i)
                val sound = ShortArray(row.getInt("n"))
                ByteBuffer.wrap(bytes, row.getInt("at") * 2, sound.size * 2).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().get(sound)
                val ids = row.getJSONArray("ids").let { list -> (0 until list.length()).map { list.getString(it) } }
                val moves = ids.map { id -> all.first { it.id == id } }
                var caught: Caught? = null
                val us = took { caught = ear.hear(sound, moves) }
                say(key, JSONObject().put("round", round).put("i", i).put("got", caught?.let { it.move.id + if (it.sure) "" else "?" } ?: "").put("us", us).toString())
            }
        }
        say(key, "memory before ${memory} after ${memory()} kb")
        val shut = took { ear.close() }
        val back = took { ear.ready() }
        say(key, "close ${shut / 1000.0} ready after close ${back / 1000.0} memory ${memory()} kb")
    }

    private fun memory(): Int = Debug.MemoryInfo().also { Debug.getMemoryInfo(it) }.totalPss

    private inline fun took(work: () -> Unit): Long {
        val began = SystemClock.elapsedRealtimeNanos()
        work()
        return (SystemClock.elapsedRealtimeNanos() - began) / 1000
    }

    private fun say(key: String, text: String) {
        Log.i("EarProbe", "$key $text")
    }
}
