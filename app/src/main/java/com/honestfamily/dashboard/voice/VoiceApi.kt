package com.honestfamily.dashboard.voice

import android.content.Context
import android.os.SystemClock
import com.honestfamily.dashboard.Api
import com.honestfamily.dashboard.AppConfig
import com.honestfamily.dashboard.ReminderScheduler
import org.json.JSONArray
import org.json.JSONObject
import java.io.DataOutputStream
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executors
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit

object VoiceApi {
    const val OFFLINE = -1
    const val SIGNED_OUT = 401
    const val UNREADABLE = 422
    private const val ORDERS = "/voice/orders"
    private const val TURNS = "/voice/turns"
    private const val CHANGES = "/voice/changes"
    private const val LISTENING = "/voice/listening"
    private const val CONNECT_MS = 8_000
    private const val READ_MS = 60_000
    private const val BUTTON_READ_MS = 8_000
    private const val SPEECH_READ_MS = 8_000
    private const val HUNG_MS = 5_000L
    private const val GIVE_UP_MS = 75_000L
    private const val LOOK_AGAIN_MS = 1_500L
    private const val BOUNDARY = "hf-voice-order-7d3c1a"
    private val MOVED = setOf("added", "changed", "cancelled", "change")
    private const val LIMITED = "회사 AI 사용 한도가 차서 지금은 답할 수 없어요. 한도가 풀리면 다시 돼요."

    private val attempts = Executors.newCachedThreadPool()

    class Attention(screen: Boolean, ears: Boolean) {
        val fields = mapOf("screen" to if (screen) "on" else "off", "ears" to if (ears) "1" else "0")
    }

    class Reply(val code: Int, val turn: VoiceTurn?, val limit: String? = null, val why: String? = null) {
        val offline: Boolean get() = code == OFFLINE
        val unreadable: Boolean get() = code == UNREADABLE
        val signedOut: Boolean get() = code == SIGNED_OUT
    }

    fun send(context: Context, stored: StoredOrder, now: Attention?): Reply {
        val fields = mapOf(
            "client_id" to stored.clientId,
            "talk_id" to stored.talkId,
            "spoken_at" to stored.spokenAt,
            "trigger" to stored.trigger,
            "cut" to if (stored.cut) "1" else "0",
            "late" to if (now == null) "1" else "0",
            "learned" to if (VoiceProfile.learned(context)) "1" else "0",
            "alarms" to if (ReminderScheduler.rings(context)) "1" else "0",
        ) + now?.fields.orEmpty() + stored.voice?.fields.orEmpty()
        return twice { upload(context, TURNS, stored.sound, fields) }
    }

    fun reply(context: Context, change: Long, stored: StoredOrder, voice: Likeness, mic: Mic, now: Attention): Reply {
        val fields = mapOf(
            "client_id" to stored.clientId,
            "talk_id" to stored.talkId,
            "spoken_at" to stored.spokenAt,
            "match" to voice.match?.toString(),
            "match_ms" to voice.ms.toString(),
            "own_match" to voice.own?.toString(),
            "learned" to if (voice.learned) "1" else "0",
            "alarms" to if (ReminderScheduler.rings(context)) "1" else "0",
            "asker_match" to voice.asker?.toString(),
            "asker_ms" to voice.askerMs?.toString(),
            "loud" to voice.loud?.toString(),
            "mic" to mic.key,
        ) + now.fields
        return twice { upload(context, "$CHANGES/$change/reply", stored.sound, fields) }
    }

    fun settled(context: Context, first: Reply, limitMs: Long): Reply {
        var reply = first
        val until = SystemClock.elapsedRealtime() + limitMs
        while (SystemClock.elapsedRealtime() < until) {
            val waiting = reply.turn?.takeIf { it.thinking } ?: break
            SystemClock.sleep(LOOK_AGAIN_MS)
            turn(context, waiting.id)?.let { reply = Reply(200, it) }
        }
        return reply
    }

    fun turn(context: Context, id: Long): VoiceTurn? {
        val token = AppConfig.widgetToken(context) ?: return null
        val body = Api.get("$TURNS/$id", token) ?: return null
        return try {
            took(context, VoiceTurn.parse(JSONObject(body).optJSONObject("data")))
        } catch (e: Exception) {
            null
        }
    }

    fun turns(context: Context): List<VoiceTurn>? = list(context, TURNS) { VoiceTurn.parse(it) }

    fun orders(context: Context): List<VoiceOrder>? = list(context, ORDERS) { VoiceOrder.parse(it) }

    fun forget(context: Context, clientId: String): Reply =
        turnOf(context, post(context, "$TURNS/cancel", JSONObject().put("client_id", clientId), READ_MS))

    fun press(context: Context, press: Press, listen: Boolean): Reply {
        val body = JSONObject().put("code", press.code)
        if (listen) body.put("listen", 1)
        return turnOf(context, post(context, "$CHANGES/${press.id}/${press.act.path}", body, BUTTON_READ_MS))
    }

    fun start(context: Context, order: Long): VoiceOrder? =
        VoiceOrder.parse(post(context, "$ORDERS/$order/start", JSONObject(), READ_MS).data)

    fun cancel(context: Context, order: Long): VoiceOrder? =
        VoiceOrder.parse(post(context, "$ORDERS/$order/cancel", JSONObject(), READ_MS).data)?.let { it.copy(refused = !it.cancelled) }

