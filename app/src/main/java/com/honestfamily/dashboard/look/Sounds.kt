package com.honestfamily.dashboard.look

object Sounds {
    private const val ONSETS = "ㄱㄲㄴㄷㄸㄹㅁㅂㅃㅅㅆㅇㅈㅉㅊㅋㅌㅍㅎ"
    private const val VOWELS = "ㅏㅐㅑㅒㅓㅔㅕㅖㅗㅘㅙㅚㅛㅜㅝㅞㅟㅠㅡㅢㅣ"
    private const val CLOSED = "-KKKNNNTLKMLLLPLMPPTTGTTKTP-"
    private const val LINKED = "-ㄱㄲㅅㄴㅈㄴㄷㄹㄱㅁㅂㅅㅌㅍㄹㅁㅂㅅㅅㅆGㅈㅊㅋㅌㅍ-"
    private const val NONE = '-'
    private const val FAR = 1.2
    private const val NEVER = 3.0

    private val vowelsNear = near(
        0.05 to "ㅐㅔ ㅒㅖ ㅙㅚ ㅙㅞ ㅚㅞ",
        0.1 to "ㅖㅔ ㅖㅐ ㅒㅐ ㅒㅔ",
        0.2 to "ㅢㅣ",
        0.25 to "ㅟㅢ",
        0.3 to "ㅟㅣ ㅚㅔ ㅚㅐ ㅙㅐ ㅙㅔ ㅞㅔ ㅞㅐ",
        0.35 to "ㅓㅕ ㅗㅛ ㅜㅠ ㅘㅏ ㅝㅓ ㅢㅡ ㅓㅗ",
        0.4 to "ㅏㅑ ㅓㅡ ㅡㅜ",
        0.45 to "ㅛㅠ ㅕㅛ",
        0.5 to "ㅗㅜ ㅝㅗ ㅘㅗ ㅟㅜ ㅢㅔ ㅢㅐ ㅕㅖ",
        0.55 to "ㅝㅜ",
        0.6 to "ㅏㅓ ㅣㅡ ㅕㅠ ㅑㅕ ㅘㅝ ㅚㅗ",
        0.7 to "ㅣㅔ ㅏㅐ",
        0.8 to "ㅣㅐ ㅓㅐ ㅓㅔ ㅕㅔ ㅑㅛ",
        0.85 to "ㅓㅜ",
    )

    private val consonantsNear = near(
        0.15 to "ㅅㅆ",
        0.25 to "ㄱㅋ ㄱㄲ ㄲㅋ ㄷㅌ ㄷㄸ ㄸㅌ ㅂㅍ ㅂㅃ ㅃㅍ ㅈㅊ ㅈㅉ ㅉㅊ",
        0.3 to "Kㄱ Nㄴ Lㄹ Mㅁ Pㅂ",
        0.35 to "ㄴㄹ MN NG MG",
        0.4 to "Tㄷ Tㅅ Tㅈ Tㅊ Tㅌ Kㅋ Kㄲ Pㅍ",
        0.45 to "KT KP TP",
        0.5 to "ㅎㅋ ㅎㅍ LN KG TN PM",
        0.6 to "ㄴㅁ ㄴㄷ",
        0.7 to "ㅅㅈ ㅅㅊ ㅆㅉ ㅆㅊ ㅈㄷ ㅊㅌ ㄱㅎ ㄹㄷ ㅅㅎ LM LG LT",
        0.8 to "ㅁㅂ KN KM PN TM TG PG KL PL",
        0.9 to "ㄱㄷ ㅂㄷ ㄱㅂ ㅋㅌ ㅌㅍ ㅋㅍ",
    )

    private val lost = mapOf(
        'G' to 0.5, 'L' to 0.5, 'T' to 0.5, 'N' to 0.55, 'K' to 0.55, 'M' to 0.6, 'P' to 0.6,
        'ㅎ' to 0.3, 'ㄹ' to 0.5, 'ㄴ' to 0.6, 'ㅁ' to 0.9,
    )

