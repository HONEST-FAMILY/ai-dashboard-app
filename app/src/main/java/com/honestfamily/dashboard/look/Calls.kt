package com.honestfamily.dashboard.look

import android.net.Uri
import android.os.Build
import android.os.SystemClock
import android.provider.CallLog
import android.provider.MediaStore
import com.honestfamily.dashboard.PhoneNumbers

class Calls(private val read: Reader, private val people: People, private val logged: Boolean, private val recorded: Boolean) {
    class Recordings(val rows: List<Pair<Tape, Call?>>, val seen: Pair<Int, Long?>, val why: String?, val call: Call?)

    fun seen(ask: Ask): Pair<Int, Long?> = read.count(CALLS, CallLog.Calls.DATE, where(ask)) ?: (0 to null)

    fun find(ask: Ask, phones: Set<String>?, said: Needles = Needles(emptyList())): List<Call> {
        val where = where(ask)
        phones?.let { where.near(it) }
        where.like(listOf(CallLog.Calls.CACHED_NAME, CallLog.Calls.NUMBER), said.likes())
        val found = ArrayList<Call>()
        read.rows(CALLS, COLUMNS, where, "${CallLog.Calls.DATE} DESC") { row ->
            val phone = PhoneNumbers.normalize(row.getString(1)).takeIf { it.length >= 3 }.orEmpty()
            val at = row.getLong(4)
            val sec = row.getLong(5)
            val name = row.getString(2)?.takeIf { it.isNotBlank() }
            if ((phones == null || phone in phones) && (said.inside(name) || said.inside(phone))) {
                val usual = at + sec * 1000
                found.add(Call(row.getLong(0), phone, name, way(row.getInt(3)), at, sec, row.getLong(6).coerceIn(usual, usual + RINGING_MS)))
            }
            found.size < ask.limit
        }
        return found
    }

    fun name(call: Call): String? = call.name ?: people.name(call.phone)

    fun last(phones: Set<String>): Map<String, Long> {
        val found = HashMap<String, Long>()
        if (!logged || phones.isEmpty()) return found
        val enough = minOf(phones.size, People.FEW)
        val where = Where().among(CallLog.Calls.TYPE, INCOMING).near(phones)
        read.rows(CALLS, listOf(CallLog.Calls.NUMBER, CallLog.Calls.DATE), where, "${CallLog.Calls.DATE} DESC") { row ->
            val phone = PhoneNumbers.normalize(row.getString(0))
            if (phone in phones) found.putIfAbsent(phone, row.getLong(1))
            found.size < enough
        }
        return found
    }

    fun tapesOf(calls: List<Call>): Map<Long, Tape> {
        if (!recorded || calls.none { it.talked }) return emptyMap()
        val around = Ask.between(calls.minOf { it.at } - DAY_MS, calls.maxOf { it.end } + DAY_MS)
        return Tapes.byCall(tapes(around), calls)
    }

    fun recordings(ask: Ask, phones: Set<String>?, names: Set<String>): Recordings {
        val everyone = phones == null && names.isEmpty()
        val now = System.currentTimeMillis()
        val waitUntil = SystemClock.elapsedRealtime() + minOf(PATIENCE_MS, read.left - SPARE_MS)
        val span = Ask.between(ask.from - DAY_MS, ask.to)
        val tapes = tapes(span)
        val around = if (logged) find(span, null) else emptyList()
        val pairs = Tapes.pair(tapes, around)
        val mine = tapes.map { it to pairs[it.id] }.filter { (tape, call) ->
            val at = call?.at ?: tape.at
            at in ask.period && (everyone || of(tape, call, phones.orEmpty(), names)) && (ask.way == Ask.ANY || call == null || call.way == ask.way)
        }.sortedByDescending { (tape, call) -> call?.at ?: tape.at }
        val ready = mine.filter { settled(it.first, now) }
        val talks = around.filter { it.talked && it.at in ask.period && (everyone || it.phone in phones.orEmpty() || named(it.name, names)) && (ask.way == Ask.ANY || it.way == ask.way) }
        val latest = talks.maxByOrNull { it.at }
        val missing = latest != null && ready.none { it.second?.id == latest.id }
        if (ready.isNotEmpty() && !missing) return Recordings(ready.take(ask.limit), seen(tapes, ask), null, null)
        val (many, any) = habit(latest, now)
        val why = Tapes.why(latest, now, many, any)
        val made = if (latest != null && why == Tapes.WRITING) awaited(latest, around, now, waitUntil) else null
        if (made == null) return Recordings(ready.take(ask.limit), seen(tapes, ask), why, latest)
        return Recordings((listOf(made to latest) + ready).take(ask.limit), seen(tapes + made, ask), null, null)
    }

    private fun seen(tapes: List<Tape>, ask: Ask): Pair<Int, Long?> =
        tapes.filter { it.at in ask.period }.distinctBy { it.id }.let { found -> found.size to found.maxOfOrNull { it.at } }

    private fun awaited(call: Call, around: List<Call>, now: Long, until: Long): Tape? {
        while (true) {
            val left = until - SystemClock.elapsedRealtime()
            if (left <= 0 || read.late) return null
            SystemClock.sleep(minOf(STEP_MS, left))
            val tapes = tapes(Ask.between(call.at - DAY_MS, Long.MAX_VALUE))
            val pairs = Tapes.pair(tapes, around)
            tapes.filter { pairs[it.id]?.id == call.id && settled(it, now) }.maxByOrNull { it.sec }?.let { return it }
        }
    }

