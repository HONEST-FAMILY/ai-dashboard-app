package com.honestfamily.dashboard.voice

import org.json.JSONArray
import org.json.JSONObject
import java.io.File

class Profile(val voice: FloatArray, val call: FloatArray? = null)

class ProfileBook(private val file: File, private val model: String = MODEL) {
    fun read(): Profile? {
        if (!file.exists()) return null
        val kept = try {
            val json = JSONObject(file.readText())
            if (json.optString("model") == model) values(json, "values")?.let { Profile(it, values(json, "call")) } else null
        } catch (e: Exception) {
            null
        }
        if (kept == null) erase()
        return kept
    }

    fun save(profile: Profile) {
        file.parentFile?.mkdirs()
        val json = JSONObject().put("model", model).put("values", listed(profile.voice))
        profile.call?.let { json.put("call", listed(it)) }
        val fresh = File(file.path + ".new")
        fresh.writeText(json.toString())
        if (!fresh.renameTo(file)) {
            file.delete()
            fresh.renameTo(file)
        }
    }

    fun erase() {
        file.delete()
    }

    private fun values(json: JSONObject, name: String): FloatArray? {
        val list = json.optJSONArray(name) ?: return null
        return FloatArray(list.length()) { list.getDouble(it).toFloat() }
            .takeIf { it.size == VoicePrint.SIZE && VoicePrint.unit(it) != null }
    }

    private fun listed(voice: FloatArray): JSONArray = JSONArray(voice.map { it.toDouble() })

    companion object {
        const val MODEL = "voiceprint-1-51f03bbb"
    }
}
