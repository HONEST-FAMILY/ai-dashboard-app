package com.honestfamily.dashboard.voice

import org.json.JSONObject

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
) {
    val made: Boolean get() = issueId != null

    companion object {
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
            ).takeIf { it.id > 0 && it.status.isNotEmpty() }
        }

        private fun JSONObject.text(name: String): String? =
            if (isNull(name)) null else optString(name).trim().ifEmpty { null }
    }
}
