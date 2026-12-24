package com.honestfamily.dashboard.look

import android.content.Context
import android.os.Build
import android.os.CancellationSignal
import android.os.SystemClock
import android.provider.CallLog
import android.provider.ContactsContract
import android.provider.MediaStore
import android.util.Log
import com.honestfamily.dashboard.PhoneNumbers
import com.honestfamily.dashboard.voice.Assistant
import org.json.JSONArray
import org.json.JSONObject
import java.io.InputStream
import java.util.concurrent.Callable
import java.util.concurrent.Executors
import java.util.concurrent.Future
import java.util.concurrent.TimeUnit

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
    private const val LINES = 4
    private const val ALL_MS = 6_000L

    fun field(context: Context): String {
        if (QaLook.on(context)) return QaLook.field(context)
        LookNotes.check(context)
        return LookPermissions.field(context)
    }

    fun answer(context: Context, look: JSONObject, locked: Boolean): LookAnswer {
        if (QaLook.on(context)) return QaLook.answer(context, look, locked)
        val app = context.applicationContext
        val began = SystemClock.elapsedRealtime()
        val list = look.optJSONArray("asks") ?: JSONArray()
        val asks = (0 until list.length()).mapNotNull { list.optJSONObject(it) }.map { Ask.of(it) }
        val round = Round(app, began + ALL_MS)
        val pool = Executors.newFixedThreadPool(asks.size.coerceIn(1, LINES))
        val found = try {
            val works = asks.map { ask -> pool.submit(Callable { round.search(ask) }) }
            asks.zip(works).map { (ask, work) -> result(ask, work, began + ALL_MS, round.signal) }
        } finally {
            round.signal.cancel()
            pool.shutdownNow()
        }
        val data = JSONObject()
            .put("key", look.optString("key"))
            .put("locked", if (locked) 1 else 0)
            .put("answers", JSONArray(found.map { it.answer }))
        return LookAnswer(
            data = data,
            files = found.mapNotNull { one -> one.file?.let { "file_${one.answer.optString("id")}" to it } }.toMap(),
            log = mapOf(
                "what" to asks.map { it.what }.distinct().joinToString(","),
                "ms" to SystemClock.elapsedRealtime() - began,
                "rows" to found.sumOf { it.answer.optJSONArray("rows")?.length() ?: 0 },
                "people" to found.sumOf { it.answer.optJSONArray("people")?.length() ?: 0 },
                "status" to found.map { it.answer.optString("status") }.distinct().joinToString(","),
            ),
        )
    }

    fun source(context: Context, ref: String): LookFile? = try {
        if (QaLook.on(context)) QaLook.source(context, ref) else Opening.source(context.applicationContext, ref)
    } catch (e: Exception) {
        null
    }

    private fun result(ask: Ask, work: Future<Found>, until: Long, signal: CancellationSignal): Found = try {
        work.get((until - SystemClock.elapsedRealtime()).coerceAtLeast(1), TimeUnit.MILLISECONDS)
    } catch (e: Exception) {
        Log.w("HonestVoice", "look ${ask.what} ${e.javaClass.simpleName}")
        signal.cancel()
        Found(Answers.of(ask, Answers.FAILED))
    }
}

private class Found(val answer: JSONObject, val file: LookFile? = null)

private class Round(private val context: Context, private val until: Long) {
    val signal = CancellationSignal()
    private val known = HashMap<Who, Lazy<List<Person>>>()

    fun search(ask: Ask): Found {
        val most = if (ask.what == "recordings") TAPE_MS else ONE_MS
        val read = Reader(context, signal, minOf(SystemClock.elapsedRealtime() + most, until - SPARE_MS))
        val kind = if (ask.what == "open") Opening.kind(ask.ref) else ask.what
        return when {
            kind == null || kind !in LookPermissions.ALL -> Found(Answers.of(ask, Answers.FAILED))
            !LookPermissions.granted(context, kind) -> Found(Answers.of(ask, Answers.DENIED))
            ask.what == "open" -> open(ask)
            else -> Found(Search(context, read, ask, ::persons).answer())
        }
    }

    private fun open(ask: Ask): Found {
        val about = Opening.about(context, ask.ref) ?: return Found(Answers.of(ask, Answers.NONE))
        val file = when {
            about.mime.startsWith("image/") -> Opening.photo(context, ask.ref, about)
            about.size > Opening.MOST -> return Found(Answers.of(ask, Answers.FAILED, why = "too_big"))
            else -> LookFile(ask.ref, about.name, about.mime, about.size) { Opening.stream(context, about.uri) }
        }
        return if (file == null) Found(Answers.of(ask, Answers.FAILED)) else Found(Answers.opened(ask, file), file)
    }

