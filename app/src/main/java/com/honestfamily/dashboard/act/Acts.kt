package com.honestfamily.dashboard.act

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioManager
import android.media.session.MediaController
import android.media.session.PlaybackState
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.telecom.TelecomManager
import android.telephony.TelephonyManager
import android.view.KeyEvent
import com.honestfamily.dashboard.voice.VoiceCenter
import org.json.JSONArray
import java.time.ZoneId
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.abs

class Acts private constructor(context: Context) : Doer {
    private val context = context.applicationContext
    private val audio = this.context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val home = HomeApps(this.context)
    private val players = Players(this.context)
    private val opener = Opener(this.context, home)
    private val notices = OpenNotices(this.context)
    private val line = Executors.newSingleThreadExecutor()
    private val care = Executors.newSingleThreadExecutor()
    private val newest = AtomicInteger()
    private var talking = VoiceCenter.talking
    private var endedAt = 0L

    val book: MoveBook = MoveBook.of(this.context)

    @Volatile
    var musicOn = talking
        private set

    init {
        Hush.watch()
        VoiceCenter.listen(::called)
        line.execute {
            book.version
            home.read()
        }
    }

    fun moves(): List<Move> = book.now(musicOn, Clocks.ringing(context).isNotEmpty(), ActAccess.titles(context))

    override fun run(turnId: Long?, doing: Doing, say: (String) -> Unit, done: (List<Did>) -> Unit) {
        val turn = newest.incrementAndGet()
        val before = musicOn
        opener.stir()
        line.execute {
            val did = try {
                steps(doing, turn, before, say)
            } catch (e: Exception) {
                doing.steps.map { Did(0, Results.FAILED, 0) }
            }
            done(did)
        }
    }

    override fun able(): Map<String, String> {
        val able = linkedMapOf("acts" to "1", "can" to ActAccess.can(context))
        val here = home.all().map { it.first }.toSet()
        able["apps"] = book.apps.filter { it.value in here }.keys.joinToString(",")
        players.all()?.let { players.main(it) }?.let { able["music_app"] = it.packageName }
        if (musicOn) able["music_on"] = "1"
        val clocks = Clocks.all(context)
        if (clocks.isNotEmpty()) able["clocks"] = clocks(clocks)
        refresh()
        return able
    }

    private fun clocks(rows: List<Clock>): String {
        val ringing = Clocks.ringing(context).map { it.id }.toSet()
        return JSONArray(rows.sortedBy { it.at }.take(MOST_CLOCKS).map { row -> row.json().apply { if (row.id in ringing) put("ringing", true) } }).toString()
    }

    @Synchronized
    private fun called() {
        val now = VoiceCenter.talking
        if (now == talking) return
        talking = now
        val at = SystemClock.elapsedRealtime()
        if (now) musicOn = players.sounding() || (musicOn && at - endedAt < RESUME_MS) else endedAt = at
        if (now) refresh()
    }

    private fun refresh() {
        if (home.stale) care.execute { home.read() }
    }

    private fun steps(doing: Doing, turn: Int, before: Boolean, say: (String) -> Unit): List<Did> {
        val until = SystemClock.elapsedRealtime() + doing.forMs
        val shown = doing.steps.any { step -> step.tries.any { it.name in DOORS } }
        val held = if (doing.unlocked && opener.locked) if (shown && !opener.free()) Results.LOCKED else wait(until, turn) else null
        var shut: String? = null
        var pressed: String? = null
        val did = doing.steps.map { step ->
            var last = Did(0, Results.FAILED, 0)
            var stuck: Did? = null
            for ((at, act) in step.tries.withIndex()) {
                if (stuck != null && act.name in DOORS) continue
                val began = SystemClock.elapsedRealtime()
                val result = when (act.name) {
                    in DOORS -> open(act, until, turn, held)
                    in MUSIC -> held ?: shut ?: attempt(act, say)
                    else -> held ?: attempt(act, say)
                }
                last = Did(at, result, SystemClock.elapsedRealtime() - began)
                if (act.name in DOORS && result in STUCK) stuck = last
                if (result != Results.OK) continue
                if (act.name in DOORS) pressed = null
                if (act.name in MUSIC) pressed = pressing(act)
                break
            }
            if (last.result != Results.OK) last = stuck ?: last
            if (last.result != Results.OK && step.tries.any { it.name in DOORS }) shut = last.result
            last
        }
        pressed?.let { key ->
            if (key in STOPS) musicOn = false
            care.execute { mend(key, before, turn) }
        }
        return did
    }

