package com.honestfamily.dashboard.look

import java.text.Normalizer
import java.util.Locale

class Called private constructor(val words: List<Word>, val titles: Set<String>, val plain: String, val written: List<String>) {
    val whole: String = words.joinToString("") { it.text }
    val sound: String by lazy { Sounds.of(whole) }

    operator fun plus(other: Called): Called = Called(words + other.words, titles + other.titles, plain + other.plain, written + other.written)

    class Word(val text: String) {
        val given: String? = given(text)
        val bare: String? = NICKNAME.find(text)?.takeIf { it.range.first >= 2 }?.let { text.substring(0, it.range.first) }
        val sound: String by lazy { Sounds.of(text) }
        val givenSound: String? by lazy { given?.let { Sounds.of(it) } }
        val person: Boolean get() = given != null
    }

    companion object {
        private val COMPANY = Regex("㈜|㈔|\\(주\\)|\\(유\\)|\\(사\\)|\\(재\\)|주식회사|유한회사|유한책임회사")
        private val LETTERS = Regex("[a-z]+")
        private val NICKNAME = Regex("(이?(형님|형|누나|언니|오빠|삼촌|이모|아저씨|선배|쌤)|이|야)$")
        private const val SPELLED = 4
        private val SPELLING = listOf(
            "에이", "비", "씨", "디", "이", "에프", "지", "에이치", "아이", "제이", "케이", "엘", "엠",
            "엔", "오", "피", "큐", "알", "에스", "티", "유", "브이", "더블유", "엑스", "와이", "제트",
        )
        private val SURNAMES = (
            "김이박최정강조윤장임한오서신권황안송류유전홍고문양손배백허남심노로하곽성차주우구민진지엄채원천방공현함변염여추도소석선설마길연위표명기반" +
                "라왕금옥육인맹제모탁국어은편용예봉사부경복단피감팽시온태빈"
            ).toSet()
        private val LONG_SURNAMES = setOf("남궁", "황보", "제갈", "사공", "선우", "서문", "독고", "동방")
        private val TITLES = setOf(
            "대표이사", "대표", "부사장", "사장", "부회장", "회장", "이사장", "이사", "상무", "전무", "감사", "본부장", "부장", "차장", "과장",
            "대리", "주임", "계장", "사원", "팀장", "실장", "국장", "부원장", "원장", "센터장", "소장", "지점장", "점장", "지사장", "매니저",
            "선생", "교수", "박사", "변호사", "세무사", "회계사", "노무사", "법무사", "변리사", "기사", "반장", "총무", "간사", "위원장", "위원",
            "의원", "목사", "집사", "권사", "장로", "전도사", "작가", "감독", "피디", "기자", "디자이너", "개발자", "책임", "선임", "수석", "연구원",
            "코치", "관장", "총장", "학장", "조교", "이장", "통장", "프로",
        )
        private val COURTESIES = setOf(
            "사모", "여사", "아저씨", "아줌마", "선배", "후배", "씨", "님", "형", "누나", "언니", "오빠", "쌤", "군", "양",
        )
        private val ENDINGS = (TITLES + COURTESIES).filter { it.length > 1 }.sortedByDescending { it.length }.groupBy { it.last() }

        fun of(text: String): Called {
            val joined = if (text.any { it in '\u1100'..'\u11ff' }) Normalizer.normalize(text, Normalizer.Form.NFC) else text
            val clean = joined.lowercase(Locale.ROOT).let { if (it.any { letter -> letter in "(㈜㈔회" }) COMPANY.replace(it, " ") else it }
            val parts = split(clean)
            val titles = LinkedHashSet<String>()
            val words = parts.mapNotNull { part ->
                val (name, title) = untitled(part)
                if (title in TITLES) titles.add(title!!)
                name
            }
            val kept = words.ifEmpty { parts.map { if (it.length > 2) it.removeSuffix("님") else it } }
            return Called(kept.map { Word(spelled(it)) }, if (words.isEmpty()) emptySet() else titles, parts.joinToString(""), kept)
        }

        private fun split(text: String): List<String> {
            val parts = ArrayList<String>()
            var from = -1
            for (at in 0..text.length) {
                val letter = at < text.length && text[at].isLetterOrDigit()
                if (letter && from < 0) from = at
                if (!letter && from >= 0) {
                    parts.add(text.substring(from, at))
                    from = -1
                }
            }
            return parts
        }

        private fun untitled(part: String): Pair<String?, String?> {
            val polite = if (part.length > 1) part.removeSuffix("님") else part
            if (polite in TITLES || polite in COURTESIES) return null to polite
            val title = ENDINGS[polite.last()]?.firstOrNull { polite.length >= it.length + 2 && polite.endsWith(it) }
            if (title != null) return polite.dropLast(title.length) to title
            if (polite.length >= 3 && polite.last() in "씨쌤") return polite.dropLast(1) to null
            if (polite.length >= 4 && polite.last() == '형') return polite.dropLast(1) to null
            return (if (polite.length >= 2) polite else part) to null
        }

        private fun spelled(part: String): String = if (part.none { it in 'a'..'z' }) part else LETTERS.replace(part) { found ->
            if (found.value.length <= SPELLED) found.value.map { SPELLING[it - 'a'] }.joinToString("") else found.value
        }

        private fun given(text: String): String? = when {
            text.any { it !in '가'..'힣' } -> null
            text.length == 4 && text.take(2) in LONG_SURNAMES -> text.drop(2)
            text.length == 3 && text.first() in SURNAMES -> text.drop(1)
            else -> null
        }
    }
}

