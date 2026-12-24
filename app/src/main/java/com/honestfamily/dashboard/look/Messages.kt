package com.honestfamily.dashboard.look

import android.database.Cursor
import android.net.Uri
import com.honestfamily.dashboard.PhoneNumbers
import java.util.Locale
import kotlin.math.abs

class Messages(private val read: Reader, private val people: People, private val notices: () -> List<Letter>) {
    class Tally(val sms: Int, val mms: Int, val chat: Int, val newest: Long?, val columns: List<String>, val files: List<String>, val why: String?)

    private class Pack(val id: Long, val at: Long, val out: Boolean, val thread: Long, val subject: String, val chat: Boolean)

    private class Party(val from: String, val to: List<String>)

    private class Mine(val threads: Set<Long>, val sure: Boolean)

    private class Chat(all: List<String>) {
        val address = all.firstOrNull { it in listOf("address", "remote_uri", "recipient") }
        val body = all.firstOrNull { it in listOf("body", "message_body", "text") }
        val date = all.firstOrNull { it in listOf("date", "sent_timestamp") }
        val type = all.firstOrNull { it in listOf("type", "msg_box", "direction") }
        val mime = all.firstOrNull { it == "content_type" }
        val path = all.firstOrNull { it == "file_path" }
        val size = all.firstOrNull { it == "file_size" }
        val usable = "_id" in all && address != null && date != null && type != null
        val columns = listOfNotNull("_id", address, date, type, body, mime, path, size)

        fun text(row: Cursor, name: String?): String? = name?.let { row.getString(columns.indexOf(it)) }

        fun long(row: Cursor, name: String?): Long = name?.let { row.getLong(columns.indexOf(it)) } ?: 0L
    }

    private val chat: Chat by lazy { Chat(read.columns(CHAT)) }
    private val chatFiles: Chat by lazy { Chat(read.columns(CHAT_FILES)) }
    private val shown: List<Letter> by lazy { notices() }
    private val threads: Map<Long, List<String>> by lazy { loadThreads() }
    private val parties = HashMap<Long, Party>()
    private val stored = HashMap<String, Boolean>()

    fun seen(ask: Ask): Pair<Int, Long?> {
        val sms = read.count(SMS, "date", smsWhere(ask))
        val mms = read.count(MMS, "date", mmsWhere(ask))
        val extra = extra(ask)
        val times = listOfNotNull(sms?.second, mms?.second?.let { it * 1000 }, extra.maxOfOrNull { it.at })
        return (sms?.first ?: 0) + (mms?.first ?: 0) + extra.size to times.maxOrNull()
    }

    fun find(ask: Ask, phones: Set<String>?, said: Needles = Needles(emptyList()), names: Set<String> = emptySet()): List<Letter> {
        val words = Needles(ask.words)
        val stored = sms(ask, phones, said, words) + mms(ask, phones, said, words) + chats(ask, phones, said, words)
        val floating = shown.filter { one ->
            one.at in ask.period && way(ask, one.out) && if (one.hidden) {
                phones == null && said.empty && words.empty
            } else {
                (phones == null || one.phone in phones || (one.name != null && Called.of(one.name).whole in names)) &&
                    (said.from(one.text, one.phone) || said.inside(one.name)) && words.inside(one.text)
            }
        }.filter { !kept(it) }
        return Letters.merge(stored + floating).take(ask.limit)
    }

    fun veiled(ask: Ask): List<Letter> = Letters.veiled(shown, ask).filter { !kept(it) }

    fun beside(matched: List<Letter>): List<Letter> {
        val mine = matched.filter { it.phone.isNotEmpty() }.sortedByDescending { it.at }.take(MATCHED)
        if (mine.isEmpty()) return emptyList()
        val none = Needles(emptyList())
        val phones = mine.map { it.phone }.toSet()
        val refs = mine.map { it.ref }.toSet()
        val ask = Ask.around(mine.map { it.at }, Letters.BESIDE_MS)
        val around = ArrayList(sms(ask, phones, none, none) + chats(ask, phones, none, none))
        read.rows(MMS, PACK, mmsWhere(ask), "date DESC") { row ->
            val pack = pack(row)
            if ("mms:${pack.id}" !in refs && threads[pack.thread]?.any { it in phones } != false) open(pack, phones)?.let { around.add(it) }
            true
        }
        around.addAll(shown.filter { !it.hidden && it.phone in phones && ask.holds(it.at) && !kept(it) })
        return Letters.beside(mine, around)
    }

