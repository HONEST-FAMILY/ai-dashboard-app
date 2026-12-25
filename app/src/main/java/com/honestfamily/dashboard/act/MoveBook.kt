package com.honestfamily.dashboard.act

import android.content.Context
import com.honestfamily.dashboard.act.Doing.Companion.objects
import org.json.JSONObject
import java.io.File

class MoveBook(private val file: File, private val first: () -> String) {
    class Found(val move: Move, val whole: Boolean)

    private class Row(val move: Move, val only: String?, val lines: List<MoveRules.Line>)

    private class Page(val version: String, val rules: MoveRules, val rows: List<Row>, val apps: Map<String, String>)

    @Volatile private var page: Page? = null

    val version: String get() = open().version

    val apps: Map<String, String> get() = open().apps

    val moves: List<Move> get() = open().rows.map { it.move }

    fun now(playing: Boolean, ringing: Boolean = false, titles: Boolean = false): List<Move> {
        val fit = open().rows.filter { row ->
            when (row.only) {
                RINGING -> ringing
                QUIET -> !playing
                else -> (playing || !row.move.music) && (titles || !row.move.doing.has(PLAYING))
            }
        }
        return fit.sortedBy { it.only != RINGING }.map { it.move }
    }

    fun match(text: String, among: List<Move> = moves): Move? = find(text, among)?.move

    fun find(text: String, among: List<Move> = moves): Found? {
        val heard = MoveRules.compact(text)
        if (heard.isEmpty() || heard.length > MoveRules.LONGEST) return null
        val page = open()
        val start = page.rules.start(heard)
        val rows = page.rows.associateBy { it.move.id }
        for (move in among) {
            val whole = rows[move.id]?.lines?.firstNotNullOfOrNull { it.whole(heard, start) } ?: continue
            return Found(move, whole)
        }
        return null
    }

    @Synchronized
    fun keep(data: JSONObject?): Boolean {
        if (data == null || data.optBoolean("same")) return false
        val next = read(data) ?: return false
        page = next
        return try {
            val fresh = File(file.path + ".new")
            fresh.writeText(data.toString())
            fresh.renameTo(file)
        } catch (e: Exception) {
            false
        }
    }

    @Synchronized
    private fun open(): Page = page ?: (saved() ?: read(JSONObject(first()))!!).also { page = it }

    private fun saved(): Page? = try {
        if (file.exists()) read(JSONObject(file.readText())) else null
    } catch (e: Exception) {
        null
    }

    private fun read(json: JSONObject): Page? = try {
        val spare = lazy { JSONObject(first()) }
        val limits = lazy { spare.value.getJSONArray("moves").objects().associate { it.text("id") to it.text("only") } }
        val rules = MoveRules(json.optJSONObject("rules") ?: spare.value.getJSONObject("rules"))
        val apps = json.optJSONObject("apps") ?: spare.value.getJSONObject("apps")
        val rows = json.optJSONArray("moves").objects().mapNotNull { row(it, rules) { id -> limits.value[id].orEmpty() } }
        if (rows.isEmpty()) null else Page(json.optString("version"), rules, rows, apps.keys().asSequence().associateWith { apps.optString(it) })
    } catch (e: Exception) {
        null
    }

    private fun row(json: JSONObject, rules: MoveRules, limit: (String) -> String): Row? {
        val id = json.text("id").ifEmpty { return null }
        val list = json.optJSONArray("words") ?: return null
        val words = (0 until list.length()).map { list.optString(it) }
        val doing = Doing.parse(JSONObject().put("key", id).put("sound", DONE).put("acts", json.optJSONArray("acts"))) ?: return null
        val lines = words.mapNotNull { rules.line(it) }
        if (lines.isEmpty()) return null
        val only = if (json.has("only")) json.text("only") else limit(id)
        return Row(Move(id, words, json.optBoolean("music"), doing), only.ifEmpty { null }, lines)
    }

    companion object {
        const val DONE = "done"
        private const val PLAYING = "playing"
        private const val RINGING = "ringing"
        private const val QUIET = "quiet"
        private const val FILE = "moves.json"

        @Volatile private var kept: MoveBook? = null

        fun of(context: Context): MoveBook = kept ?: synchronized(this) {
            val app = context.applicationContext
            kept ?: MoveBook(File(app.noBackupFilesDir, FILE)) { app.assets.open(FILE).bufferedReader().use { it.readText() } }.also { kept = it }
        }
    }
}