    @SuppressLint("MissingPermission")
    private fun attempt(act: Act, say: (String) -> Unit): String = try {
        when (act.name) {
            "key" -> key(act.json.text("key"))
            "session" -> session(act.json.text("app"), act.json.text("do"))
            "session_search" -> search(act.json.text("app"), act.json.text("query"))
            "volume" -> volume(number(act, "by"), number(act, "to"))
            "playing" -> playing(say)
            "timer" -> set(Clock.timer(act.json, System.currentTimeMillis()))
            "alarm" -> set(Clock.alarm(act.json, System.currentTimeMillis(), ZoneId.systemDefault()))
            "clock_stop", "timer_stop" -> stop(act)
            "call" -> call(act.json.text("number"))
            "say" -> speak(act.json.text("text"), say)
            "recipe", "recipe_end" -> Results.OK
            else -> Results.FAILED
        }
    } catch (e: SecurityException) {
        Results.NOT_ALLOWED
    } catch (e: Exception) {
        Results.FAILED
    }

    private fun open(act: Act, until: Long, turn: Int, held: String?): String = try {
        val door = opener.door(act)
        val late = held ?: if (opener.free() && opener.locked) wait(until, turn) else null
        when {
            door.refused != null -> door.refused
            !opener.free() -> Results.BLOCKED.also { notices.show(door) }
            late != null -> late.also { if (it == Results.TIMEOUT) notices.show(door) }
            else -> {
                notices.hide()
                opener.go(door)
            }
        }
    } catch (e: Exception) {
        Results.FAILED
    }

    private fun wait(until: Long, turn: Int): String? = when {
        opener.awaitUnlock(until) { turn != newest.get() } -> null
        turn == newest.get() -> Results.TIMEOUT
        else -> Results.LOCKED
    }

    private fun key(name: String): String {
        val code = KEYS[name] ?: return Results.FAILED
        val rows = players.all()
        val player = rows?.let { players.main(it) }
        if (player == null) {
            if (rows != null && name != "play") return Results.NO_SESSION
            players.press(code)
            return if (name != "play" || until(START_MS) { players.sounding() }) Results.OK else Results.NO_SESSION
        }
        return when (name) {
            "next", "previous" -> skip(player, name, code)
            "play" -> {
                players.press(code)
                if (until(REACT_MS) { players.going(player) || players.sounding() }) return Results.OK
                player.transportControls.play()
                if (until(START_MS) { players.going(player) || players.sounding() }) Results.OK else Results.NO_SESSION
            }
            else -> {
                players.press(code)
                if (!until(REACT_MS) { !players.going(player) }) player.transportControls.pause()
                Results.OK
            }
        }
    }

    private fun skip(player: MediaController, name: String, code: Int): String {
        val back = name == "previous"
        val before = players.mark(player)
        val changed = { players.mark(player).song != before.song }
        val reacted = { changed() || moved(player, before) }
        players.press(code)
        if (!until(REACT_MS, reacted)) {
            if (back) player.transportControls.skipToPrevious() else player.transportControls.skipToNext()
            if (!until(REACT_MS, reacted)) return Results.FAILED
        }
        if (until(if (back) SETTLED_MS else LATE_MS, changed)) return Results.OK
        if (!back) return Results.FAILED
        until(LATE_MS) { changed() || players.mark(player).state !in LOADING }
        if (changed()) return Results.OK
        players.press(code)
        until(REACT_MS, changed)
        return Results.OK
    }

