package com.honestfamily.dashboard.act

import android.content.Context
import android.content.Intent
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
    fun read(): JSONObject? = File(context.filesDir, "qa-act.json").takeIf { it.exists() }?.let { JSONObject(it.readText()) }
}

object Seats {
    fun doer(context: Context): Doer = object : Doer {
        private val qa = Qa(context)

        override fun run(turnId: Long?, doing: Doing, say: (String) -> Unit, done: (List<Did>) -> Unit) {
            val how = qa.read()
            Log.i("QaAct", "run turn=$turnId key=${doing.key} unlocked=${doing.unlocked} acts=${doing.steps.map { it.tries.first().name }}")
            if (how == null) {
                done(doing.steps.map { Did(0, "failed", 0) })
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
            if (qa.read() == null) emptyMap() else mapOf("acts" to "1", "can" to can(context), "music_on" to "1", "music_app" to "com.example.music")
    }

    fun can(context: Context): String = Qa(context).read()?.optString("can", "overlay,titles").orEmpty()

    fun switches(context: Context): Intent = Intent(context, VoiceSettingsActivity::class.java).putExtra("acts", true)

    fun ear(context: Context): MoveEar = object : MoveEar {
        private val qa = Qa(context)

        override fun ready() = Unit

        override fun hear(sound: ShortArray, moves: List<Move>): Caught? {
            val how = qa.read() ?: return null
            Log.i("QaAct", "ear ${sound.size / 16} ms of ${moves.size}")
            Thread.sleep(how.optLong("ear_ms", 120))
            return if (how.optBoolean("catch")) Caught(moves.first(), how.optBoolean("sure", true)) else null
        }

        override fun close() = Unit
    }

    fun shelf(context: Context): MoveShelf = object : MoveShelf {
        private val qa = Qa(context)

        override val version = "qa1"

        override fun now(playing: Boolean): List<Move> {
            val name = qa.read()?.optString("move")?.ifEmpty { null } ?: return emptyList()
            val tries = JSONArray().put(JSONObject().put("act", name).put("key", "next"))
            val doing = Doing.parse(JSONObject().put("key", "").put("sound", "done").put("acts", JSONArray().put(JSONObject().put("tries", tries))))!!
            return listOf(Move("next", listOf("다음 곡"), true, doing)).filter { playing || !it.music }
        }

        override fun keep(data: JSONObject?): Boolean {
            Log.i("QaAct", "keep ${data?.optString("version")}")
            return true
        }
    }
}
