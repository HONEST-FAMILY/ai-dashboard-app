package com.honestfamily.dashboard.voice

import org.json.JSONObject

data class Limit(val words: String, val kind: String? = null, val url: String? = null) {
    val clip: String? get() = kind?.let { CLIPS[it] }

    companion object {
        const val CREDIT = "credit"
        const val CAP = "cap"
        private const val FULL = "회사 AI 사용 한도가 차서 지금은 답할 수 없어요. 한도가 풀리면 다시 돼요."
        private val CLIPS = mapOf(CREDIT to "no_credit", CAP to "over_cap")
        private val URLS = mapOf(CREDIT to "https://aistudio.google.com/billing", CAP to "https://aistudio.google.com/spend")

        fun of(body: JSONObject): Limit? {
            if (body.text("reason") != "limit") return null
            val kind = body.text("limit")?.takeIf { it in URLS }
            return Limit(body.text("message") ?: FULL, kind, kind?.let { url(it, body.text("url")) })
        }

        fun url(kind: String, given: String? = null): String? = given?.takeIf { it.startsWith("https://") } ?: URLS[kind]
    }
}
