package com.honestfamily.dashboard.look

import com.honestfamily.dashboard.PhoneNumbers
import org.json.JSONArray
import org.json.JSONObject

data class Who(val names: List<String>, val phones: List<String>) {
    val empty: Boolean get() = names.isEmpty() && phones.isEmpty()
    val place: Boolean get() = names.any { name -> Needles.pack(name).let { said -> PLACES.any { it in said } } }

    fun inText(vague: Boolean = true): Needles {
        val said = names.map { Called.of(it) }.filter { vague || !it.nameless }.map { it.written }
        val whole = said.map { it.joinToString("") }.filter { it.length >= 2 }.map { FIRM.replace(it, "$1") }
        val parts = said.filter { it.size > 1 }.flatten().filter { it.length >= 3 }
        return Needles(whole + parts + whole.flatMap { ALSO[it].orEmpty() }, whole.mapNotNull { Mark.of(it) })
    }

    fun says(word: String): Boolean = Needles(listOf(word)).packed.any { said -> names.any { said in Needles.pack(it) } }

    companion object {
        private val ALSO = mapOf("은행" to listOf("뱅크", "농협", "신협", "금고"), "택배" to listOf("대한통운"), "병원" to listOf("의원", "치과"))
        private val FIRM = Regex("^(은행|카드|택배|보험|증권|통신|항공|캐피탈)(사|회사|업체)$")
        private val PLACES = listOf(
            "은행", "금고", "신협", "농협", "수협", "카드", "증권", "보험", "캐피탈", "택배", "우체국", "배달", "퀵", "병원", "의원", "치과", "약국", "보건소",
            "학교", "대학", "학원", "유치원", "어린이집", "구청", "시청", "군청", "도청", "센터", "세무서", "국세청", "홈택스", "경찰", "법원", "공단", "공사",
            "통신", "쇼핑", "마트", "백화점", "편의점", "호텔", "펜션", "항공", "여행사", "렌트카", "렌터카", "정비소", "주유소", "부동산", "관리사무소",
            "관리실", "경비실", "식당", "카페", "미용실", "세탁소", "헬스장", "교회", "성당",
        )
    }
}

class Ask(
    val id: String,
    val what: String,
    val who: Who?,
    val words: List<String>,
    val from: Long,
    val to: Long,
    val way: String,
    val limit: Int,
    val album: String,
    val ext: List<String>,
    val ref: String,
    val spans: List<LongRange> = emptyList(),
) {
    val period: LongRange get() = from..to

    fun holds(at: Long): Boolean = at in period && (spans.isEmpty() || spans.any { at in it })

    companion object {
        const val ANY = "any"
        const val IN = "in"
        const val OUT = "out"
        const val MISSED = "missed"
        const val UNANSWERED = "unanswered"
        private const val USUAL = 20
        private const val MOST = 200

        fun between(from: Long, to: Long, way: String = ANY, limit: Int = Int.MAX_VALUE): Ask =
            Ask("", "", null, emptyList(), from.coerceAtLeast(0L), to, way, limit, ANY, emptyList(), "")

        fun around(times: List<Long>, reach: Long): Ask {
            val spans = ArrayList<LongRange>()
            for (at in times.sorted()) {
                val last = spans.lastOrNull()?.takeIf { at - reach <= it.last }
                if (last != null) spans[spans.lastIndex] = last.first..at + reach else spans.add(at - reach..at + reach)
            }
            return Ask("", "", null, emptyList(), spans.first().first, spans.last().last, ANY, Int.MAX_VALUE, ANY, emptyList(), "", spans)
        }

        fun of(json: JSONObject): Ask {
            val who = json.optJSONObject("who")?.let { Who(texts(it.optJSONArray("names")), texts(it.optJSONArray("phones"))) }
            val from = json.optLong("from", 0L).coerceAtLeast(0L)
            val to = json.optLong("to", 0L).takeIf { it > 0 } ?: Long.MAX_VALUE
            return Ask(
                id = json.optString("id"),
                what = json.optString("what"),
                who = who?.takeIf { !it.empty },
                words = texts(json.optJSONArray("words")).let { said -> if (who != null && said.all { who.says(it) }) emptyList() else said },
                from = minOf(from, to),
                to = maxOf(from, to),
                way = word(json, "way"),
                limit = json.optInt("limit", USUAL).let { if (it < 1) USUAL else minOf(it, MOST) },
                album = word(json, "album"),
                ext = texts(json.optJSONArray("ext")).map { it.removePrefix(".").lowercase() },
                ref = if (json.isNull("ref")) "" else json.optString("ref"),
            )
        }

        private fun word(json: JSONObject, name: String): String =
            if (json.isNull(name)) ANY else json.optString(name).ifBlank { ANY }

        private fun texts(list: JSONArray?): List<String> =
            if (list == null) emptyList() else (0 until list.length()).filter { !list.isNull(it) }.map { list.optString(it).trim() }.filter { it.isNotEmpty() }
    }
}

class Mark private constructor(private val brands: List<String>, val words: List<String>) {
    fun inside(whole: String): Boolean = (brands.isEmpty() || brands.any { it in whole }) && words.any { it in whole }

    companion object {
        private val WORDS = mapOf(
            "은행" to listOf("입금", "출금", "잔액", "이체"),
            "카드" to listOf("승인", "일시불", "할부"),
            "택배" to listOf("배송", "운송장", "송장"),
            "병원" to listOf("진료", "검진"),
        )
        private val BRANDS = mapOf("국민" to "kb", "농협" to "nh", "기업" to "ibk", "비씨" to "bc", "제일" to "sc")

        fun of(name: String): Mark? {
            val said = Needles.pack(name)
            val (place, words) = WORDS.entries.firstOrNull { said.endsWith(it.key) } ?: return null
            val brands = said.removeSuffix(place).let { listOf(it) + Called.others(it) }.filter { it.isNotEmpty() }
            val same = BRANDS.entries.filter { (name, letters) -> brands.any { name in it || letters in it } }.flatMap { listOf(it.key, it.value) }
            return Mark((brands + same).distinct(), words)
        }
    }
}

class Needles(words: List<String>, private val marks: List<Mark> = emptyList()) {
    val packed: List<String> = words.map { word -> pack(Called.bare(word)).ifEmpty { pack(word) } }.filter { it.isNotEmpty() }.flatMap { listOf(it) + Called.others(it) }.distinct()
    val empty: Boolean get() = packed.isEmpty()

    fun inside(text: String?): Boolean {
        if (empty) return true
        if (text.isNullOrEmpty()) return false
        val whole = pack(text)
        return packed.any { it in whole }
    }

    fun from(text: String?, phone: String): Boolean = inside(text) || inside(phone) || notice(text, phone)

    private fun notice(text: String?, phone: String): Boolean {
        if (marks.isEmpty() || text.isNullOrEmpty() || PhoneNumbers.isMobile(phone)) return false
        val whole = pack(text)
        return AD !in whole && marks.any { it.inside(whole) }
    }

    fun likes(): List<String> =
        (packed + marks.flatMap { it.words }).distinct().map { word -> word.filter { it !in "%_" }.toList().joinToString("%", "%", "%") }

    companion object {
        private const val AD = "(광고)"

        fun pack(text: String): String {
            val out = StringBuilder(text.length)
            for (letter in text) if (!letter.isWhitespace() && letter != '\u200b' && letter != '\ufeff') out.append(letter.lowercaseChar())
            return out.toString()
        }
    }
}
