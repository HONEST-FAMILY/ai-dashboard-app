package com.honestfamily.dashboard.voice

import android.content.Context
import com.honestfamily.dashboard.Api
import com.honestfamily.dashboard.AppConfig
import org.json.JSONArray
import org.json.JSONObject
import java.io.DataOutputStream
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

object VoiceApi {
    const val OFFLINE = -1
    const val UNREADABLE = 422
    private const val PATH = "/voice/orders"
    private const val CONNECT_MS = 8_000
    private const val READ_MS = 60_000

    class Reply(val code: Int, val order: VoiceOrder?)

    fun send(context: Context, stored: StoredOrder): Reply {
        val fields = mapOf(
            "client_id" to stored.clientId,
            "spoken_at" to stored.spokenAt,
            "trigger" to stored.trigger,
            "cut" to if (stored.cut) "1" else "0",
        )
        val first = upload(context, PATH, stored.sound, fields)
        if (first.code != OFFLINE) return first
        Thread.sleep(1_200)
        return upload(context, PATH, stored.sound, fields)
    }

    fun forget(context: Context, clientId: String): Boolean =
        post(context, "$PATH/cancel", JSONObject().put("client_id", clientId)) != null

    fun follow(context: Context, id: Long, sound: File): Reply = upload(context, "$PATH/$id/follow", sound, emptyMap())

    fun start(context: Context, id: Long): VoiceOrder? = post(context, "$PATH/$id/start")

    fun cancel(context: Context, id: Long): VoiceOrder? = post(context, "$PATH/$id/cancel")

    fun recent(context: Context): List<VoiceOrder>? {
        val token = AppConfig.widgetToken(context) ?: return null
        val body = Api.get(PATH, token) ?: return null
        return try {
            val rows = JSONObject(body).optJSONArray("data") ?: JSONArray()
            (0 until rows.length()).mapNotNull { VoiceOrder.parse(rows.optJSONObject(it)) }
        } catch (e: Exception) {
            null
        }
    }

    fun speech(context: Context, id: Long): ByteArray? {
        val token = AppConfig.widgetToken(context) ?: return null
        var conn: HttpURLConnection? = null
        return try {
            conn = open("$PATH/$id/speech", token, "GET", SPEECH_READ_MS)
            if (conn.responseCode == 200) conn.inputStream.use { it.readBytes() } else null
        } catch (e: Exception) {
            null
        } finally {
            conn?.disconnect()
        }
    }

    private fun post(context: Context, path: String, body: JSONObject = JSONObject()): VoiceOrder? {
        val token = AppConfig.widgetToken(context) ?: return null
        var conn: HttpURLConnection? = null
        return try {
            conn = open(path, token, "POST", READ_MS)
            conn.doOutput = true
            conn.setRequestProperty("Content-Type", "application/json")
            conn.outputStream.use { it.write(body.toString().toByteArray()) }
            answer(conn)
        } catch (e: Exception) {
            null
        } finally {
            conn?.disconnect()
        }
    }

    private fun answer(conn: HttpURLConnection): VoiceOrder? {
        if (conn.responseCode !in 200..299) return null
        val text = conn.inputStream.bufferedReader().use { it.readText() }
        return VoiceOrder.parse(JSONObject(text).optJSONObject("data"))
    }

    private fun upload(context: Context, path: String, sound: File, fields: Map<String, String>): Reply {
        val token = AppConfig.widgetToken(context) ?: return Reply(401, null)
        var conn: HttpURLConnection? = null
        return try {
            conn = open(path, token, "POST", READ_MS)
            conn.doOutput = true
            conn.setRequestProperty("Content-Type", "multipart/form-data; boundary=$BOUNDARY")
            val head = StringBuilder()
            fields.forEach { (name, value) ->
                head.append("--$BOUNDARY\r\nContent-Disposition: form-data; name=\"$name\"\r\n\r\n$value\r\n")
            }
            head.append("--$BOUNDARY\r\nContent-Disposition: form-data; name=\"audio\"; filename=\"${sound.name}\"\r\nContent-Type: audio/aac\r\n\r\n")
            val start = head.toString().toByteArray(Charsets.UTF_8)
            val end = "\r\n--$BOUNDARY--\r\n".toByteArray(Charsets.UTF_8)
            conn.setFixedLengthStreamingMode(start.size + sound.length() + end.size)
            DataOutputStream(conn.outputStream.buffered()).use { out ->
                out.write(start)
                sound.inputStream().use { it.copyTo(out) }
                out.write(end)
            }
            Reply(conn.responseCode, answer(conn))
        } catch (e: Exception) {
            Reply(OFFLINE, null)
        } finally {
            conn?.disconnect()
        }
    }

    private fun open(path: String, token: String, method: String, readMs: Int): HttpURLConnection =
        (URL(AppConfig.BASE_API + path).openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = CONNECT_MS
            readTimeout = readMs
            setRequestProperty("Authorization", "Bearer $token")
            setRequestProperty("Accept", "application/json")
        }

    private const val SPEECH_READ_MS = 7_000
    private const val BOUNDARY = "hf-voice-order-7d3c1a"
}
