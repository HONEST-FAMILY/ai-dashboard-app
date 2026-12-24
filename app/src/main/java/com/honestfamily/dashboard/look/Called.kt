package com.honestfamily.dashboard.look

import java.text.Normalizer
import java.util.Locale

class Called private constructor(val words: List<Word>, val titles: Set<String>, val plain: String, val families: Set<String>, val nameless: Boolean) {
    val whole: String = words.joinToString("") { it.text }
    val sound: String by lazy { Sounds.of(whole) }
    val written: List<String> get() = words.map { it.written }
    val rank: Word? = words.firstOrNull { it.title != null }
    val others: List<Word> get() = words.filter { it.title == null }

    operator fun plus(other: Called): Called {
        val named = listOf(this, other).filter { !it.nameless }.ifEmpty { listOf(this) }
        return Called(named.flatMap { it.words }, titles + other.titles, plain + other.plain, families, nameless && other.nameless)
    }

    class Word(val written: String, val title: String? = null) {
        val text: String = spelled(written)
        val given: String? = if (title == null) given(text) else null
        val family: String? = if (title == null) given?.let { text.dropLast(it.length) } else text.take(1)
        val bare: String? = NICKNAME.find(text)?.takeIf { it.range.first >= 2 }?.let { text.substring(0, it.range.first) }
        val sound: String by lazy { Sounds.of(text) }
        val givenSound: String? by lazy { given?.let { Sounds.of(it) } }
        val person: Boolean get() = given != null || title != null
    }