    private fun persons(who: Who): List<Person> = synchronized(known) { known.getOrPut(who) { lazy { look(who) } } }.value

    private fun look(who: Who): List<Person> {
        val read = Reader(context, signal, minOf(SystemClock.elapsedRealtime() + ONE_MS, until - SPARE_MS))
        val people = People(read, LookPermissions.granted(context, "contacts"))
        val found = people.find(who)
        val phones = found.flatMap { it.phones }.toSet()
        val messages = if (LookPermissions.granted(context, "messages")) Messages(read, people) { Notices.letters(context, people) }.last(phones) else emptyMap()
        val calls = Calls(read, people, LookPermissions.granted(context, "calls"), false).last(phones)
        found.forEach { person -> person.last = person.phones.flatMap { listOfNotNull(messages[it], calls[it]) }.maxOrNull() }
        return found.sortedWith(compareByDescending<Person> { it.score }.thenByDescending { it.last ?: 0L }).take(People.MOST)
    }

    companion object {
        private const val ONE_MS = 3_500L
        private const val TAPE_MS = 4_000L
        private const val SPARE_MS = 500L
    }
}

private class Search(private val context: Context, private val read: Reader, private val ask: Ask, private val persons: (Who) -> List<Person>) {
    private val people = People(read, LookPermissions.granted(context, "contacts"))

    fun answer(): JSONObject = when (ask.what) {
        "contacts" -> contacts()
        "messages" -> messages()
        "calls" -> calls()
        "recordings" -> recordings()
        "photos" -> Storage(read).photos(ask).let { (rows, seen) -> answer(emptyList(), rows.map { Answers.photo(it) }, seen) }
        else -> Storage(read).papers(ask).let { (rows, seen) -> answer(emptyList(), rows.map { Answers.paper(it) }, seen) }
    }

    private fun contacts(): JSONObject {
        val found = ask.who?.let { persons(it) }.orEmpty()
        val count = people.count()
        return Answers.of(ask, status(found.isEmpty()), found, seen = count to null)
    }

    private fun messages(): JSONObject {
        val messages = Messages(read, people) { Notices.letters(context, people) }
        if (ask.way == Ask.UNANSWERED) return unanswered(messages)
        val (found, rows) = each<Letter>({ it.phone }) { phones, said, names -> messages.find(ask, phones, said, names) }
        val beside = if (ask.words.isEmpty()) emptyList() else messages.beside(rows.map { it.first }.distinctBy { it.ref })
        val more = beside.map { one -> Triple(one, rows.first { it.first.phone == one.phone }.second, "near") } + messages.veiled(ask).map { Triple(it, null, null) }
        val shown = (rows + more).distinctBy { it.first.ref }.sortedByDescending { it.first.at }
        val answer = answer(found, shown.map { (one, person, by) -> Answers.letter(one, one.name ?: people.name(one.phone), company(one.phone, person), person, by) }, messages.seen(ask))
        if (Build.VERSION.SDK_INT >= 36 && !Assistant.chosen(context)) answer.optJSONObject("seen")?.put("held", true)
        return answer
    }

    private fun unanswered(messages: Messages): JSONObject {
        val who = ask.who
        val found = who?.let { persons(it) }.orEmpty()
        val near = found.take(NEAREST)
        val phones = who?.let { near.flatMap { person -> person.phones } + it.phones.map { phone -> PhoneNumbers.normalize(phone) } }?.filter { it.isNotEmpty() }?.toSet()
        val said = if (who != null && phones.isNullOrEmpty()) who.inText() else Needles(emptyList())
        val rows = if (who != null && phones.isNullOrEmpty() && said.empty) emptyList() else messages.unanswered(ask, phones?.ifEmpty { null }, said)
        val calls = if (rows.isEmpty() || !LookPermissions.granted(context, "calls")) emptyList() else
            Calls(read, people, true, false).find(Ask.between(rows.minOf { it.at }, Long.MAX_VALUE), rows.map { it.phone }.toSet())
        val called = Letters.called(rows, calls)
        val by = if (who == null) null else if (said.empty) "phone" else "text"
        val shown = rows.sortedByDescending { it.at }.map { one ->
            val person = near.firstOrNull { one.phone in it.phones }
            Answers.letter(one, one.name ?: people.name(one.phone), company(one.phone, person), person, by.takeIf { person == null }, called[one.phone])
        }
        return answer(found, shown, messages.seen(Ask.between(ask.from, ask.to, Ask.IN)))
    }

