package com.honestfamily.dashboard.voice

import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

data class VoiceOrder(
    val id: Long,
    val clientId: String,
    val status: String,
    val title: String?,
    val project: String?,
    val transcript: String?,
    val issueId: Long?,
    val issueUrl: String?,
    val clip: String?,
    val say: String?,
    val listenMs: Long,
    val createdAt: String?,
    val startsAt: String? = null,
    val parked: Boolean = false,
    val refused: Boolean = false,
    val change: VoiceChange? = null,
) {
    val made: Boolean get() = issueId != null

    val cancelled: Boolean get() = status == "cancelled"

    val back: VoiceChange? get() = change?.takeIf { cancelled && it.status == "done" && it.undoable }

    fun cancelMs(now: Long): Long {
        if (!made || cancelled || refused) return 0
        val at = time(createdAt) ?: return CANCEL_MS
        return (at + CANCEL_MS - now).coerceIn(0, CANCEL_MS)
    }

    fun begins(now: Long): String? =
        time(startsAt)?.takeIf { it - now > SOON_MS }?.let { clock("M월 d일 EEEE a h:mm", Locale.KOREA).format(Date(it)) + "에 시작" }

    companion object {
        private const val CANCEL_MS = 10 * 60_000L
        private const val SOON_MS = 20 * 60_000L

        fun parse(json: JSONObject?): VoiceOrder? {
            if (json == null) return null
            val issue = json.optJSONObject("issue")
            return VoiceOrder(
                id = json.optLong("id"),
                clientId = json.optString("client_id"),
                status = json.optString("status"),
                title = json.text("title"),
                project = json.optJSONObject("project")?.text("name"),
                transcript = json.text("transcript"),
                issueId = issue?.optLong("id")?.takeIf { it > 0 },
                issueUrl = issue?.text("url"),
                clip = json.text("clip"),
                say = json.text("say"),
                listenMs = json.optLong("listen_ms"),
                createdAt = json.text("created_at"),
                startsAt = json.text("starts_at"),
                parked = json.optBoolean("parked"),
                change = VoiceChange.parse(json.optJSONObject("change")),
            ).takeIf { it.id > 0 && it.status.isNotEmpty() }
        }

        private fun time(text: String?): Long? = try {
            text?.let { clock("yyyy-MM-dd HH:mm:ss", Locale.US).parse(it)?.time }
        } catch (e: Exception) {
            null
        }

        private fun clock(pattern: String, words: Locale) =
            SimpleDateFormat(pattern, words).apply { timeZone = TimeZone.getTimeZone("Asia/Seoul") }
    }
}
