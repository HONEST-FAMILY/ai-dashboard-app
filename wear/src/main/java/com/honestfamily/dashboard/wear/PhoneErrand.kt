package com.honestfamily.dashboard.wear

import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream

object PhoneErrand {
    const val PATH = "/hf/errand"
    const val NOWHERE = -1
    const val LOST = -2

    class Answer(val code: Int, val body: String?)

    fun ask(method: String, path: String, token: String, agent: String, body: String?, quick: Boolean): ByteArray = pack(
        JSONObject()
            .put("method", method)
            .put("path", path)
            .put("token", token)
            .put("agent", agent)
            .put("body", body ?: JSONObject.NULL)
            .put("quick", quick)
            .toString(),
    )

    fun read(data: ByteArray?): Answer? = try {
        val json = JSONObject(open(data!!))
        Answer(json.getInt("code"), if (json.isNull("body")) null else json.getString("body"))
    } catch (e: Exception) {
        null
    }

    fun pack(text: String): ByteArray {
        val out = ByteArrayOutputStream()
        GZIPOutputStream(out).use { it.write(text.toByteArray(Charsets.UTF_8)) }
        return out.toByteArray()
    }

    fun open(data: ByteArray): String = GZIPInputStream(data.inputStream()).use { it.readBytes().toString(Charsets.UTF_8) }
}