    private fun moved(player: MediaController, before: Players.Mark): Boolean {
        val now = players.mark(player)
        return (now.state != before.state && now.state in LOADING + PlaybackState.STATE_PLAYING) || (before.at > RESTART_MS && now.at < before.at - RESTART_MS / 2)
    }

    private fun session(app: String, todo: String): String {
        val rows = players.all() ?: return Results.NOT_ALLOWED
        val player = (if (app.isEmpty()) players.main(rows) else players.main(rows.filter { it.packageName == app })) ?: return Results.NO_SESSION
        val controls = player.transportControls
        val before = players.mark(player)
        when (todo) {
            "next" -> controls.skipToNext()
            "previous" -> controls.skipToPrevious()
            "play" -> controls.play()
            "pause" -> controls.pause()
            "restart" -> {
                controls.seekTo(0)
                controls.play()
            }
            else -> return Results.FAILED
        }
        val done = when (todo) {
            "next" -> until(LATE_MS) { players.mark(player).song != before.song }
            "previous" -> until(LATE_MS) { players.mark(player).song != before.song || moved(player, before) }
            "pause" -> until(REACT_MS) { !players.going(player) }
            else -> until(START_MS) { players.going(player) }
        }
        return if (done) Results.OK else Results.FAILED
    }

    private fun search(app: String, query: String): String {
        val rows = players.all() ?: return Results.NOT_ALLOWED
        val player = players.main(rows.filter { it.packageName == app }) ?: return Results.NO_SESSION
        if (query.isEmpty()) return Results.FAILED
        val before = players.mark(player)
        player.transportControls.playFromSearch(query, Bundle())
        val started = until(SEARCH_MS) { players.going(player) && (players.mark(player).song != before.song || moved(player, before)) }
        return if (started) Results.OK else Results.FAILED
    }

    private fun volume(by: Int?, to: Int?): String {
        if (by == null && to == null) return Results.FAILED
        val low = audio.getStreamMinVolume(AudioManager.STREAM_MUSIC)
        val high = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
        val before = loudness()
        val aim = Loud.aim(before, low, high, by, to)
        if (aim == before) return Results.OK
        val step = if (aim > before) AudioManager.ADJUST_RAISE else AudioManager.ADJUST_LOWER
        audio.setStreamVolume(AudioManager.STREAM_MUSIC, aim, 0)
        if (until(VOLUME_MS) { loudness() != before }) return Results.OK
        repeat(abs(aim - before)) { audio.adjustStreamVolume(AudioManager.STREAM_MUSIC, step, 0) }
        if (until(VOLUME_MS) { loudness() != before }) return Results.OK
        val player = players.all()?.let { players.main(it) } ?: return Results.FAILED
        repeat(abs(aim - before)) { player.adjustVolume(step, 0) }
        return if (until(VOLUME_MS) { loudness() != before }) Results.OK else Results.FAILED
    }

    private fun loudness(): Int = audio.getStreamVolume(AudioManager.STREAM_MUSIC)

    private fun playing(say: (String) -> Unit): String {
        val rows = players.all() ?: return Results.NOT_ALLOWED
        val player = rows.firstOrNull { players.going(it) } ?: rows.firstOrNull { musicOn && players.title(it) != null } ?: return Results.NO_SESSION
        val words = SongWords.say(players.title(player), players.artist(player), player.packageName in VIDEO) ?: return Results.NO_SESSION
        say(words)
        return Results.OK
    }

    private fun set(clock: Clock?): String {
        if (clock == null) return Results.FAILED
        Clocks.set(context, clock)
        return Results.OK
    }

    private fun stop(act: Act): String {
        val id = act.json.text("id").ifEmpty { null }
        return if (Clocks.stop(context, id, act.json.optBoolean("all"))) Results.OK else Results.NO_SESSION
    }

