package com.honestfamily.dashboard.voice

import com.honestfamily.dashboard.act.Doing
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Locale

data class TurnItem(
    val ref: String,
    val type: String,
    val title: String,
    val sub: String?,
    val state: String?,
    val tone: String,
    val url: String?,
)

data class ChangeRow(val title: String, val before: String?, val after: String?) {
    val next: String? get() = if (before == null) after else after?.let { "→ $it" }
}

data class VoiceChange(
    val id: Long,
    val status: String,
    val kind: String,
    val ask: String?,
    val yes: String,
    val no: String,
    val code: String?,
    val rows: List<ChangeRow>,
    val undoable: Boolean,
    val done: String? = null,
    val error: String? = null,
    val openMs: Long = OPEN_MS,
) {
    val asked: Boolean get() = status == "asked"

    val told: String? get() = if (status == "done") done else error

    companion object {
        const val OPEN_MS = 10 * 60_000L

        fun parse(json: JSONObject?): VoiceChange? {
            if (json == null) return null
            return VoiceChange(
                id = json.optLong("id"),
                status = json.optString("status"),
                kind = json.optString("kind"),
                ask = json.text("ask"),
                yes = json.text("yes") ?: "네",
                no = json.text("no") ?: "안 하기",
                code = json.text("code"),
                rows = json.optJSONArray("rows").each { row ->
                    row.text("title")?.let { ChangeRow(it, row.text("before"), row.text("after")) }
                },
                undoable = json.optBoolean("undoable"),
                done = json.text("done"),
                error = json.text("error"),
                openMs = between(json.text("at"), json.text("expires_at")) ?: OPEN_MS,
            ).takeIf { it.id > 0 && it.status.isNotEmpty() }
        }

        private fun between(from: String?, to: String?): Long? = try {
            val clock = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US)
            (clock.parse(to!!)!!.time - clock.parse(from!!)!!.time).takeIf { it > 0 }
        } catch (e: Exception) {
            null
        }
    }
}

data class TurnFile(val ref: String, val key: String, val to: String, val what: String)

class Told(val say: String?, val needs: List<String>) {
    companion object {
        fun parse(json: JSONObject?): Told = Told(json?.text("say"), json?.optJSONArray("needs").texts().map(Need::act))
    }
}

