package com.honestfamily.dashboard.wear.work

import com.honestfamily.dashboard.wear.workout.flag
import com.honestfamily.dashboard.wear.workout.long
import com.honestfamily.dashboard.wear.workout.objects
import com.honestfamily.dashboard.wear.workout.text
import org.json.JSONArray
import org.json.JSONObject

data class Sheet(val title: String, val project: String?, val color: String?, val note: String?, val rev: String?)

data class FullText(val id: Long, val rev: String, val body: String?, val report: String?, val reportAt: Long?, val cut: Boolean) {
    fun toJson(): JSONObject = JSONObject()
        .put("id", id)
        .put("rev", rev)
        .put("body", body ?: JSONObject.NULL)
        .put("report", report ?: JSONObject.NULL)
        .put("report_at", reportAt ?: JSONObject.NULL)
        .put("cut", cut)

    companion object {
        fun of(json: JSONObject?): FullText? {
            val id = json?.long("id") ?: return null
            return FullText(
                id = id,
                rev = json.text("rev") ?: return null,
                body = json.text("body"),
                report = json.text("report"),
                reportAt = json.long("report_at"),
                cut = json.flag("cut"),
            )
        }
    }
}

data class WorkTexts(val all: Map<Long, FullText> = emptyMap(), val failed: Boolean = false) {
    fun with(more: List<FullText>, board: WorkBoard): WorkTexts {
        val known = (board.items.map { it.id } + board.done.map { it.id }).toSet()
        return WorkTexts((all + more.associateBy { it.id }).filterKeys { it in known })
    }

    fun missing(board: WorkBoard, wanted: Set<Long>): List<Long> {
        val asked = board.done.filter { it.id in wanted && stale(it.id, it.rev) }.map { it.id }
        val open = board.items.filter { stale(it.id, it.rev) }.sortedByDescending { it.id in wanted }.map { it.id }
        return asked + open
    }

    fun toJson(): JSONObject = JSONObject().put("texts", JSONArray(all.values.map { it.toJson() }))

    private fun stale(id: Long, rev: String?): Boolean = id > 0 && rev != null && all[id]?.rev != rev

    companion object {
        const val MOST = 40

        fun list(json: JSONObject?): List<FullText> = json?.optJSONArray("texts").objects().mapNotNull { FullText.of(it) }

        fun of(json: JSONObject?): WorkTexts = WorkTexts(list(json).associateBy { it.id })
    }
}

data class TextLine(val kind: Kind, val text: String, val mark: String = "") {
    enum class Kind { HEAD, PLAIN, ITEM, PICTURE }

    companion object {
        private const val LONG = 170
        private const val LIMIT = 330
        private const val PICTURE = "[사진]"
        private val numbered = Regex("^(\\d{1,3}[.)]) (.+)$")
        private val sentence = Regex("(?<=[.!?…]) +(?=\\S)")

        fun of(text: String?): List<TextLine> {
            val out = ArrayList<TextLine>()
            for (line in text.orEmpty().lines().map { it.trim() }.filter { it.isNotEmpty() }) {
                val pictures = pictures(line)
                if (pictures == 0) {
                    out += lines(line)
                } else {
                    val before = out.lastOrNull()?.takeIf { it.kind == Kind.PICTURE }?.also { out.removeAt(out.size - 1) }?.mark?.toInt() ?: 0
                    val all = before + pictures
                    out += TextLine(Kind.PICTURE, "사진 ${all}장은 폰에서 보여요", "$all")
                }
            }
            return out
        }

        private fun pictures(line: String): Int =
            if (line.removePrefix("- ").replace(PICTURE, "").isBlank()) line.windowed(PICTURE.length).count { it == PICTURE } else 0

        private fun lines(line: String): List<TextLine> {
            val number = numbered.find(line)
            return when {
                line.startsWith("# ") -> listOf(TextLine(Kind.HEAD, line.drop(2)))
                line.startsWith("- ") -> split(line.drop(2), Kind.ITEM, "•")
                line.startsWith("☐ ") || line.startsWith("☑ ") -> split(line.drop(2), Kind.ITEM, line.take(1))
                number != null -> split(number.groupValues[2], Kind.ITEM, number.groupValues[1])
                else -> split(line, Kind.PLAIN, "")
            }
        }

        private fun split(text: String, kind: Kind, mark: String): List<TextLine> =
            chunks(text).mapIndexed { at, part -> TextLine(kind, part, if (at == 0) mark else "") }

        private fun chunks(text: String): List<String> {
            if (text.length <= LONG) return listOf(text)
            val out = ArrayList<String>()
            for (part in text.split(sentence).flatMap { pieces(it) }) {
                val joined = out.lastOrNull()?.let { "$it $part" }
                if (joined != null && joined.length <= LONG) out[out.size - 1] = joined else out += part
            }
            return out
        }

        private fun pieces(text: String): List<String> {
            if (text.length <= LIMIT) return listOf(text)
            val space = text.lastIndexOf(' ', LONG)
            val at = if (space > LONG / 2) space else LONG
            return listOf(text.take(at).trim()) + pieces(text.drop(at).trim())
        }
    }
}
