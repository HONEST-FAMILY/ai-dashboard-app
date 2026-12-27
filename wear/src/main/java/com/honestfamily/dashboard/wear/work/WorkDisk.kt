package com.honestfamily.dashboard.wear.work

import android.content.Context
import android.util.AtomicFile
import com.honestfamily.dashboard.wear.workout.long
import com.honestfamily.dashboard.wear.workout.parseObject
import org.json.JSONObject
import java.io.File
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicReference

class WorkDisk(context: Context) {
    private val dir = File(context.filesDir, "work").apply { mkdirs() }
    private val pool = Executors.newSingleThreadExecutor()
    private val waiting = AtomicReference<WorkSaved?>(null)

    fun load(): WorkSaved {
        val board = parseObject(read(BOARD))
        return WorkSaved.of(parseObject(read(SAVED)), WorkBoard.of(board?.optJSONObject("board")), board?.long("at") ?: 0)
    }

    fun save(saved: WorkSaved) {
        if (waiting.getAndSet(saved) == null) {
            pool.execute { waiting.getAndSet(null)?.let { write(SAVED, it.toJson().toString()) } }
        }
    }

    fun texts(): WorkTexts = WorkTexts.of(parseObject(read(TEXTS)))

    fun texts(texts: WorkTexts) {
        pool.execute { write(TEXTS, texts.toJson().toString()) }
    }

    fun board(board: WorkBoard, at: Long) {
        pool.execute { write(BOARD, JSONObject().put("at", at).put("board", board.toJson()).toString()) }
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
        const val BOARD = "board.json"
        const val TEXTS = "texts.json"
    }
}