    private fun calls(): JSONObject {
        val calls = Calls(read, people, true, LookPermissions.granted(context, "recordings"))
        val (found, rows) = each<Call>({ it.phone }) { phones, said, _ -> calls.find(ask, phones, said) }
        val shown = rows.distinctBy { it.first.id }.sortedByDescending { it.first.at }
        val tapes = calls.tapesOf(shown.map { it.first })
        return answer(found, shown.map { (one, person, by) -> Answers.call(one, calls.name(one), company(one.phone, person), person, tapes[one.id], by) }, calls.seen(ask))
    }

    private fun recordings(): JSONObject {
        val calls = Calls(read, people, LookPermissions.granted(context, "calls"), true)
        val who = ask.who
        val found = who?.let { persons(it) }.orEmpty()
        val near = found.take(NEAREST)
        val phones = who?.let { near.flatMap { person -> person.phones } + it.phones.map { phone -> PhoneNumbers.normalize(phone) } }?.toSet()
        val names = who?.let { near.map { person -> Called.of(person.name).whole } + it.names.map { name -> Called.of(name).whole } }?.filter { it.isNotEmpty() }?.toSet().orEmpty()
        val tapes = calls.recordings(ask, phones, names)
        fun person(phone: String?, name: String?): Person? = near.firstOrNull { phone != null && phone in it.phones }
            ?: near.firstOrNull { name != null && Called.of(it.name).whole == Called.of(name).whole }
        val rows = tapes.rows.map { (tape, call) ->
            val mine = person(call?.phone ?: tape.phone, call?.name ?: tape.name)
            val phone = call?.phone?.ifEmpty { null } ?: tape.phone ?: tape.name?.let { people.phones(it).firstOrNull() }
            Answers.tape(tape, call, call?.let { calls.name(it) }, company(phone.orEmpty(), mine), mine)
        }
        val answer = answer(found, rows, tapes.seen, tapes.why)
        tapes.call?.let { call ->
            val mine = person(call.phone, call.name)
            answer.put("call", Answers.call(call, calls.name(call), company(call.phone, mine), mine, null))
        }
        return answer
    }

    private fun company(phone: String, person: Person?): String? = if (person != null) person.company else people.company(phone)

    private fun <T> each(phone: (T) -> String, find: (Set<String>?, Needles, Set<String>) -> List<T>): Pair<List<Person>, List<Triple<T, Person?, String?>>> {
        val rows = ArrayList<Triple<T, Person?, String?>>()
        val any = Needles(emptyList())
        val who = ask.who
        if (who == null) {
            find(null, any, emptySet()).forEach { rows.add(Triple(it, null, null)) }
            return emptyList<Person>() to rows
        }
        val found = persons(who)
        val near = found.take(NEAREST).filter { it.phones.isNotEmpty() }
        near.forEach { person -> find(person.phones.toSet(), any, setOf(Called.of(person.name).whole)).forEach { rows.add(Triple(it, person, null)) } }
        val strange = who.phones.map { PhoneNumbers.normalize(it) }.filter { it.isNotEmpty() && found.none { one -> it in one.phones } }.toSet()
        if (strange.isNotEmpty()) find(strange, any, emptySet()).forEach { rows.add(Triple(it, null, "phone")) }
        val sure = found.firstOrNull()?.takeIf { it.score >= NameMatch.STRONG }
        val said = who.inText(vague = sure == null)
        if (!said.empty && (sure == null || who.place || rows.none { it.second == sure })) {
            val others = if (who.place || found.size > NEAREST) people.named(said) - near.flatMap { it.phones }.toSet() else emptySet()
            val written = find(null, said, emptySet()) + if (others.isEmpty()) emptyList() else find(others, any, emptySet())
            written.forEach { one -> rows.add(Triple(one, found.firstOrNull { phone(one) in it.phones }, "text")) }
        }
        return found to rows
    }

    private fun answer(found: List<Person>, rows: List<JSONObject>, seen: Pair<Int, Long?>, why: String? = null): JSONObject =
        Answers.of(ask, status(rows.isEmpty()), found, rows, seen, why)

    private fun status(empty: Boolean): String = when {
        !empty -> Answers.OK
        PLACES.getValue(ask.what).any { read.missed(it) } -> Answers.FAILED
        else -> Answers.NONE
    }

    companion object {
        private const val NEAREST = 3
        private val PLACES = mapOf(
            "contacts" to listOf(ContactsContract.AUTHORITY),
            "messages" to listOf("sms", "mms"),
            "calls" to listOf(CallLog.AUTHORITY),
            "recordings" to listOf(MediaStore.AUTHORITY),
            "photos" to listOf(MediaStore.AUTHORITY),
            "files" to listOf(MediaStore.AUTHORITY),
        )
    }
}