    fun unanswered(ask: Ask, phones: Set<String>?, said: Needles = Needles(emptyList())): List<Letter> {
        val none = Needles(emptyList())
        val replied = replies(ask.from)
        val mail = Ask.between(ask.from, ask.to, Ask.IN)
        fun owed(phone: String, at: Long): Boolean =
            phone.isNotEmpty() && (phones == null || phone in phones) && at > (replied[phone] ?: 0L) && (PhoneNumbers.isMobile(phone) || people.name(phone) != null)
        val letters = (sms(mail, phones, said, none) + chats(mail, phones, said, none)).filter { owed(it.phone, it.at) } +
            shown.filter { !it.hidden && it.at in mail.period && said.from(it.text, it.phone) && owed(it.phone, it.at) && !kept(it) }
        val texts = letters.groupBy { it.phone }
        val packs = HashMap<String, MutableList<Pack>>()
        read.rows(MMS, PACK, mmsWhere(mail), "date DESC") { row ->
            val pack = pack(row)
            val phone = threads[pack.thread]?.singleOrNull() ?: party(pack.id).from
            if (owed(phone, pack.at)) packs.getOrPut(phone) { ArrayList() }.add(pack)
            true
        }
        if (read.late) return emptyList()
        val newest = (texts.keys + packs.keys).associateWith { phone -> maxOf(texts[phone]?.maxOf { it.at } ?: 0L, packs[phone]?.first()?.at ?: 0L) }
        val found = ArrayList<List<Letter>>()
        for (phone in newest.keys.sortedByDescending { newest[it] }) {
            if (found.size == ask.limit || read.late) break
            val opened = packs[phone].orEmpty().take(Letters.EACH).mapNotNull { open(it, null) }.filter { said.from(it.text, it.phone) }
            Letters.owed(texts[phone].orEmpty() + opened, replied[phone] ?: 0L).takeIf { it.isNotEmpty() }?.let { found.add(it) }
        }
        return found.flatten()
    }

    fun last(phones: Set<String>): Map<String, Long> {
        val found = HashMap<String, Long>()
        if (phones.isEmpty()) return found
        val enough = minOf(phones.size, People.FEW)
        fun offer(phone: String, at: Long) {
            if (phone in phones && at > (found[phone] ?: 0L)) found[phone] = at
        }
        val mine = HashMap<Long, String>()
        threads.forEach { (id, numbers) -> numbers.singleOrNull()?.takeIf { it in phones }?.let { mine[id] = it } }
        read.rows(SMS, listOf("address", "date", "thread_id"), Where().among("type", listOf(1)).near("address", phones), "date DESC") { row ->
            val phone = Letters.number(row.getString(0))
            if (phone in phones) {
                offer(phone, row.getLong(1))
                mine.putIfAbsent(row.getLong(2), phone)
            }
            found.size < enough
        }
        val unsure = if (threads.isEmpty()) phones.filter { it !in mine.values }.take(People.MOST).flatMap { threadsBy(it).orEmpty() }.toSet() - mine.keys else emptySet()
        if (mine.isNotEmpty() || unsure.isNotEmpty()) {
            val seen = HashSet<String>()
            val looked = HashMap<Long, Int>()
            read.rows(MMS, listOf("thread_id", "date", "_id"), Where().among("msg_box", listOf(1)).among("m_type", KINDS).among("thread_id", mine.keys + unsure), "date DESC") { row ->
                val thread = row.getLong(0)
                val phone = mine[thread] ?: if ((looked.merge(thread, 1, Int::plus) ?: 0) <= NEWEST) party(row.getLong(2)).from else ""
                if (phone in phones) {
                    offer(phone, row.getLong(1) * 1000)
                    seen.add(phone)
                }
                seen.size < enough
            }
        }
        val address = chat.address
        val type = chat.type
        if (chat.usable && address != null && type != null) {
            read.rows(CHAT, chat.columns, Where().among(type, listOf(1)).near(address, phones), "${chat.date} DESC") { row ->
                offer(Letters.number(chat.text(row, address)), millis(chat.long(row, chat.date)))
                true
            }
        }
        shown.forEach { if (!it.out && !it.hidden) offer(it.phone, it.at) }
        return found
    }

