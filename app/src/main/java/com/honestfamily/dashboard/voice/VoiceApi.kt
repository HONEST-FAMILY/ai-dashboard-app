package com.honestfamily.dashboard.voice

import android.app.KeyguardManager
import android.content.Context
import android.os.SystemClock
import android.util.Log
import com.honestfamily.dashboard.Api
import com.honestfamily.dashboard.AppConfig
import com.honestfamily.dashboard.ReminderScheduler
import com.honestfamily.dashboard.look.LookFile
import com.honestfamily.dashboard.look.PhoneLook
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedOutputStream
import java.io.DataOutputStream
import java.io.File
import java.io.IOException
import java.io.OutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Callable
import java.util.concurrent.Executors
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit

object VoiceApi {
    const val OFFLINE = -1
    const val SIGNED_OUT = 401
    const val UNREADABLE = 422
    const val NO_FILE = 0
    private const val ORDERS = "/voice/orders"
    private const val TURNS = "/voice/turns"
    private const val CHANGES = "/voice/changes"
    private const val LISTENING = "/voice/listening"
    private const val CONNECT_MS = 8_000
    private const val READ_MS = 60_000
    private const val BUTTON_READ_MS = 8_000
    private const val SPEECH_READ_MS = 8_000
    private const val HUNG_MS = 5_000L
    private const val AGAIN_MS = 1_200L
    private const val LOOK_MS = 8_000L
    private const val GIVE_UP_MS = 75_000L
    private const val FILE_READ_MS = 3 * 60_000
    private const val CHUNK = 64 * 1024
    private const val BOUNDARY = "hf-voice-order-7d3c1a"
    private val MOVED = setOf("added", "changed", "cancelled", "change")

    private val attempts = Executors.newCachedThreadPool()

    class Attention(screen: Boolean, ears: Boolean) {
        val fields = mapOf("screen" to if (screen) "on" else "off", "ears" to if (ears) "1" else "0")
    }