    fun of(text: String): String {
        val out = StringBuilder()
        var before = NONE
        for (at in text.indices) {
            val letter = text[at]
            if (letter !in '가'..'힣') {
                out.append(letter)
                before = NONE
                continue
            }
            val code = letter - '가'
            val next = text.getOrNull(at + 1)?.takeIf { it in '가'..'힣' }?.let { ONSETS[(it - '가') / 588] }
            begin(before, ONSETS[code / 588])?.let { out.append(it) }
            out.append(VOWELS[code % 588 / 28])
            val end = code % 28
            end(end, next)?.let { out.append(it) }
            before = if (end == 27 || end == 6 || end == 15) 'ㅎ' else CLOSED[end]
        }
        return out.toString()
    }

    fun distance(one: String, other: String, most: Double): Double {
        if (one == other) return 0.0
        val (long, short) = if (one.length >= other.length) one to other else other to one
        var line = DoubleArray(short.length + 1)
        var next = DoubleArray(short.length + 1)
        for (at in short.indices) line[at + 1] = line[at] + gone(short[at])
        for (letter in long) {
            next[0] = line[0] + gone(letter)
            var least = next[0]
            for (at in short.indices) {
                next[at + 1] = minOf(line[at] + swap(letter, short[at]), line[at + 1] + gone(letter), next[at] + gone(short[at]))
                if (next[at + 1] < least) least = next[at + 1]
            }
            if (least > most) return least
            val spare = line
            line = next
            next = spare
        }
        return line[short.length]
    }

    private fun begin(before: Char, onset: Char): Char? = when (onset) {
        'ㅇ' -> null
        'ㄹ' -> if (before in "KTPMG") 'ㄴ' else 'ㄹ'
        'ㄴ' -> if (before == 'L') 'ㄹ' else 'ㄴ'
        'ㅎ' -> when (before) {
            'K' -> 'ㅋ'
            'T' -> 'ㅌ'
            'P' -> 'ㅍ'
            else -> 'ㅎ'
        }
        'ㄱ' -> if (before == 'ㅎ') 'ㅋ' else 'ㄱ'
        'ㄷ' -> if (before == 'ㅎ') 'ㅌ' else 'ㄷ'
        'ㅈ' -> if (before == 'ㅎ') 'ㅊ' else 'ㅈ'
        else -> onset
    }

    private fun end(end: Int, next: Char?): Char? {
        val closed = CLOSED[end]
        val sound = when {
            next == 'ㅇ' -> LINKED[end]
            next == 'ㅎ' && closed in "KTP" -> NONE
            next == 'ㄴ' || next == 'ㅁ' || (next == 'ㄹ' && closed != 'N') -> when (closed) {
                'K' -> 'G'
                'T' -> 'N'
                'P' -> 'M'
                else -> closed
            }
            next == 'ㄹ' -> 'L'
            else -> closed
        }
        return sound.takeIf { it != NONE }
    }

    private fun swap(one: Char, other: Char): Double = when {
        one == other -> 0.0
        vowel(one) != vowel(other) -> NEVER
        vowel(one) -> vowelsNear[pair(one, other)] ?: FAR
        else -> consonantsNear[pair(one, other)] ?: FAR
    }

    private fun gone(sound: Char): Double = lost[sound] ?: if (vowel(sound)) FAR else 1.1

    private fun vowel(sound: Char): Boolean = sound in 'ㅏ'..'ㅣ'

    private fun pair(one: Char, other: Char): Int =
        if (one < other) one.code shl 16 or other.code else other.code shl 16 or one.code

    private fun near(vararg rows: Pair<Double, String>): Map<Int, Double> =
        rows.flatMap { (cost, pairs) -> pairs.split(' ').map { pair(it[0], it[1]) to cost } }.toMap()
}