    companion object {
        private val COMPANY = Regex("㈜|㈔|\\(주\\)|\\(유\\)|\\(사\\)|\\(재\\)|주식회사|유한회사|유한책임회사")
        private val LETTERS = Regex("[a-z]+")
        private val NICKNAME = Regex("(이?(형님|형|누나|언니|오빠|삼촌|이모|아저씨|선배|쌤)|이|야)$")
        private const val SPELLED = 4
        private const val CLEAR = "엘엠엔큐씨"
        private val SPELLING = listOf(
            "에이", "비", "씨", "디", "이", "에프", "지", "에이치", "아이", "제이", "케이", "엘", "엠",
            "엔", "오", "피", "큐", "알", "에스", "티", "유", "브이", "더블유", "엑스", "와이", "제트",
        )
        private val SURNAMES = (
            "김이박최정강조윤장임한오서신권황안송류유전홍고문양손배백허남심노로하곽성차주우구민진지엄채원천방공현함변염여추도소석선설마길연위표명기반" +
                "라왕금옥육인맹제모탁국어은편용예봉사부경복단피감팽시온태빈"
            ).toSet()
        private const val NEVER_GIVEN = "김이박최강장황송손곽허류"
        private val LONG_SURNAMES = setOf("남궁", "황보", "제갈", "사공", "선우", "서문", "독고", "동방")
        private val TITLES = setOf(
            "대표이사", "대표", "부사장", "사장", "부회장", "회장", "이사장", "이사", "상무", "전무", "감사", "본부장", "부장", "차장", "과장",
            "대리", "주임", "계장", "사원", "팀장", "실장", "국장", "부원장", "원장", "센터장", "소장", "지점장", "점장", "지사장", "매니저",
            "선생", "교수", "박사", "변호사", "세무사", "회계사", "노무사", "법무사", "변리사", "기사", "반장", "총무", "간사", "위원장", "위원",
            "의원", "목사", "집사", "권사", "장로", "전도사", "작가", "감독", "피디", "기자", "디자이너", "개발자", "책임", "선임", "수석", "연구원",
            "코치", "관장", "총장", "학장", "조교", "이장", "통장", "프로", "부팀장", "파트장", "사무장", "처장", "단장", "교장", "교감", "강사", "고문",
            "주무관", "사무관", "서기관", "조사관", "간호사", "약사", "중개사", "설계사", "지배인", "담당자", "담당",
            "사모", "여사", "아저씨", "아줌마", "선배", "후배", "누나", "언니", "오빠",
        )
        private val ALIASES = mapOf("대표이사" to "대표", "pd" to "피디")
        private val COURTESIES = setOf("씨", "님", "형", "쌤", "군", "양")
        private val ENDINGS = (TITLES + ALIASES.keys).sortedByDescending { it.length }.groupBy { it.last() }
        private const val CHAIR = "이사장"

        fun of(text: String): Called {
            val joined = if (text.any { it in '\u1100'..'\u11ff' }) Normalizer.normalize(text, Normalizer.Form.NFC) else text
            val clean = joined.lowercase(Locale.ROOT).let { if (it.any { letter -> letter in "(㈜㈔회" }) COMPANY.replace(it, " ") else it }
            val parts = join(split(clean))
            val titles = LinkedHashSet<String>()
            val words = parts.mapNotNullTo(ArrayList()) { (part, apart) -> word(part, apart, titles) }
            if (CHAIR in titles && words.none { it.person }) words.add(Word(CHAIR, "사장").also { titles.add("사장") })
            val own = words.mapNotNull { it.family }
            val glued = if (own.isEmpty() || parts.size == 1) parts.flatMap { glued(it.first) } else emptyList()
            val families = (own + glued).ifEmpty { words.map { it.text }.filter { it.length == 2 && it[0] in SURNAMES }.map { it.take(1) } }.toSet()
            val kept = words.ifEmpty { parts.map { (part) -> Word(if (part.length > 2) part.removeSuffix("님") else part) } }
            return Called(kept, titles, parts.joinToString("") { spelled(it.first) }, families, words.isEmpty())
        }

        private fun glued(part: String): List<String> {
            val titles = LinkedHashSet<String>()
            val name = untitled(part, titles)?.let { spelled(it) }.orEmpty()
            if (titles.isEmpty() || name.length < 3) return emptyList()
            val tail = if (name.length > 4) name.takeLast(3) else name
            val full = given(tail) != null
            return listOfNotNull(
                tail.first().takeIf { full && name.length > 4 },
                name.last().takeIf { if (full) it in NEVER_GIVEN else it in SURNAMES },
            ).map { it.toString() }
        }

        fun bare(text: String): String = COMPANY.replace(text, " ")

        fun others(word: String): List<String> = spelled(word).let { if (it == word) lettered(word) else listOf(it) }

        private fun lettered(word: String): List<String> {
            val made = ArrayList<String>()
            val letters = StringBuilder()
            var at = 0
            var clear = false
            while (letters.length < SPELLED) {
                val name = SPELLING.filter { word.startsWith(it, at) }.maxByOrNull { it.length } ?: break
                clear = clear || name.length > 1 || (name in CLEAR && word.first() !in SURNAMES)
                letters.append('a' + SPELLING.indexOf(name))
                at += name.length
                if (clear && letters.length > 1) made.add(letters.toString() + word.substring(at))
            }
            return made
        }

        private fun join(parts: List<String>): List<Pair<String, Boolean>> {
            val joined = ArrayList<Pair<String, Boolean>>()
            for (part in parts) {
                val family = joined.lastOrNull()?.first?.takeIf { it.length == 1 && it[0] in SURNAMES }
                val titles = LinkedHashSet<String>()
                val called = family != null && untitled(part, titles) == null && titles.isNotEmpty()
                if (called) joined[joined.lastIndex] = family + part to true else joined.add(part to false)
            }
            return joined
        }

        private fun word(part: String, apart: Boolean, titles: MutableSet<String>): Word? {
            val polite = polite(part)
            val title = if (apart || polite !in TITLES) ranked(polite) else null
            val name = if (title != null) polite else untitled(part, titles) ?: return null
            return Word(name, (title ?: ranked(name))?.also { titles.add(it) })
        }

        private fun ranked(name: String): String? = if (name.length >= 3 && name[0] in SURNAMES) title(name.drop(1)) else null

        private fun title(text: String): String? = ALIASES[text] ?: text.takeIf { it in TITLES }

        private fun polite(part: String): String = if (part.length > 1) part.removeSuffix("님") else part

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

        private fun untitled(part: String, titles: MutableSet<String>): String? {
            var left = polite(part)
            while (true) {
                val whole = title(left)
                if (whole != null) titles.add(whole)
                if (whole != null || left in COURTESIES) return null
                val end = ENDINGS[left.last()]?.firstOrNull { left.length >= it.length + 2 && left.endsWith(it) } ?: break
                titles.add(ALIASES[end] ?: end)
                left = left.dropLast(end.length)
            }
            return when {
                left.length >= 3 && left.last() in "씨쌤" -> left.dropLast(1)
                left.length >= 4 && left.last() == '형' -> left.dropLast(1)
                left.length >= 2 -> left
                else -> part
            }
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
    const val STRONG = 0.9
    const val SHORTENED = 0.8
    private const val SAME = 1.0
    private const val OTHER_TITLE = 0.98
    private const val WITHIN = 0.96
    private const val GIVEN = 0.95
    private const val NICKNAME = 0.94
    private const val NO_SURNAME = 0.93
    private const val COMPANY = 0.92
    private const val PART = 0.91
    private const val COMPANY_ONLY = 0.66
    private const val FAMILY_ONLY = 0.64
    private const val ALIKE = 0.89
    private const val SLOPE = 0.24
    private const val EXTRA = 0.04
    private val OWNERS = setOf("대표", "사장")

    fun score(said: Called, name: Called?, nickname: Called?, company: Called?): Double {
        if (said.whole.isEmpty()) return 0.0
        val titled = said.nameless || said.rank != null
        var best = nickname?.let { pair(said, it) } ?: 0.0
        if (name != null) {
            val own = pair(said, name)
            best = maxOf(best, if (company != null && own < SAME && titled) pair(said, name + company) else own)
        }
        if (company != null && !titled) {
            best = maxOf(best, minOf(COMPANY, pair(said, company)))
            if (name != null && said.words.size > 1) best = maxOf(best, pair(said, name + company))
        }
        if (best >= STRONG && best < OTHER_TITLE && said.titles.isNotEmpty() && !titled && !person(said, name)) {
            best = if (listOfNotNull(name, nickname, company).any { common(said, it) }) maxOf(best, WITHIN) else STRONG
        }
        return if (best < LEAST) 0.0 else best
    }

    fun family(said: Called, name: Called, company: Called?): Double {
        val rank = said.rank ?: return 0.0
        if (rank.family !in name.families) return 0.0
        if (said.others.isEmpty()) return if (rank.title in OWNERS && (name.titles + company?.titles.orEmpty()).any { it in OWNERS }) SHORTENED else FAMILY_ONLY
        return if (placed(said, if (company == null) name else name + company)) SHORTENED else 0.0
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
            return if (said.titles.isNotEmpty() && saved.titles.isNotEmpty() && !common(said, saved)) OTHER_TITLE else SAME
        }
        if (said.whole.length < 2) return 0.0
        val rank = said.rank
        if (rank != null) ranked(said, rank, saved).let { if (it > 0) return it }
        if (said.whole in saved.titles || (said.nameless && common(said, saved))) return STRONG
        var best = words(said, saved)
        if (saved.whole.contains(said.whole)) best = maxOf(best, PART)
        val rivals = rank != null && saved.rank != null && rank.title != saved.rank.title
        if (!rivals && (said.words.size > 1 || saved.words.size > 1)) best = maxOf(best, alike(said.sound, saved.sound))
        return best
    }

    private fun ranked(said: Called, rank: Called.Word, saved: Called): Double {
        if (!common(said, saved)) return 0.0
        val placed = placed(said, saved)
        if (rank.family in saved.families) return if (placed) WITHIN else if (saved.words.size > 1) SHORTENED else STRONG
        return if (placed) saved.families.maxOfOrNull { alike(rank.sound, Sounds.of(it + rank.text.drop(1))) } ?: 0.0 else 0.0
    }

    private fun person(said: Called, name: Called?): Boolean =
        said.words.any { it.person } && name?.words.orEmpty().filter { it.person }.all { saved -> said.words.any { word(it, saved) >= LEAST } }

    private fun common(said: Called, saved: Called): Boolean = said.titles.any { it in saved.titles }

    private fun placed(said: Called, saved: Called): Boolean = said.others.all { one -> saved.words.any { word(one, it) >= LEAST } }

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
        if (said.title != null && saved.title != null && said.title != saved.title) return 0.0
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