    fun tally(from: Long): Tally {
        val ask = Ask.between(from, Long.MAX_VALUE)
        val sms = read.count(SMS, "date", smsWhere(ask))
        val proto = read.count(MMS, "date", mmsWhere(ask).and("tr_id LIKE ?", "proto:%"))
        val mms = read.count(MMS, "date", mmsWhere(ask))
        val before = read.trouble
        val columns = read.columns(CHAT)
        val why = read.trouble.takeIf { columns.isEmpty() || it != before }
        val none = Needles(emptyList())
        val chats = chats(ask, null, none, none)
        val chat = if (columns.isEmpty() && (proto?.first ?: 0) == 0) UNREAD else chats.size + (proto?.first ?: 0)
        return Tally(
            sms = sms?.first ?: UNREAD,
            mms = mms?.let { it.first - (proto?.first ?: 0) } ?: UNREAD,
            chat = chat,
            newest = listOfNotNull(sms?.second, mms?.second?.let { it * 1000 }, chats.maxOfOrNull { it.at }).maxOrNull(),
            columns = columns,
            files = read.columns(CHAT_FILES),
            why = why,
        )
    }

    private fun replies(from: Long): Map<String, Long> {
        val found = HashMap<String, Long>()
        fun reply(phone: String, at: Long) {
            if (at > (found[phone] ?: 0L)) found[phone] = at
        }
        val sent = Ask.between(from, Long.MAX_VALUE, Ask.OUT)
        read.rows(SMS, listOf("address", "date"), smsWhere(sent)) { row ->
            reply(Letters.number(row.getString(0)), row.getLong(1))
            true
        }
        read.rows(MMS, listOf("_id", "date", "thread_id"), mmsWhere(sent)) { row ->
            val at = row.getLong(1) * 1000
            (threads[row.getLong(2)] ?: party(row.getLong(0)).to).forEach { reply(it, at) }
            true
        }
        listOf(CHAT to chat, CHAT_FILES to chatFiles).forEach { (uri, table) ->
            val type = table.type
            if (table.usable && type != null) {
                read.rows(uri, table.columns, Where().among(type, SENT)) { row ->
                    val at = millis(table.long(row, table.date))
                    if (at >= from) reply(Letters.number(table.text(row, table.address)), at)
                    true
                }
            }
        }
        return found
    }

    private fun kept(notice: Letter): Boolean = stored.getOrPut(notice.ref) {
        val near = Ask.between(notice.at - NOTICE_MS, notice.at + NOTICE_MS, Ask.IN, NEAR)
        val none = Needles(emptyList())
        (sms(near, null, none, none) + mms(near, null, none, none) + chats(near, null, none, none)).any {
            if (notice.hidden) Letters.code(it, notice.at) else Letters.same(it, notice, NOTICE_MS)
        }
    }

    private fun extra(ask: Ask): List<Letter> {
        val none = Needles(emptyList())
        val chats = chats(Ask.between(ask.from, ask.to, ask.way), null, none, none)
        return (if (chats.size > SEVERAL) chats else alone(chats, ask)) + shown.filter { it.at in ask.period && way(ask, it.out) && !kept(it) }
    }

