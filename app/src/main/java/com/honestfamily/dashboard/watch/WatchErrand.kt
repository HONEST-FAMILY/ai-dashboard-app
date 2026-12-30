package com.honestfamily.dashboard.watch

import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream

class WatchErrand(
    val method: String,
    val path: String,
    val token: String,
    val agent: String,
    val body: String?,
    val quick: Boolean
) {
    companion object {
        const val PATH = "/hf/errand"
        const val NOWHERE = -1
        const val LOST = -2
        private const val MOST_BYTES = 95_000
        private val METHODS = setOf("GET", "POST")
        private val DOORS = Regex("/(fitness|work/today)([/?][^#\\s]*)?")

        fun read(data: ByteArray): WatchErrand? = try {
            val json = JSONObject(open(data))
            WatchErrand(
                json.getString("method"),
                json.getString("path"),
                json.getString("token"),
                json.optString("agent"),
                if (json.isNull("body")) null else json.getString("body"),
                json.optBoolean("quick")
            ).takeIf { it.method in METHODS && DOORS.matches(it.path) && ".." !in it.path && it.token.isNotBlank() }
        } catch (e: Exception) {
            null
        }

        fun answer(code: Int, body: String?): ByteArray {
            val packed = pack(JSONObject().put("code", code).put("body", body ?: JSONObject.NULL).toString())
            return if (packed.size <= MOST_BYTES) packed else answer(LOST, null)
        }

        fun pack(text: String): ByteArray {
            val out = ByteArrayOutputStream()
            GZIPOutputStream(out).use { it.write(text.toByteArray(Charsets.UTF_8)) }
            return out.toByteArray()
        }

        fun open(data: ByteArray): String = GZIPInputStream(data.inputStream()).use { it.readBytes().toString(Charsets.UTF_8) }
    }
}
