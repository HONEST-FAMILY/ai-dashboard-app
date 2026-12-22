package com.honestfamily.dashboard.wear.workout

import android.content.Context
import android.util.AtomicFile
import org.json.JSONObject
import java.io.File
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicReference

class Disk(context: Context) {
    private val dir = File(context.filesDir, "workout").apply { mkdirs() }
    private val pool = Executors.newSingleThreadExecutor()
    private val waiting = AtomicReference<Saved?>(null)

    class Loaded(val saved: Saved, val timer: WorkoutTimer?)

    fun load(): Loaded {
        val cached = parseObject(read(PAYLOAD))
        val payload = Payload.of(cached?.optJSONObject("data"), cached?.long("at") ?: 0)
        return Loaded(
            saved = Saved.of(parseObject(read(SAVED)), payload),
            timer = WorkoutTimer.of(parseObject(read(TIMER))),
        )
    }

    fun save(saved: Saved) {
        if (waiting.getAndSet(saved) == null) {
            pool.execute { waiting.getAndSet(null)?.let { write(SAVED, it.toJson().toString()) } }
        }
    }

    fun payload(data: JSONObject, at: Long) {
        val copy = JSONObject().put("at", at).put("data", data).toString()
        pool.execute { write(PAYLOAD, copy) }
    }

    fun timer(timer: WorkoutTimer?) {
        pool.execute { if (timer == null) AtomicFile(File(dir, TIMER)).delete() else write(TIMER, timer.toJson().toString()) }
    }

    private fun read(name: String): String? = try {
        AtomicFile(File(dir, name)).openRead().bufferedReader().use { it.readText() }
    } catch (e: Exception) {
        null
    }

    private fun write(name: String, text: String) {
        val file = AtomicFile(File(dir, name))
        try {
            val out = file.startWrite()
            try {
                out.write(text.toByteArray(Charsets.UTF_8))
                file.finishWrite(out)
            } catch (e: Exception) {
                file.failWrite(out)
            }
        } catch (e: Exception) {
        }
    }

    private companion object {
        const val SAVED = "saved.json"
        const val PAYLOAD = "payload.json"
        const val TIMER = "timer.json"
    }
}