    fun listening(context: Context, body: JSONObject): Boolean {
        val code = post(context, LISTENING, body, READ_MS).code
        return code in 200..299 || code == UNREADABLE
    }

    fun spoken(context: Context, order: Long): ByteArray? {
        val token = AppConfig.widgetToken(context) ?: return null
        var conn: HttpURLConnection? = null
        return try {
            conn = open("$ORDERS/$order/speech", token, "GET", SPEECH_READ_MS)
            if (conn.responseCode == 200) conn.inputStream.use { it.readBytes() } else null
        } catch (e: Exception) {
            null
        } finally {
            conn?.disconnect()
        }
    }

    fun speech(context: Context, turn: Long, feed: SpeechFeed, part: String?, stopped: () -> Boolean) {
        val token = AppConfig.widgetToken(context)
        var conn: HttpURLConnection? = null
        var whole = false
        try {
            if (token == null) return
            conn = open("$TURNS/$turn/speech${part?.let { "?part=$it" }.orEmpty()}", token, "GET", SPEECH_READ_MS)
            conn.setRequestProperty("Accept", "audio/l16")
            if (conn.responseCode != 200) return
            conn.inputStream.use { sound ->
                val part = ByteArray(4_096)
                while (!stopped()) {
                    val count = sound.read(part)
                    if (count < 0) {
                        whole = true
                        break
                    }
                    feed.put(part, count)
                }
            }
        } catch (e: Exception) {
        } finally {
            feed.end(whole)
            conn?.disconnect()
        }
    }

    private class Answer(val code: Int, val data: JSONObject?, val limit: String? = null, val why: String? = null)

    private fun turnOf(context: Context, answer: Answer): Reply =
        Reply(answer.code, took(context, VoiceTurn.parse(answer.data)), answer.limit, answer.why)

    private fun took(context: Context, turn: VoiceTurn?): VoiceTurn? {
        if (turn != null && turn.kind in MOVED) ReminderScheduler.sync(context)
        return turn
    }

    private fun twice(work: () -> Reply): Reply {
        val replies = LinkedBlockingQueue<Reply>()
        val attempt = Runnable { replies.add(work()) }
        attempts.execute(attempt)
        val first = replies.poll(HUNG_MS, TimeUnit.MILLISECONDS)
        if (first?.offline == false) return first
        if (first != null) SystemClock.sleep(1_200)
        attempts.execute(attempt)
        val next = replies.poll(GIVE_UP_MS, TimeUnit.MILLISECONDS) ?: return Reply(OFFLINE, null)
        val busy = next.turn?.thinking == true
        if (first != null || !(next.offline || busy)) return next
        return replies.poll(if (busy) HUNG_MS else GIVE_UP_MS, TimeUnit.MILLISECONDS)?.takeIf { !it.offline } ?: next
    }

    private fun <T> list(context: Context, path: String, read: (JSONObject?) -> T?): List<T>? {
        val token = AppConfig.widgetToken(context) ?: return null
        val body = Api.get(path, token) ?: return null
        return try {
            val rows = JSONObject(body).optJSONArray("data") ?: JSONArray()
            (0 until rows.length()).mapNotNull { read(rows.optJSONObject(it)) }
        } catch (e: Exception) {
            null
        }
    }

    private fun post(context: Context, path: String, body: JSONObject, readMs: Int): Answer {
        val token = AppConfig.widgetToken(context) ?: return Answer(SIGNED_OUT, null)
        var conn: HttpURLConnection? = null
        return try {
            conn = open(path, token, "POST", readMs)
            conn.doOutput = true
            conn.setRequestProperty("Content-Type", "application/json")
            conn.outputStream.use { it.write(body.toString().toByteArray()) }
            answer(conn)
        } catch (e: Exception) {
            Answer(OFFLINE, null)
        } finally {
            conn?.disconnect()
        }
    }

    private fun answer(conn: HttpURLConnection): Answer {
        val code = conn.responseCode
        if (code !in 200..299) return refusal(code, conn)
        val text = conn.inputStream.bufferedReader().use { it.readText() }
        return Answer(code, JSONObject(text).optJSONObject("data"))
    }

    private fun refusal(code: Int, conn: HttpURLConnection): Answer = try {
        val body = JSONObject(conn.errorStream.bufferedReader().use { it.readText() })
        val why = body.text("message")
        Answer(code, null, if (body.text("reason") == "limit") why ?: LIMITED else null, why.takeIf { code == UNREADABLE })
    } catch (e: Exception) {
        Answer(code, null)
    }

    private fun upload(context: Context, path: String, sound: File, fields: Map<String, String?>): Reply {
        val token = AppConfig.widgetToken(context) ?: return Reply(SIGNED_OUT, null)
        var conn: HttpURLConnection? = null
        return try {
            conn = open(path, token, "POST", READ_MS)
            conn.doOutput = true
            conn.setRequestProperty("Content-Type", "multipart/form-data; boundary=$BOUNDARY")
            val head = StringBuilder()
            fields.forEach { (name, value) ->
                if (value != null) {
                    head.append("--$BOUNDARY\r\nContent-Disposition: form-data; name=\"$name\"\r\n\r\n$value\r\n")
                }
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
            turnOf(context, answer(conn))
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
}