    private fun habit(call: Call?, now: Long): Pair<Int, Int> {
        val from = minOf(call?.at ?: now, now - Tapes.RECENT_MS)
        val span = Ask.between(from, now)
        val talks = if (logged) read.count(CALLS, CallLog.Calls.DATE, Where().span(CallLog.Calls.DATE, from, now).and("${CallLog.Calls.DURATION} > 0"))?.first ?: 0 else 0
        return talks to tapes(span).size
    }

    private fun of(tape: Tape, call: Call?, phones: Set<String>, names: Set<String>): Boolean =
        (call != null && (call.phone in phones || named(call.name, names))) || tape.phone in phones || named(tape.name, names)

    private fun named(name: String?, names: Set<String>): Boolean = name != null && Called.of(name).whole in names

    private fun settled(tape: Tape, now: Long): Boolean {
        if (tape.size <= 0) return false
        if (now - tape.changed > SETTLED_MS) return true
        if (tape.sec <= 0) return false
        val uri = Uri.withAppendedPath(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, tape.id.toString())
        val before = read.size(uri)
        SystemClock.sleep(STILL_MS)
        return before > 0 && before == read.size(uri)
    }

    private fun tapes(ask: Ask): List<Tape> {
        if (!recorded) return emptyList()
        val where = Where()
        if (Build.VERSION.SDK_INT >= 29) {
            where.like(listOf(MediaStore.MediaColumns.RELATIVE_PATH), listOf("Recordings/Call/%", "Call/%"))
        } else {
            where.like(listOf(MediaStore.MediaColumns.DATA), listOf("%/Call/%"))
        }
        val from = (ask.from - DAY_MS) / 1000
        val to = if (ask.to == Long.MAX_VALUE) ask.to else (ask.to + DAY_MS) / 1000
        val added = MediaStore.MediaColumns.DATE_ADDED
        val changed = MediaStore.MediaColumns.DATE_MODIFIED
        where.and("(($added >= ? AND $added <= ?) OR ($changed >= ? AND $changed <= ?))", from, to, from, to)
        val found = ArrayList<Tape>()
        read.rows(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, TAPE_COLUMNS, where, "${MediaStore.MediaColumns.DATE_ADDED} DESC") { row ->
            val file = row.getString(1).orEmpty()
            val ms = row.getLong(4)
            val at = Tape.startOf(file, row.getLong(2) * 1000, ms)
            if (at in ask.period) found.add(Tape(row.getLong(0), file, at, (ms + 500) / 1000, row.getLong(5), row.getLong(3) * 1000, row.getString(6) ?: "audio/mp4"))
            true
        }
        return found
    }

    private fun where(ask: Ask): Where {
        val types = when (ask.way) {
            Ask.IN -> INCOMING
            Ask.OUT -> listOf(CallLog.Calls.OUTGOING_TYPE)
            Ask.MISSED -> listOf(CallLog.Calls.MISSED_TYPE)
            else -> INCOMING + CallLog.Calls.OUTGOING_TYPE
        }
        return Where().among(CallLog.Calls.TYPE, types).span(CallLog.Calls.DATE, ask.from, ask.to)
    }

    private fun Where.near(phones: Set<String>): Where =
        if (phones.size > People.FEW) this else like(listOf(CallLog.Calls.NUMBER), phones.map { "%" + Letters.tail(it) })

    private fun way(type: Int): String = when (type) {
        CallLog.Calls.OUTGOING_TYPE -> Ask.OUT
        CallLog.Calls.MISSED_TYPE -> Ask.MISSED
        CallLog.Calls.REJECTED_TYPE -> "rejected"
        else -> Ask.IN
    }

    companion object {
        private val CALLS: Uri = CallLog.Calls.CONTENT_URI
        private val COLUMNS = listOf(
            CallLog.Calls._ID, CallLog.Calls.NUMBER, CallLog.Calls.CACHED_NAME, CallLog.Calls.TYPE,
            CallLog.Calls.DATE, CallLog.Calls.DURATION, CallLog.Calls.LAST_MODIFIED,
        )
        private val TAPE_COLUMNS = listOf(
            MediaStore.Audio.Media._ID, MediaStore.MediaColumns.DISPLAY_NAME, MediaStore.MediaColumns.DATE_ADDED,
            MediaStore.MediaColumns.DATE_MODIFIED, MediaStore.Audio.AudioColumns.DURATION, MediaStore.MediaColumns.SIZE, MediaStore.MediaColumns.MIME_TYPE,
        )
        private val INCOMING = listOf(
            CallLog.Calls.INCOMING_TYPE, CallLog.Calls.MISSED_TYPE, CallLog.Calls.REJECTED_TYPE, CallLog.Calls.ANSWERED_EXTERNALLY_TYPE,
        )
        private const val DAY_MS = 24 * 60 * 60_000L
        private const val RINGING_MS = 90_000L
        private const val SETTLED_MS = 30_000L
        private const val STILL_MS = 300L
        private const val STEP_MS = 500L
        private const val PATIENCE_MS = 3_500L
        private const val SPARE_MS = 500L
    }
}
