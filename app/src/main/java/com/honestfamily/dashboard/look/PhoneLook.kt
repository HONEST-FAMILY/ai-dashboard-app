package com.honestfamily.dashboard.look

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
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
    fun field(context: Context): String = "none"

    fun answer(context: Context, look: JSONObject, locked: Boolean): LookAnswer {
        val asks = look.optJSONArray("asks") ?: JSONArray()
        val answers = JSONArray()
        for (at in 0 until asks.length()) {
            answers.put(JSONObject().put("id", asks.getJSONObject(at).optString("id")).put("status", "denied"))
        }
        val data = JSONObject()
            .put("key", look.optString("key"))
            .put("locked", if (locked) 1 else 0)
            .put("answers", answers)
        return LookAnswer(data, emptyMap(), emptyMap())
    }

    fun source(context: Context, ref: String): LookFile? = null
}
