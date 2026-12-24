package com.honestfamily.dashboard.voice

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

data class ChangeRow(val title: String, val before: String?, val after: String?)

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
    val ofOrder: Boolean = false,
) {
    val thinking: Boolean get() = status == "thinking"

    val failed: Boolean get() = status == "failed"

    val misheard: Boolean get() = kind == "empty" || kind == "ignored"

    val begun: Boolean get() = misheard && clip == null && say == null && listenMs > 0

    val addressed: Boolean get() = !thinking && !failed && !misheard

    val question: VoiceChange? get() = change?.takeIf { it.asked }

    val aside: Boolean get() = question != null && kind != "change" && kind != "unsure"

    val lead: String?
        get() {
            val ask = question?.ask?.takeIf { kind == "change" } ?: return null
            return say?.substringBefore(ask, "")?.trim()?.ifEmpty { null }
        }

    val told: String? get() = say?.takeIf { clip == null && kind == "order" }

    fun after(order: VoiceOrder): VoiceTurn =
        if (order.id == this.order?.id) copy(order = order, clip = order.clip, say = order.say, ofOrder = true) else this

    fun withdrawn(order: VoiceOrder, listenMs: Long): VoiceTurn = if (question != null) {
        after(order).copy(listenMs = if (listenMs > 0) maxOf(listenMs, this.listenMs) else 0)
    } else {
        after(order).copy(kind = if (order.cancelled) "cancelled" else "order", listenMs = listenMs, replyTo = "turn")
    }

    val words: String?
        get() = say ?: change?.told ?: when (kind) {
            "declined", "unsure" -> "그대로 뒀어요"
            else -> null
        }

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
                change = change(json.optJSONObject("change")),
                order = VoiceOrder.parse(json.optJSONObject("order")),
                listenMs = json.optLong("listen_ms"),
                replyTo = json.text("reply_to"),
                createdAt = json.text("created_at"),
                aloud = json.text("aloud"),
            ).takeIf { it.id > 0 && it.status.isNotEmpty() }
        }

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

        private fun change(json: JSONObject?): VoiceChange? {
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
                openMs = between(json.text("at"), json.text("expires_at")) ?: VoiceChange.OPEN_MS,
            ).takeIf { it.id > 0 && it.status.isNotEmpty() }
        }

        private fun between(from: String?, to: String?): Long? = try {
            val clock = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US)
            (clock.parse(to!!)!!.time - clock.parse(from!!)!!.time).takeIf { it > 0 }
        } catch (e: Exception) {
            null
        }

        private fun <T> JSONArray?.each(make: (JSONObject) -> T?): List<T> =
            if (this == null) emptyList() else (0 until length()).mapNotNull { at -> optJSONObject(at)?.let(make) }
    }
}

internal fun JSONObject.text(name: String): String? =
    if (isNull(name)) null else optString(name).trim().ifEmpty { null }