    private fun alone(chats: List<Letter>, ask: Ask): List<Letter> {
        if (chats.isEmpty()) return chats
        val from = chats.minOf { it.at } - Letters.SAME_MS
        val to = chats.maxOf { it.at } + Letters.SAME_MS
        val near = Ask.between(from, to, ask.way)
        val twins = HashMap<Long, MutableList<Pair<Long, String?>>>()
        fun add(at: Long, phone: String?) = twins.getOrPut(at / Letters.SAME_MS) { ArrayList() }.add(at to phone)
        read.rows(SMS, listOf("date", "address"), smsWhere(near)) { row -> add(row.getLong(0), Letters.number(row.getString(1))) }
        read.rows(MMS, listOf("date"), mmsWhere(near)) { row -> add(row.getLong(0) * 1000, null) }
        return chats.filter { one ->
            val slot = one.at / Letters.SAME_MS
            (slot - 1..slot + 1).none { near -> twins[near].orEmpty().any { (at, phone) -> abs(at - one.at) <= Letters.SAME_MS && (phone == null || phone == one.phone) } }
        }
    }

    private fun sms(ask: Ask, phones: Set<String>?, said: Needles, words: Needles): List<Letter> {
        val where = smsWhere(ask)
        phones?.let { where.near("address", it) }
        where.like(listOf("address", "body"), said.likes()).like(listOf("body"), words.likes())
        val found = ArrayList<Letter>()
        read.rows(SMS, listOf("_id", "address", "body", "date", "type"), where, "date DESC") { row ->
            val phone = Letters.number(row.getString(1))
            val body = row.getString(2).orEmpty()
            if ((phones == null || phone in phones) && said.from(body, phone) && words.inside(body)) {
                found.add(letter("sms:${row.getLong(0)}", "sms", row.getInt(4) != 1, row.getLong(3), phone, body))
            }
            found.size < ask.limit
        }
        return found
    }

    private fun mms(ask: Ask, phones: Set<String>?, said: Needles, words: Needles): List<Letter> {
        val needles = if (words.empty) said else words
        val ids = if (needles.empty) null else holding(needles)
        val mine = phones?.let { threadsOf(it) }
        val found = ArrayList<Letter>()
        read.rows(MMS, PACK, mmsWhere(ask), "date DESC") { row ->
            val pack = pack(row)
            val likely = (mine == null || pack.thread in mine.threads || (!mine.sure && pack.thread !in threads)) && (ids == null || pack.id in ids || needles.from(pack.subject, ""))
            if (likely) open(pack, phones)?.let { if (said.from(it.text, it.phone) && words.inside(it.text)) found.add(it) }
            found.size < ask.limit
        }
        return found
    }

    private fun pack(row: Cursor): Pack = Pack(
        id = row.getLong(0),
        at = row.getLong(1) * 1000,
        out = row.getInt(2) != 1,
        thread = row.getLong(3),
        subject = Letters.subject(row.getString(4), row.getInt(5)),
        chat = row.getString(6).orEmpty().startsWith("proto:"),
    )

    private fun open(pack: Pack, phones: Set<String>?): Letter? {
        if (phones != null && pack.thread !in threads) {
            val usual = parties.getOrPut(pack.thread) { party(pack.id) }
            if (usual.from !in phones && usual.to.none { it in phones }) return null
        }
        val party = party(pack.id)
        val known = threads[pack.thread].orEmpty()
        val phone = when {
            pack.out && phones != null -> party.to.firstOrNull { it in phones } ?: known.singleOrNull()?.takeIf { it in phones } ?: return null
            pack.out -> party.to.firstOrNull() ?: known.firstOrNull().orEmpty()
            else -> party.from.ifEmpty { known.singleOrNull().orEmpty() }
        }
        if (phones != null && phone !in phones) return null
        val texts = ArrayList<String>()
        val pictures = ArrayList<Picture>()
        read.rows(PARTS, listOf("_id", "ct", "text", "_data", "chset"), Where().and("mid = ?", pack.id), "_id ASC") { row ->
            val id = row.getLong(0)
            val mime = row.getString(1).orEmpty().lowercase(Locale.ROOT)
            if (mime == "text/plain") {
                val text = row.getString(2) ?: if (row.isNull(3)) null else file(id, row.getInt(4))
                if (!text.isNullOrEmpty()) texts.add(text)
            } else if (mime.startsWith("image/")) {
                pictures.add(Picture("part:$id", mime, read.size(part(id))))
            }
            true
        }
        val text = Letters.text(pack.subject, texts)
        if (text.isEmpty() && pictures.isEmpty()) return null
        return letter("mms:${pack.id}", if (pack.chat) "chat" else "mms", pack.out, pack.at, phone, text, pictures, (party.to.size - 1).coerceAtLeast(0))
    }