    private fun call(text: String): String {
        val number = Dial.number(text) ?: return Results.FAILED
        if (Dial.refused(number) || urgent(number) || !ActAccess.calls(context)) return Results.NOT_ALLOWED
        (context.getSystemService(Context.TELECOM_SERVICE) as TelecomManager).placeCall(Uri.fromParts("tel", number, null), Bundle())
        return Results.OK
    }

    private fun speak(text: String, say: (String) -> Unit): String {
        if (text.isEmpty()) return Results.FAILED
        say(text)
        return Results.OK
    }

    private fun number(act: Act, name: String): Int? = if (act.json.has(name) && !act.json.isNull(name)) act.json.optInt(name) else null

    private fun urgent(number: String): Boolean = try {
        Build.VERSION.SDK_INT >= 29 && (context.getSystemService(Context.TELEPHONY_SERVICE) as TelephonyManager).isEmergencyNumber(number)
    } catch (e: Exception) {
        false
    }

    private fun pressing(act: Act): String = when (act.name) {
        "key" -> act.json.text("key")
        "session" -> act.json.text("do")
        else -> "play"
    }

    private fun mend(pressed: String, before: Boolean, turn: Int) {
        until(TALK_MS) { !VoiceCenter.talking || turn != newest.get() }
        repeat(MENDS) {
            SystemClock.sleep(SETTLE_MS)
            if (VoiceCenter.talking || turn != newest.get() || audio.mode in ON_THE_PHONE) return
            players.press(KEYS.getValue(Mend.press(pressed, before, players.sounding()) ?: return@repeat))
        }
    }

    private fun until(ms: Long, met: () -> Boolean): Boolean {
        val end = SystemClock.elapsedRealtime() + ms
        while (!met()) {
            if (SystemClock.elapsedRealtime() >= end) return false
            SystemClock.sleep(LOOK_MS)
        }
        return true
    }

    companion object {
        @Volatile private var only: Acts? = null

        fun of(context: Context): Acts = only ?: synchronized(this) { only ?: Acts(context).also { only = it } }

        private const val LOOK_MS = 40L
        private const val VOLUME_MS = 250L
        private const val REACT_MS = 1_500L
        private const val LATE_MS = 3_000L
        private const val START_MS = 3_000L
        private const val SEARCH_MS = 5_000L
        private const val SETTLED_MS = 1_200L
        private const val RESTART_MS = 3_000L
        private const val TALK_MS = 90_000L
        private const val SETTLE_MS = 1_200L
        private const val MENDS = 2
        private const val RESUME_MS = 4_000L
        private const val MOST_CLOCKS = 16
        private val DOORS = setOf(Opener.OPEN, Opener.LAUNCH, Opener.SEARCH)
        private val STUCK = setOf(Results.BLOCKED, Results.LOCKED, Results.TIMEOUT)
        private val MUSIC = setOf("key", "session", "session_search")
        private val VIDEO = setOf("com.google.android.youtube", "com.android.chrome", "com.sec.android.app.sbrowser")
        private val LOADING = setOf(
            PlaybackState.STATE_BUFFERING,
            PlaybackState.STATE_CONNECTING,
            PlaybackState.STATE_SKIPPING_TO_NEXT,
            PlaybackState.STATE_SKIPPING_TO_PREVIOUS,
            PlaybackState.STATE_SKIPPING_TO_QUEUE_ITEM,
        )
        private val STOPS = setOf("pause", "stop")
        private val ON_THE_PHONE = setOf(AudioManager.MODE_RINGTONE, AudioManager.MODE_IN_CALL)
        private val KEYS = mapOf(
            "next" to KeyEvent.KEYCODE_MEDIA_NEXT,
            "previous" to KeyEvent.KEYCODE_MEDIA_PREVIOUS,
            "play" to KeyEvent.KEYCODE_MEDIA_PLAY,
            "pause" to KeyEvent.KEYCODE_MEDIA_PAUSE,
            "stop" to KeyEvent.KEYCODE_MEDIA_STOP,
        )
    }
}