data class VoiceTurn(
    val id: Long,
    val clientId: String,
    val status: String,
    val kind: String,
    val heard: String?,
    val clip: String?,
    val say: String?,
    val private: Boolean,
    val items: List<TurnItem>,
    val more: Int,
    val change: VoiceChange?,
    val order: VoiceOrder?,
    val listenMs: Long,
    val replyTo: String?,
    val createdAt: String?,
    val aloud: String? = null,
    val draft: String? = null,
    val ofOrder: Boolean = false,
    val personal: Boolean = false,
    val needs: List<String> = emptyList(),
    val send: List<TurnFile> = emptyList(),
    val look: JSONObject? = null,
    val spoken: String? = null,
    val voice: Boolean = false,
    val doing: Doing? = null,
    val note: String? = null,
) {
    val thinking: Boolean get() = status == "thinking"

    val looking: Boolean get() = status == "look"

    val pending: Boolean get() = thinking || looking

    val failed: Boolean get() = status == "failed"

    val misheard: Boolean get() = kind == "empty" || kind == "ignored"

    val begun: Boolean get() = misheard && clip == null && say == null && listenMs > 0

    val addressed: Boolean get() = !pending && !failed && !misheard

    val covered: Boolean get() = private || personal

    val question: VoiceChange? get() = change?.takeIf { it.asked }

    val aside: Boolean get() = question != null && kind != "change" && kind != "unsure"

    val lead: String?
        get() {
            val ask = question?.ask?.takeIf { kind == "change" } ?: return null
            return say?.substringBefore(ask, "")?.trim()?.ifEmpty { null }
        }

    val told: String? get() = say?.takeIf { clip == null && kind == "order" }

    val voiced: String? get() = spoken ?: say

    val wordless: Boolean get() = clip == null && voiced == null

    fun after(order: VoiceOrder): VoiceTurn =
        if (order.id != this.order?.id) {
            this
        } else {
            copy(order = order, clip = order.clip, say = order.say, spoken = null, ofOrder = true, change = question ?: order.back ?: change)
        }

    fun withdrawn(order: VoiceOrder, listenMs: Long): VoiceTurn = if (question != null) {
        after(order).copy(listenMs = if (listenMs > 0) maxOf(listenMs, this.listenMs) else 0)
    } else {
        after(order).copy(kind = if (order.cancelled) "cancelled" else "order", listenMs = listenMs, replyTo = "turn")
    }

    fun done(told: Told): VoiceTurn = copy(say = told.say ?: say, spoken = null, needs = needs + told.needs)

    val words: String?
        get() = opening ?: change?.told ?: when {
            kind == "declined" || kind == "unsure" -> "그대로 뒀어요"
            draft != null -> "이렇게 보내 보세요"
            else -> null
        }

    val head: String? get() = words?.substringBefore(APART)

    val body: String? get() = words?.substringAfter(APART, "")?.trim()?.ifEmpty { null }

    val letters: Int get() = maxOf(say.orEmpty().length, draft.orEmpty().length)

    private val opening: String? get() = if (draft == null) say else say?.let { ahead(draft, it) }?.ifEmpty { null }

    companion object {
        fun parse(json: JSONObject?): VoiceTurn? {
            if (json == null) return null
            return VoiceTurn(
                id = json.optLong("id"),
                clientId = json.optString("client_id"),
                status = json.optString("status"),
                kind = json.text("kind").orEmpty(),
                heard = json.text("heard"),
                clip = json.text("clip"),
                say = json.text("say"),
                private = json.optBoolean("private"),
                items = json.optJSONArray("items").each { item(it) },
                more = json.optInt("more"),
                change = VoiceChange.parse(json.optJSONObject("change")),
                order = VoiceOrder.parse(json.optJSONObject("order")),
                listenMs = json.optLong("listen_ms"),
                replyTo = json.text("reply_to"),
                createdAt = json.text("created_at"),
                aloud = json.text("aloud"),
                draft = json.text("draft"),
                personal = json.optBoolean("personal"),
                needs = json.optJSONArray("needs").texts(),
                send = json.optJSONArray("send").each { file(it) },
                look = json.optJSONObject("look"),
                spoken = json.text("spoken"),
                voice = json.optBoolean("voice"),
                doing = Doing.parse(json.optJSONObject("do")),
                note = json.text("note"),
            ).takeIf { it.id > 0 && it.status.isNotEmpty() }
        }

        private fun file(json: JSONObject): TurnFile? = TurnFile(
            ref = json.text("ref") ?: return null,
            key = json.text("key") ?: return null,
            to = json.text("to")?.takeIf { it.startsWith("/voice/") } ?: return null,
            what = json.text("what") ?: "file",
        )

        private fun item(json: JSONObject): TurnItem? {
            val title = json.text("title") ?: return null
            return TurnItem(
                ref = json.optString("ref"),
                type = json.optString("type"),
                title = title,
                sub = json.text("sub"),
                state = json.text("state"),
                tone = json.text("tone") ?: "muted",
                url = json.text("url"),
            )
        }

        private fun ahead(draft: String, say: String): String {
            val places = say.indices.filter { say[it].isLetterOrDigit() }
            val said = places.map { say[it] }.joinToString("")
            val copy = draft.filter { it.isLetterOrDigit() }.ifEmpty { return say }
            val from = said.indices.firstOrNull {
                said.startsWith(copy, it) || (said.length - it >= CUT_DRAFT && copy.startsWith(said.substring(it)))
            } ?: return say
            return say.substring(0, places[from]).trimEnd { it.isWhitespace() || it in OPENERS }
        }

        private const val APART = "\n\n"
        private const val CUT_DRAFT = 10
        private const val OPENERS = "\"'“‘「『([:,-–—"
    }
}

internal fun <T> JSONArray?.each(make: (JSONObject) -> T?): List<T> =
    if (this == null) emptyList() else (0 until length()).mapNotNull { at -> optJSONObject(at)?.let(make) }

internal fun JSONArray?.texts(): List<String> =
    if (this == null) emptyList() else (0 until length()).map { optString(it) }.filter { it.isNotEmpty() }

internal fun JSONObject.text(name: String): String? =
    if (isNull(name)) null else optString(name).trim().ifEmpty { null }