    private fun file(id: Long, charset: Int): String? {
        val bytes = read.bytes(part(id)) ?: return null
        return Letters.CHARSETS[charset]?.let { Letters.read(bytes, it) } ?: Letters.read(bytes, "UTF-8") ?: Letters.read(bytes, "x-windows-949")
    }

    private fun party(id: Long): Party {
        var from = ""
        val to = LinkedHashSet<String>()
        read.rows(Uri.parse("content://mms/$id/addr"), listOf("address", "type")) { row ->
            val address = row.getString(0)
            if (!address.isNullOrBlank() && address != SELF && !address.endsWith(CHAT_ROOM)) {
                val phone = Letters.number(address)
                when (row.getInt(1)) {
                    FROM -> from = phone
                    TO, CC, BCC -> to.add(phone)
                }
            }
            true
        }
        return Party(from, to.toList())
    }

    private fun chats(ask: Ask, phones: Set<String>?, said: Needles, words: Needles): List<Letter> {
        val texts = chats(CHAT, "im", chat, ask, phones, said, words)
        return if (!said.empty || !words.empty) texts else texts + chats(CHAT_FILES, "ft", chatFiles, ask, phones, said, words)
    }

    private fun chats(uri: Uri, prefix: String, table: Chat, ask: Ask, phones: Set<String>?, said: Needles, words: Needles): List<Letter> {
        val address = table.address
        val date = table.date
        val type = table.type
        if (!table.usable || address == null || date == null || type == null) return emptyList()
        val where = Where().among(type, boxes(ask)).and("(($date >= ? AND $date <= ?) OR ($date >= ? AND $date <= ?))", ask.from, ask.to, ask.from / 1000, ask.to / 1000)
        where.spans(date, ask.spans + ask.spans.map { it.first / 1000..it.last / 1000 })
        phones?.let { where.near(address, it) }
        table.body?.let { where.like(listOf(address, it), said.likes()).like(listOf(it), words.likes()) }
        val found = ArrayList<Letter>()
        read.rows(uri, table.columns, where, "$date DESC") { row ->
            val id = table.long(row, "_id")
            val at = millis(table.long(row, date))
            val phone = Letters.number(table.text(row, address))
            val body = table.text(row, table.body).orEmpty()
            val mime = table.text(row, table.mime).orEmpty()
            val picture = prefix == "ft" && mime.startsWith("image/")
            val fits = ask.holds(at) && (phones == null || phone in phones) && said.from(body, phone) && words.inside(body)
            if (fits && (body.isNotEmpty() || picture)) {
                val pictures = if (picture) listOf(Picture("ft:$id", mime, table.long(row, table.size))) else emptyList()
                found.add(letter("$prefix:$id", "chat", table.long(row, type) != 1L, at, phone, if (prefix == "ft") "" else body, pictures))
            }
            found.size < ask.limit
        }
        return found
    }

    private fun holding(needles: Needles): Set<Long> {
        val ids = HashSet<Long>()
        read.rows(PARTS, listOf("mid"), Where().and("ct = ?", "text/plain").like(listOf("text"), needles.likes())) { row -> ids.add(row.getLong(0)) || true }
        read.rows(PARTS, listOf("mid"), Where().and("ct = ? AND text IS NULL", "text/plain")) { row -> ids.add(row.getLong(0)) || true }
        return ids
    }

    private fun threadsOf(phones: Set<String>): Mine {
        val ids = threads.filterValues { numbers -> numbers.any { it in phones } }.keys.toHashSet()
        read.rows(SMS, listOf("address", "thread_id"), Where().near("address", phones)) { row ->
            if (Letters.number(row.getString(0)) in phones) ids.add(row.getLong(1))
            true
        }
        val sure = threads.isEmpty() && phones.all { phone -> threadsBy(phone)?.let { ids.addAll(it) } != null }
        return Mine(ids, sure)
    }

