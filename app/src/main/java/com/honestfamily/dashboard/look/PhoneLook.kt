package com.honestfamily.dashboard.look

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.InputStream

class LookFile(
    val ref: String,
    val name: String,
    val mime: String,
    val size: Long,
    val open: () -> InputStream,
)

class LookAnswer(
    val data: JSONObject,
    val files: Map<String, LookFile>,
    val log: Map<String, Any?>,
)

object PhoneLook {
    private fun plan(context: Context): JSONObject = try {
        JSONObject(File(context.filesDir, "qa-look.json").readText())
    } catch (e: Exception) {
        JSONObject()
    }

    fun field(context: Context): String = plan(context).optString("field", "none")

    fun answer(context: Context, look: JSONObject, locked: Boolean): LookAnswer {
        val plan = plan(context)
        Thread.sleep(plan.optLong("ms"))
        if (plan.optBoolean("broken")) throw SecurityException("qa")
        val asks = look.optJSONArray("asks") ?: JSONArray()
        val answers = JSONArray()
        val files = mutableMapOf<String, LookFile>()
        for (at in 0 until asks.length()) {
            val ask = asks.getJSONObject(at)
            val id = ask.optString("id")
            if (ask.optString("what") == "open") {
                files["file_$id"] = made(ask.optString("ref"), "사진 \"하나\".jpg", "image/jpeg", 700_000)
                answers.put(JSONObject().put("id", id).put("status", "ok").put("ref", ask.optString("ref")))
            } else {
                answers.put(JSONObject().put("id", id).put("status", plan.optString("status", "denied")))
            }
        }
        val data = JSONObject()
            .put("key", look.optString("key"))
            .put("locked", if (locked) 1 else 0)
            .put("answers", answers)
        return LookAnswer(data, files, if (plan.has("rows")) mapOf("rows" to plan.optInt("rows"), "people" to 1, "status" to "ok") else emptyMap())
    }

    fun source(context: Context, ref: String): LookFile? = when (ref) {
        "rec:456" -> made(ref, "통화 녹음 박서준 \"과장\".m4a", "audio/mp4", 3_000_000)
        "rec:long" -> made(ref, "통화 녹음 긴 것.m4a", "audio/mp4", 150_000_000)
        "rec:huge" -> made(ref, "통화 녹음 두 시간.m4a", "audio/mp4", 201L * 1024 * 1024)
        "img:99" -> made(ref, "사진.jpg", "image/jpeg", 400_000)
        else -> null
    }

    private fun made(ref: String, name: String, mime: String, size: Long) = LookFile(ref, name, mime, size) {
        object : InputStream() {
            private var at = 0L

            override fun read(): Int = if (at >= size) -1 else ((at++ * 31 + 7) and 0xff).toInt()

            override fun read(into: ByteArray, from: Int, most: Int): Int {
                if (at >= size) return -1
                val count = minOf(most.toLong(), size - at).toInt()
                for (i in 0 until count) into[from + i] = (((at + i) * 31 + 7) and 0xff).toByte()
                at += count
                return count
            }
        }
    }
}
