package com.honestfamily.dashboard.act

import android.content.Context
import android.content.Intent
import android.os.Debug
import android.os.SystemClock
import android.util.Log
import com.honestfamily.dashboard.voice.VoiceSettingsActivity
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import kotlin.concurrent.thread

interface MoveShelf {
    val version: String

    fun now(playing: Boolean): List<Move>

    fun keep(data: JSONObject?): Boolean
}

private class Qa(private val context: Context) {
    val deaf: Boolean get() = File(context.filesDir, "qa-no-ear").exists()

    val slowMs: Long get() = File(context.filesDir, "qa-slow-ear").takeIf { it.exists() }?.readText()?.trim()?.toLongOrNull() ?: 0

    fun read(): JSONObject? = File(context.filesDir, "qa-act.json").takeIf { it.exists() }?.let { JSONObject(it.readText()) }

    fun memory(): String = Debug.MemoryInfo().also { Debug.getMemoryInfo(it) }.let { "pss=${it.totalPss} native=${it.nativePss} heap=${Debug.getNativeHeapAllocatedSize() / 1024}" }
}

object Seats {
    fun doer(context: Context): Doer = object : Doer {
        private val qa = Qa(context)
        private val real = Acts.of(context)

        override fun run(turnId: Long?, doing: Doing, say: (String) -> Unit, done: (List<Did>) -> Unit) {
            val how = qa.read()
            Log.i("QaAct", "run turn=$turnId key=${doing.key} unlocked=${doing.unlocked} acts=${doing.steps.map { it.tries.first().name }}")
            if (how == null) {
                real.run(turnId, doing, say, done)
                return
            }
            thread {
                Thread.sleep(how.optLong("ms", 60))
                how.optString("say").ifEmpty { null }?.let(say)
                Log.i("QaAct", "did turn=$turnId")
                done(doing.steps.map { Did(0, how.optString("result", "ok"), how.optLong("ms", 60)) })
            }
        }

        override fun able(): Map<String, String> =
            if (qa.read() == null) real.able() else mapOf("acts" to "1", "can" to can(context), "music_on" to "1", "music_app" to "com.example.music")
    }

    fun can(context: Context): String = Qa(context).read()?.optString("can", "overlay,titles") ?: ActAccess.can(context)

    fun switches(context: Context): Intent = Intent(context, VoiceSettingsActivity::class.java).putExtra(VoiceSettingsActivity.EXTRA_ACTS, true)

    fun ear(context: Context): MoveEar = object : MoveEar {
        private val qa = Qa(context)
        private val real = KoreanMoveEar.of(context)
        private var opened = false

        override fun ready() {
            if (qa.read() != null || qa.deaf) return
            val kept = File(context.codeCacheDir, "moves.graph").exists()
            val before = qa.memory()
            val from = SystemClock.elapsedRealtime()
            real.ready()
            val took = SystemClock.elapsedRealtime() - from
            if (opened) {
                Log.i("QaEar", "again ms=$took")
                return
            }
            opened = true
            Log.i("QaEar", "ready ms=$took kept=$kept before $before after ${qa.memory()}")
        }

        override fun hear(sound: ShortArray, moves: List<Move>): Caught? {
            val how = qa.read()
            if (how == null) {
                Thread.sleep(qa.slowMs)
                val from = SystemClock.elapsedRealtime()
                val caught = real.hear(sound, moves)
                Log.i("QaEar", "hear ms=${SystemClock.elapsedRealtime() - from} sound=${sound.size / 16} of=${moves.size} got=${caught?.move?.id} sure=${caught?.sure}")
                return caught
            }
            Log.i("QaAct", "ear ${sound.size / 16} ms of ${moves.size}")
            Thread.sleep(how.optLong("ear_ms", 120))
            return if (how.optBoolean("catch")) Caught(moves.first(), how.optBoolean("sure", true)) else null
        }

        override fun close() = real.close()
    }

    fun shelf(context: Context): MoveShelf = object : MoveShelf {
        private val app = context.applicationContext
        private val qa = Qa(app)
        private val book = MoveBook.of(app)

        override val version: String get() = book.version

        override fun now(playing: Boolean): List<Move> {
            if (qa.deaf) return emptyList()
            val how = qa.read() ?: return book.now(playing, Clocks.ringing(app).isNotEmpty(), ActAccess.titles(app))
            val name = how.optString("move").ifEmpty { null } ?: return emptyList()
            val tries = JSONArray().put(JSONObject().put("act", name).put("key", "next"))
            val doing = Doing.parse(JSONObject().put("key", "").put("sound", "done").put("acts", JSONArray().put(JSONObject().put("tries", tries))))!!
            return listOf(Move("next", listOf("다음 곡"), true, doing)).filter { playing || !it.music }
        }

        override fun keep(data: JSONObject?): Boolean {
            Log.i("QaAct", "keep ${data?.optString("version")}")
            return book.keep(data)
        }
    }
}