    private fun threadsBy(phone: String): Set<Long>? {
        val ids = HashSet<Long>()
        val read = read.rows(Uri.withAppendedPath(BY_PHONE, Uri.encode(phone)), listOf("_id", "thread_id")) { row -> ids.add(row.getLong(1)) || true }
        return ids.takeIf { read }
    }

    private fun loadThreads(): Map<Long, List<String>> {
        val numbers = HashMap<String, String>()
        read.rows(ADDRESSES, listOf("_id", "address")) { row ->
            numbers[row.getString(0)] = Letters.number(row.getString(1))
            true
        }
        val found = HashMap<Long, List<String>>()
        read.rows(THREADS, listOf("_id", "recipient_ids")) { row ->
            val phones = row.getString(1).orEmpty().split(' ').mapNotNull { numbers[it] }.filter { it.isNotEmpty() }
            if (phones.isNotEmpty()) found[row.getLong(0)] = phones
            true
        }
        return found
    }

    private fun letter(
        ref: String,
        kind: String,
        out: Boolean,
        at: Long,
        phone: String,
        text: String,
        pictures: List<Picture> = emptyList(),
        others: Int = 0,
    ) = Letter(ref, kind, out, at, phone, Letters.shorten(text), pictures, others, cut = text.length > Letters.LONGEST)

    private fun smsWhere(ask: Ask): Where = Where().among("type", boxes(ask)).span("date", ask.from, ask.to).spans("date", ask.spans)

    private fun mmsWhere(ask: Ask): Where =
        Where().among("msg_box", boxes(ask)).among("m_type", KINDS).span("date", (ask.from + 999) / 1000, if (ask.to == Long.MAX_VALUE) ask.to else ask.to / 1000)
            .spans("date", ask.spans.map { (it.first + 999) / 1000..it.last / 1000 })

    private fun boxes(ask: Ask): List<Int> = when (ask.way) {
        Ask.IN -> listOf(1)
        Ask.OUT -> SENT
        else -> listOf(1) + SENT
    }

    private fun way(ask: Ask, out: Boolean): Boolean = ask.way == Ask.ANY || (ask.way == Ask.OUT) == out

    private fun Where.near(column: String, phones: Set<String>): Where =
        if (phones.size > People.FEW) this else like(listOf(column), phones.map { "%" + Letters.tail(it) }.toSet())

    private fun millis(at: Long): Long = if (at in 1 until SECONDS_END) at * 1000 else at

    companion object {
        val SMS: Uri = Uri.parse("content://sms")
        val MMS: Uri = Uri.parse("content://mms")
        val CHAT: Uri = Uri.parse("content://im/chat")
        val CHAT_FILES: Uri = Uri.parse("content://im/ft")
        val KINDS = listOf(128, 132)
        val PARTS: Uri = Uri.parse("content://mms/part")
        private val THREADS: Uri = Uri.parse("content://mms-sms/conversations?simple=true")
        private val ADDRESSES: Uri = Uri.parse("content://mms-sms/canonical-addresses")
        private val BY_PHONE: Uri = Uri.parse("content://mms-sms/messages/byphone")
        private val SENT = listOf(2, 4, 6)
        private val PACK = listOf("_id", "date", "msg_box", "thread_id", "sub", "sub_cs", "tr_id")
        private const val SELF = "insert-address-token"
        private const val CHAT_ROOM = "@rcs.google.com"
        private const val FROM = 137
        private const val TO = 151
        private const val CC = 130
        private const val BCC = 129
        private const val NOTICE_MS = 5 * 60_000L
        private const val NEAR = 200
        private const val MATCHED = 200
        private const val NEWEST = 3
        private const val SEVERAL = 500
        private const val SECONDS_END = 100_000_000_000L
        private const val UNREAD = -1

        fun part(id: Long): Uri = Uri.parse("content://mms/part/$id")
    }
}
