package com.honestfamily.dashboard.look

import com.honestfamily.dashboard.PhoneNumbers
import java.nio.ByteBuffer
import java.nio.charset.Charset
import kotlin.math.abs

class Picture(val ref: String, val mime: String, val size: Long)

class Letter(
    val ref: String,
    val kind: String,
    val out: Boolean,
    val at: Long,
    val phone: String,
    val text: String,
    val pictures: List<Picture> = emptyList(),
    val others: Int = 0,
    val hidden: Boolean = false,
    val cut: Boolean = false,
    val name: String? = null,
)

object Letters {
    const val LONGEST = 20_000
    const val SAME_MS = 10_000L
    const val EACH = 10
    const val BESIDE_MS = 10 * 60_000L
    private const val BESIDE = 6
    private const val BESIDE_ALL = 20
    private const val NOTICE_MS = 5 * 60_000L
    private const val CODE_MS = 60_000L
    private const val PLATFORM_CUT = 1_000
    private val CODE = Regex("[0-9]{4}|[0-9]{3}[- ][0-9]{3}")
    private val ASKED = Regex("인증|코드|일회용|비밀번호|(확인|승인) ?번호|otp|code|verif", RegexOption.IGNORE_CASE)
    private val ORDER = listOf("mms", "sms", "chat", "notice")
    private val TO_MANY = listOf("[web발신]", "[웹발신]", "(광고)")
    private val NO_SUBJECT = setOf("nosubject", "(nosubject)", "제목없음", "(제목없음)")
    val CHARSETS = mapOf(3 to "US-ASCII", 36 to "x-windows-949", 38 to "EUC-KR", 106 to "UTF-8", 1000 to "UTF-16", 1015 to "UTF-16")

    fun merge(letters: List<Letter>): List<Letter> {
        val kept = ArrayList<Letter>()
        val near = HashMap<Long, MutableList<Letter>>()
        for (one in letters.sortedBy { ORDER.indexOf(it.kind) }) {
            val span = if (one.kind == "notice") NOTICE_MS else SAME_MS
            val slot = one.at / SAME_MS
            val reach = span / SAME_MS
            val twin = (slot - reach..slot + reach).any { at -> near[at].orEmpty().any { it.kind != one.kind && same(it, one, span) } }
            if (twin) continue
            kept.add(one)
            near.getOrPut(slot) { ArrayList() }.add(one)
        }
        return kept.sortedWith(compareByDescending<Letter> { it.at }.thenByDescending { it.ref })
    }

    fun same(one: Letter, other: Letter, span: Long = SAME_MS): Boolean {
        if (one.hidden || other.hidden || one.out != other.out || abs(one.at - other.at) > span) return false
        if (one.phone.isNotEmpty() && other.phone.isNotEmpty() && one.phone != other.phone) return false
        val first = Needles.pack(one.text)
        val second = Needles.pack(other.text)
        if (first == second) return first.isNotEmpty() || (one.pictures.isNotEmpty() && other.pictures.isNotEmpty())
        val (short, long) = if (first.length < second.length) one to second else other to first
        return short.text.length >= PLATFORM_CUT && long.startsWith(Needles.pack(short.text).dropLast(1))
    }

    fun veiled(shown: List<Letter>, ask: Ask): List<Letter> =
        if (ask.who == null && ask.words.isEmpty()) emptyList() else shown.filter { it.hidden && it.at in ask.period && ask.way != Ask.OUT }

    fun beside(matched: List<Letter>, around: List<Letter>): List<Letter> {
        val others = merge(around.filter { !it.hidden })
            .filter { one -> matched.none { it.ref == one.ref || (it.kind != one.kind && same(it, one)) } }
            .groupBy { it.phone to it.out }
        val found = LinkedHashSet<Letter>()
        for (one in matched.sortedByDescending { it.at }) {
            val close = others[one.phone to one.out].orEmpty().filter { abs(it.at - one.at) <= BESIDE_MS }
            found.addAll(close.sortedBy { abs(it.at - one.at) }.take(BESIDE))
        }
        return found.take(BESIDE_ALL)
    }

    fun owed(letters: List<Letter>, replied: Long): List<Letter> =
        merge(letters.filter { !it.out && !it.hidden && it.at > replied && !toMany(it) }).take(EACH)

    fun toMany(letter: Letter): Boolean {
        val lines = letter.text.lineSequence().map { Needles.pack(it) }.filter { it.isNotEmpty() }.take(if (letter.kind == "mms") 2 else 1)
        return lines.any { line -> TO_MANY.any { line.startsWith(it) } }
    }

    fun called(rows: List<Letter>, calls: List<Call>): Map<String, Long> {
        val last = rows.groupBy { it.phone }.mapValues { (_, mine) -> mine.maxOf { it.at } }
        return calls.filter { call -> call.sec > 1 && last[call.phone]?.let { call.at > it } == true }.groupBy { it.phone }.mapValues { (_, mine) -> mine.maxOf { it.at } }
    }

    fun code(letter: Letter, at: Long): Boolean =
        !letter.out && abs(letter.at - at) <= CODE_MS && CODE.containsMatchIn(letter.text) && ASKED.containsMatchIn(letter.text)

    fun text(subject: String, parts: List<String>): String {
        val body = StringBuilder()
        for (part in parts) {
            if (body.isNotEmpty() && !body.endsWith("\n")) body.append('\n')
            body.append(part)
        }
        val head = Needles.pack(subject).trimEnd('.', '…')
        return when {
            head.isEmpty() || head in NO_SUBJECT || Needles.pack(body.toString()).startsWith(head) -> body.toString()
            body.isEmpty() -> subject
            else -> subject + "\n" + body
        }
    }

    fun shorten(text: String): String =
        if (text.length <= LONGEST) text else text.take(LONGEST).let { if (it.last().isHighSurrogate()) it.dropLast(1) else it }

    fun subject(raw: String?, charset: Int): String {
        if (raw.isNullOrEmpty() || raw.any { it.code > 0xff } || raw.all { it.code < 0x80 }) return raw.orEmpty()
        val bytes = raw.toByteArray(Charsets.ISO_8859_1)
        val named = CHARSETS[charset]?.let { read(bytes, it) }
        return named ?: read(bytes, "UTF-8") ?: read(bytes, "x-windows-949") ?: raw
    }

    fun read(bytes: ByteArray, charset: String): String? = try {
        Charset.forName(charset).newDecoder().decode(ByteBuffer.wrap(bytes)).toString()
    } catch (e: Exception) {
        null
    }

    fun number(raw: String?): String {
        val text = raw?.trim().orEmpty()
        if (text.any { it.isLetter() }) return text
        return PhoneNumbers.normalize(text)
    }

    fun tail(phone: String): String = phone.takeLast(4)
}