object NameMatch {
    const val LEAST = 0.62
    private const val SAME = 1.0
    private const val OTHER_TITLE = 0.98
    private const val WITHIN = 0.96
    private const val GIVEN = 0.95
    private const val NICKNAME = 0.94
    private const val NO_SURNAME = 0.93
    private const val COMPANY = 0.92
    private const val PART = 0.91
    private const val STRONG = 0.9
    private const val SHORTENED = 0.8
    private const val COMPANY_ONLY = 0.66
    private const val ALIKE = 0.89
    private const val SLOPE = 0.24
    private const val EXTRA = 0.04

    fun score(said: Called, name: Called?, nickname: Called?, company: Called?): Double {
        if (said.whole.isEmpty()) return 0.0
        var best = 0.0
        name?.let { best = maxOf(best, pair(said, it)) }
        nickname?.let { best = maxOf(best, pair(said, it)) }
        if (company != null) {
            best = maxOf(best, minOf(COMPANY, pair(said, company)))
            if (name != null && said.words.size > 1) best = maxOf(best, pair(said, name + company))
        }
        return if (best < LEAST) 0.0 else best
    }

    fun alike(one: String, other: String): Double {
        val long = maxOf(one.length, other.length)
        if (long == 0) return 0.0
        val stretch = stretch(long)
        val most = (ALIKE - LEAST) / SLOPE / stretch
        val far = Sounds.distance(one, other, most)
        return if (far > most) 0.0 else ALIKE - SLOPE * far * stretch
    }

    private fun stretch(sounds: Int): Double = when {
        sounds <= 5 -> 1.75
        sounds == 6 -> 1.4
        sounds == 7 -> 1.15
        else -> 8.0 / sounds
    }

    private fun pair(said: Called, saved: Called): Double {
        if (saved.whole.isEmpty()) return 0.0
        if (said.whole == saved.whole || said.plain == saved.plain) {
            return if (said.titles.isNotEmpty() && saved.titles.isNotEmpty() && said.titles.none { it in saved.titles }) OTHER_TITLE else SAME
        }
        if (said.whole.length < 2) return 0.0
        if (said.whole in saved.titles) return STRONG
        var best = words(said, saved)
        if (saved.whole.contains(said.whole)) best = maxOf(best, PART)
        if (said.words.size > 1 || saved.words.size > 1) best = maxOf(best, alike(said.sound, saved.sound))
        return best
    }

    private fun words(said: Called, saved: Called): Double {
        val marks = said.words.map { word -> saved.words.maxOf { word(word, it) } }
        if (marks.size == 1) {
            val mark = marks.single()
            return when {
                saved.words.size == 1 -> mark
                mark == SAME -> WITHIN
                mark >= STRONG -> maxOf(STRONG, mark - EXTRA)
                else -> mark - EXTRA
            }
        }
        val key = said.words.indexOfLast { it.person }.takeIf { it >= 0 } ?: marks.lastIndex
        return when {
            marks.all { it >= LEAST } -> marks.min()
            marks[key] >= LEAST -> marks[key] - EXTRA
            marks.any { it >= STRONG } -> COMPANY_ONLY
            else -> 0.0
        }
    }

    private fun word(said: Called.Word, saved: Called.Word): Double {
        val one = said.text
        val other = saved.text
        if (one == other) return SAME
        if (one.length < 2 || other.length < 2) return 0.0
        if (one == saved.given) return GIVEN
        if (one == saved.bare || said.bare == other || (said.bare != null && said.bare == saved.bare)) return NICKNAME
        if (said.given != null && (said.given == other || said.given == saved.bare)) return NO_SURNAME
        if (said.bare != null && said.bare == saved.given) return NO_SURNAME
        if (other.contains(one)) return PART
        var best = alike(said.sound, saved.sound)
        if (one.length == 2 && saved.given != null) best = maxOf(best, alike(said.sound, saved.givenSound.orEmpty()) - EXTRA)
        if (other.length == 2 && said.given != null) best = maxOf(best, alike(said.givenSound.orEmpty(), saved.sound) - EXTRA)
        if (one.length >= 4 && one.startsWith(other)) best = maxOf(best, SHORTENED)
        return best
    }
}
