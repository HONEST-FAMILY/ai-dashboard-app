package com.honestfamily.dashboard.voice

import android.app.KeyguardManager
import android.content.Context
import android.net.Uri
import android.os.SystemClock
import android.util.Log
import com.honestfamily.dashboard.Api
import com.honestfamily.dashboard.AppConfig
import com.honestfamily.dashboard.ReminderScheduler
import com.honestfamily.dashboard.act.Did
import com.honestfamily.dashboard.look.LookFile
import com.honestfamily.dashboard.look.PhoneLook
import com.honestfamily.dashboard.watch.WatchCall
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedOutputStream
import java.io.ByteArrayOutputStream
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
    private const val GONE = 409
    private const val ORDERS = "/voice/orders"
    private const val TURNS = "/voice/turns"
    private const val CHANGES = "/voice/changes"
    private const val LISTENING = "/voice/listening"
    private const val MISSING = "pieces"
    private const val WARM = "/robots.txt"
    private const val CONNECT_MS = 8_000
    private const val READ_MS = 60_000
    private const val BUTTON_READ_MS = 8_000
    private const val SPEECH_READ_MS = 8_000
    private const val QUICK_READ_MS = 4_000
    private const val SENT_MS = 3_000L
    private const val HUNG_MS = 5_000L
    private const val AGAIN_MS = 1_200L
    private const val LOOK_MS = 8_000L
    private const val GIVE_UP_MS = 75_000L
    private const val FILE_READ_MS = 3 * 60_000
    private const val CHUNK = 64 * 1024
    private const val BOUNDARY = "hf-voice-order-7d3c1a"
    private val MOVED = setOf("added", "changed", "cancelled", "change")

    private val attempts = Executors.newCachedThreadPool()

    @Volatile
    var quick = false
        private set

    class Attention(screen: Boolean, val ears: Boolean) {
        val streamed = mapOf("stream" to "1", "ears" to if (ears) "1" else "0")
        val fields = streamed + ("screen" to if (screen) "on" else "off")
    }

    class Reply(
        val code: Int,
        val turn: VoiceTurn?,
        val limit: Limit? = null,
        val why: String? = null,
        val reason: String? = null,
        val feed: SpeechFeed? = null,
    ) {
        val offline: Boolean get() = code == OFFLINE
        val unreadable: Boolean get() = code == UNREADABLE
        val signedOut: Boolean get() = code == SIGNED_OUT
        val lost: Boolean get() = turn == null && limit == null && !unreadable && !signedOut
    }

    fun moves(context: Context, version: String): JSONObject? {
        attempts.execute { visit(context) }
        val answer = get(context, "/voice/moves?version=${Uri.encode(version)}")
        if (answer.code != OFFLINE) quick = answer.code == 200
        return answer.data
    }

    fun send(context: Context, stored: StoredOrder, now: Attention?, more: Map<String, String> = emptyMap(), parts: Parts? = null): Reply {
        val fields = asking(context, stored, now, more)
        val sound = parts ?: whole(stored)
        return twice { come -> ask(context, TURNS, stored.sound.name, sound, fields, null, come) }
    }

    fun early(context: Context, stored: StoredOrder, now: Attention, more: Map<String, String>, parts: Parts, line: Early) {
        val fields = asking(context, stored, now, more) + mapOf("early" to "1")
        attempts.execute { ask(context, TURNS, stored.sound.name, parts, fields, line, line::come) }
    }

    fun sure(context: Context, stored: StoredOrder, now: Attention, line: Early): Boolean {
        line.awaitSent(SENT_MS)
        val body = JSONObject().put("client_id", stored.clientId)
            .put("cut", if (stored.cut) 1 else 0)
            .put("learned", if (VoiceProfile.learned(context)) 1 else 0)
        (now.fields - "stream" + stored.voice?.fields.orEmpty()).forEach { (name, value) -> body.put(name, value) }
        val answer = post(context, "$TURNS/sure", body, QUICK_READ_MS)
        val last = if (answer.code == OFFLINE) post(context, "$TURNS/sure", body, QUICK_READ_MS) else answer
        return last.code in 200..299 && last.data?.optBoolean("kept", true) != false
    }

    fun drop(context: Context, line: Early) {
        attempts.execute {
            post(context, "$TURNS/drop", JSONObject().put("client_id", line.clientId), QUICK_READ_MS)
            line.drop()
        }
    }

    fun piece(context: Context, soundId: String, number: Int, piece: ByteArray): Boolean {
        var kept = false
        upload(context, "/voice/pieces", "piece", "$soundId.aac", piece, mapOf("sound_id" to soundId, "n" to number.toString()), QUICK_READ_MS, null) {
            kept = it.code in 200..299
        }
        return kept
    }

    private fun asking(context: Context, stored: StoredOrder, now: Attention?, more: Map<String, String>): Map<String, String?> = mapOf(
        "client_id" to stored.clientId,
        "talk_id" to stored.talkId,
        "spoken_at" to stored.spokenAt,
        "trigger" to stored.trigger,
        "cut" to if (stored.cut) "1" else "0",
        "late" to if (now == null) "1" else "0",
        "learned" to if (VoiceProfile.learned(context)) "1" else "0",
        "alarms" to if (ReminderScheduler.rings(context)) "1" else "0",
    ) + phone(context, stored) + now?.fields.orEmpty() + stored.voice?.fields.orEmpty() + more

    private fun whole(stored: StoredOrder): Parts = stored.sound.let { file -> Parts(null, 0, file.takeIf { it.exists() }?.readBytes() ?: ByteArray(0)) }

    private fun ask(
        context: Context,
        path: String,
        name: String,
        parts: Parts,
        fields: Map<String, String?>,
        line: Early?,
        come: (Reply) -> Unit,
    ) {
        if (parts.soundId != null) {
            var missing = false
            val sent = fields + mapOf("sound_id" to parts.soundId, "pieces" to parts.count.toString())
            upload(context, path, "audio", name, parts.rest, sent, READ_MS, line) {
                missing = it.code == GONE && it.reason == MISSING
                if (!missing) come(it)
            }
            if (!missing) return
        }
        upload(context, path, "audio", name, parts.whole(), fields, READ_MS, line, come)
    }

    fun reply(context: Context, change: Long, stored: StoredOrder, voice: Likeness, mic: Mic, now: Attention, more: Map<String, String> = emptyMap()): Reply {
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
        ) + phone(context, stored) + now.fields + more
        val sound = whole(stored)
        return twice { come -> ask(context, "$CHANGES/$change/reply", stored.sound.name, sound, fields, null, come) }
    }

    private fun phone(context: Context, stored: StoredOrder): Map<String, String?> = mapOf(
        "phone" to try {
            PhoneLook.field(context)
        } catch (e: Exception) {
            null
        },
        "locked" to stored.locked?.let { if (it) "1" else "0" },
    )

    fun settled(
        context: Context,
        first: Reply,
        limitMs: Long,
        now: Attention? = null,
        stopped: () -> Boolean = { false },
        looked: () -> Unit = {},
    ): Reply =
        Settle(
            SystemClock::elapsedRealtime,
            SystemClock::sleep,
            { turn(context, it) },
            { found(context, it, now, stopped, looked) },
            stopped,
            looked,
        ).run(first, limitMs)

    private fun found(context: Context, turn: VoiceTurn, now: Attention?, stopped: () -> Boolean, looked: () -> Unit): Reply? {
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
        val fields = mapOf("data" to (seen?.data ?: unfound(look, asks, locked)).toString()) + now?.streamed.orEmpty()
        val files = seen?.files.orEmpty()
        val work: ((Reply) -> Unit) -> Unit = { come -> found(context, turn.id, fields, files, stopped, come) }
        if (files.isEmpty()) return twice(work)
        val first = once(work)
        if (!first.offline || stopped()) return first
        SystemClock.sleep(AGAIN_MS)
        return once(work)
    }

    private fun found(
        context: Context,
        turn: Long,
        fields: Map<String, String>,
        files: Map<String, LookFile>,
        stopped: () -> Boolean,
        come: (Reply) -> Unit,
    ) {
        var answered = false
        val code = stream(context, "$TURNS/$turn/found", fields, files, READ_MS, stopped) { conn ->
            told(context, conn) {
                answered = true
                come(it)
            }
        }
        if (!answered) come(Reply(if (code == SIGNED_OUT) code else OFFLINE, null))
    }

    private fun once(work: ((Reply) -> Unit) -> Unit): Reply {
        val replies = LinkedBlockingQueue<Reply>()
        attempts.execute { work(replies::add) }
        return replies.take()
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
        return stream(context, file.to, fields, mapOf("file" to source), FILE_READ_MS, stopped) { conn ->
            (if (conn.responseCode < 400) conn.inputStream else conn.errorStream)?.use { it.readBytes() }
        }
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

    fun did(context: Context, turn: Long, key: String, did: List<Did>): Told {
        val acts = JSONArray()
        did.forEach { acts.put(JSONObject().put("try", it.tried).put("result", it.result).put("ms", it.ms)) }
        return Told.parse(post(context, "$TURNS/$turn/did", JSONObject().put("key", key).put("acts", acts), BUTTON_READ_MS).data)
    }

    fun spoken(context: Context, order: Long): ByteArray? {
        val token = AppConfig.widgetToken(context) ?: return null
        var conn: HttpURLConnection? = null
        return try {
            conn = open("$ORDERS/$order/speech", token, "GET", SPEECH_READ_MS)
            if (conn.responseCode == 200) conn.inputStream.use { it.readBytes() } else null.also { conn.disconnect() }
        } catch (e: Exception) {
            conn?.disconnect()
            null
        }
    }

    fun speech(context: Context, turn: Long, feed: SpeechFeed, part: String?) = sound(context, feed) { token ->
        open("$TURNS/$turn/speech${part?.let { "?part=$it" }.orEmpty()}", token, "GET", SPEECH_READ_MS)
    }

    fun say(context: Context, words: String, feed: SpeechFeed) = sound(context, feed) { token ->
        open("/voice/say", token, "POST", SPEECH_READ_MS).also { conn ->
            conn.doOutput = true
            conn.setRequestProperty("Content-Type", "application/json")
            conn.outputStream.use { it.write(JSONObject().put("text", words).toString().toByteArray()) }
        }
    }

    private fun sound(context: Context, feed: SpeechFeed, ask: (String) -> HttpURLConnection) {
        val token = AppConfig.widgetToken(context)
        var conn: HttpURLConnection? = null
        try {
            if (token == null) return
            conn = ask(token)
            if (conn.responseCode == 200) conn.inputStream.use { TalkStream(it).pour(feed) }
        } catch (e: Exception) {
        } finally {
            feed.end(false)
            if (!feed.whole) conn?.disconnect()
        }
    }

    private class Answer(val code: Int, val data: JSONObject?, val limit: Limit? = null, val why: String? = null, val reason: String? = null)

    private fun turnOf(context: Context, answer: Answer, feed: SpeechFeed? = null): Reply =
        Reply(answer.code, took(context, VoiceTurn.parse(answer.data)), answer.limit, answer.why, answer.reason, feed)

    private fun told(context: Context, conn: HttpURLConnection, come: (Reply) -> Unit) {
        val code = conn.responseCode
        if (code !in 200..299 || conn.contentType?.startsWith(TalkStream.TYPE) != true) {
            come(turnOf(context, answer(conn)))
            return
        }
        conn.inputStream.use { sound ->
            val stream = TalkStream(sound)
            val data = JSONObject(stream.line()).optJSONObject("data")
            val feed = SpeechFeed()
            come(turnOf(context, Answer(code, data), feed.takeIf { data?.optBoolean("voice") == true }))
            stream.pour(feed)
        }
    }

    private fun took(context: Context, turn: VoiceTurn?): VoiceTurn? {
        if (turn != null && turn.kind in MOVED) {
            ReminderScheduler.sync(context)
            WatchCall.changed(context)
        }
        turn?.send?.forEach { SendWorker.schedule(context, it, turn.order?.issueUrl) }
        return turn
    }

    private fun twice(work: ((Reply) -> Unit) -> Unit): Reply {
        val replies = LinkedBlockingQueue<Reply>()
        val attempt = Runnable { work(replies::add) }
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

    private fun get(context: Context, path: String): Answer = request(context, path, "GET", QUICK_READ_MS) { }

    private fun post(context: Context, path: String, body: JSONObject, readMs: Int): Answer = request(context, path, "POST", readMs) { conn ->
        conn.doOutput = true
        conn.setRequestProperty("Content-Type", "application/json")
        conn.outputStream.use { it.write(body.toString().toByteArray()) }
    }

    private fun request(context: Context, path: String, method: String, readMs: Int, say: (HttpURLConnection) -> Unit): Answer {
        val token = AppConfig.widgetToken(context) ?: return Answer(SIGNED_OUT, null)
        var conn: HttpURLConnection? = null
        return try {
            conn = open(path, token, method, readMs)
            say(conn)
            answer(conn)
        } catch (e: Exception) {
            conn?.disconnect()
            Answer(OFFLINE, null)
        }
    }

    private fun visit(context: Context) {
        val token = AppConfig.widgetToken(context) ?: return
        var conn: HttpURLConnection? = null
        try {
            conn = open(WARM, token, "GET", QUICK_READ_MS)
            (if (conn.responseCode < 400) conn.inputStream else conn.errorStream)?.use { it.readBytes() }
        } catch (e: Exception) {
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
        Answer(code, null, Limit.of(body), body.text("message").takeIf { code == UNREADABLE }, body.text("reason"))
    } catch (e: Exception) {
        conn.disconnect()
        Answer(code, null)
    }

    private fun upload(
        context: Context,
        path: String,
        part: String,
        name: String,
        sound: ByteArray,
        fields: Map<String, String?>,
        readMs: Int,
        line: Early?,
        come: (Reply) -> Unit,
    ) {
        val token = AppConfig.widgetToken(context) ?: return come(Reply(SIGNED_OUT, null))
        var conn: HttpURLConnection? = null
        var answered = false
        try {
            val body = ByteArrayOutputStream(sound.size + 4_096)
            fields.forEach { (name, value) ->
                if (value != null) body.write("--$BOUNDARY\r\nContent-Disposition: form-data; name=\"$name\"\r\n\r\n$value\r\n".toByteArray())
            }
            if (sound.isNotEmpty()) {
                body.write("--$BOUNDARY\r\nContent-Disposition: form-data; name=\"$part\"; filename=\"$name\"\r\nContent-Type: audio/aac\r\n\r\n".toByteArray())
                body.write(sound)
                body.write("\r\n".toByteArray())
            }
            body.write("--$BOUNDARY--\r\n".toByteArray())
            conn = open(path, token, "POST", readMs)
            conn.doOutput = true
            conn.setRequestProperty("Content-Type", "multipart/form-data; boundary=$BOUNDARY")
            conn.setRequestProperty("Accept-Encoding", "identity")
            if (line != null) conn.setFixedLengthStreamingMode(body.size())
            line?.closeBy(conn::disconnect)
            conn.outputStream.use { body.writeTo(it) }
            line?.sent()
            told(context, conn) {
                answered = true
                come(it)
            }
        } catch (e: Exception) {
            conn?.disconnect()
            if (!answered) come(Reply(OFFLINE, null))
        }
    }

    private fun stream(
        context: Context,
        path: String,
        fields: Map<String, String>,
        files: Map<String, LookFile>,
        readMs: Int,
        stopped: () -> Boolean,
        read: (HttpURLConnection) -> Unit,
    ): Int {
        val token = AppConfig.widgetToken(context) ?: return SIGNED_OUT
        if (stopped()) return OFFLINE
        var conn: HttpURLConnection? = null
        var code = OFFLINE
        return try {
            conn = open(path, token, "POST", readMs)
            conn.doOutput = true
            conn.setRequestProperty("Accept-Encoding", "identity")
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
            code = conn.responseCode
            read(conn)
            code
        } catch (e: Exception) {
            conn?.disconnect()
            code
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
        (URL(if (path == WARM) AppConfig.BASE_API.removeSuffix("/api") + path else AppConfig.BASE_API + path).openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = CONNECT_MS
            readTimeout = readMs
            setRequestProperty("Authorization", "Bearer $token")
            setRequestProperty("Accept", "application/json")
        }
}