    class Reply(val code: Int, val turn: VoiceTurn?, val limit: Limit? = null, val why: String? = null) {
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
        ) + phone(context, stored) + now?.fields.orEmpty() + stored.voice?.fields.orEmpty()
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
        ) + phone(context, stored) + now.fields
        return twice { upload(context, "$CHANGES/$change/reply", stored.sound, fields) }
    }

    private fun phone(context: Context, stored: StoredOrder): Map<String, String?> = mapOf(
        "phone" to try {
            PhoneLook.field(context)
        } catch (e: Exception) {
            null
        },
        "locked" to stored.locked?.let { if (it) "1" else "0" },
    )

    fun settled(context: Context, first: Reply, limitMs: Long, stopped: () -> Boolean = { false }, looked: () -> Unit = {}): Reply =
        Settle(
            SystemClock::elapsedRealtime,
            SystemClock::sleep,
            { turn(context, it) },
            { found(context, it, stopped, looked) },
            stopped,
            looked,
        ).run(first, limitMs)

    private fun found(context: Context, turn: VoiceTurn, stopped: () -> Boolean, looked: () -> Unit): Reply? {
        val look = turn.look ?: JSONObject()
        val began = SystemClock.elapsedRealtime()
        val locked = (context.getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager).isKeyguardLocked
        val seen = try {
            attempts.submit(Callable { PhoneLook.answer(context, look, locked) }).get(LOOK_MS, TimeUnit.MILLISECONDS)
        } catch (e: Exception) {
            null
        }
        val asks = look.optJSONArray("asks") ?: JSONArray()
        ListenLog.look(context, turn.id, asks, SystemClock.elapsedRealtime() - began, seen?.log)
        if (stopped()) return null
        looked()
        val fields = mapOf("data" to (seen?.data ?: unfound(look, asks, locked)).toString())
        val files = seen?.files.orEmpty()
        val work = { turnOf(context, stream(context, "$TURNS/${turn.id}/found", fields, files, READ_MS, stopped, ::answer)) }
        if (files.isEmpty()) return twice(work)
        val first = work()
        if (!first.offline || stopped()) return first
        SystemClock.sleep(AGAIN_MS)
        return work()
    }

    private fun unfound(look: JSONObject, asks: JSONArray, locked: Boolean): JSONObject {
        val answers = JSONArray()
        for (at in 0 until asks.length()) {
            answers.put(JSONObject().put("id", asks.optJSONObject(at)?.optString("id")).put("status", "failed"))
        }
        return JSONObject().put("key", look.optString("key")).put("locked", if (locked) 1 else 0).put("answers", answers)
    }

    fun attach(context: Context, file: TurnFile, source: LookFile, stopped: () -> Boolean): Int {
        val readable = try {
            source.open().use { true }
        } catch (e: Exception) {
            false
        }
        if (!readable) return NO_FILE
        val fields = mapOf("key" to file.key, "ref" to file.ref, "name" to source.name, "mime" to source.mime)
        return stream(context, file.to, fields, mapOf("file" to source), FILE_READ_MS, stopped) { Answer(it.responseCode, null) }.code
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

    private class Answer(val code: Int, val data: JSONObject?, val limit: Limit? = null, val why: String? = null)

    private fun turnOf(context: Context, answer: Answer): Reply =
        Reply(answer.code, took(context, VoiceTurn.parse(answer.data)), answer.limit, answer.why)

    private fun took(context: Context, turn: VoiceTurn?): VoiceTurn? {
        if (turn != null && turn.kind in MOVED) ReminderScheduler.sync(context)
        turn?.send?.forEach { SendWorker.schedule(context, it, turn.order?.issueUrl) }
        return turn
    }

    private fun twice(work: () -> Reply): Reply {
        val replies = LinkedBlockingQueue<Reply>()
        val attempt = Runnable { replies.add(work()) }
        attempts.execute(attempt)
        val first = replies.poll(HUNG_MS, TimeUnit.MILLISECONDS)
        if (first?.offline == false) return first
        if (first != null) SystemClock.sleep(AGAIN_MS)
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
        Answer(code, null, Limit.of(body), body.text("message").takeIf { code == UNREADABLE })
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

    private fun stream(
        context: Context,
        path: String,
        fields: Map<String, String>,
        files: Map<String, LookFile>,
        readMs: Int,
        stopped: () -> Boolean,
        read: (HttpURLConnection) -> Answer,
    ): Answer {
        val token = AppConfig.widgetToken(context) ?: return Answer(SIGNED_OUT, null)
        if (stopped()) return Answer(OFFLINE, null)
        var conn: HttpURLConnection? = null
        return try {
            conn = open(path, token, "POST", readMs)
            conn.doOutput = true
            conn.setRequestProperty("Content-Type", "multipart/form-data; boundary=$BOUNDARY")
            conn.setChunkedStreamingMode(CHUNK)
            val out = BufferedOutputStream(conn.outputStream, CHUNK)
            try {
                fields.forEach { (name, value) ->
                    out.write("--$BOUNDARY\r\nContent-Disposition: form-data; name=\"$name\"\r\n\r\n$value\r\n".toByteArray())
                }
                files.forEach { (name, file) ->
                    val called = file.name.filter { it !in "\"\\\r\n" }
                    out.write("--$BOUNDARY\r\nContent-Disposition: form-data; name=\"$name\"; filename=\"$called\"\r\n".toByteArray())
                    out.write("Content-Type: ${file.mime.ifBlank { "application/octet-stream" }}\r\n\r\n".toByteArray())
                    pour(file, out, stopped)
                    out.write("\r\n".toByteArray())
                }
                out.write("--$BOUNDARY--\r\n".toByteArray())
                out.close()
            } catch (e: IOException) {
                Log.w("HonestVoice", "upload", e)
            }
            read(conn)
        } catch (e: Exception) {
            Answer(OFFLINE, null)
        } finally {
            conn?.disconnect()
        }
    }

    private fun pour(file: LookFile, out: OutputStream, stopped: () -> Boolean) {
        val part = ByteArray(CHUNK)
        val from = try {
            file.open()
        } catch (e: IOException) {
            throw IllegalStateException(e)
        }
        from.use {
            while (true) {
                check(!stopped())
                val count = try {
                    from.read(part)
                } catch (e: IOException) {
                    throw IllegalStateException(e)
                }
                if (count < 0) return
                out.write(part, 0, count)
            }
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
