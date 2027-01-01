package com.honestfamily.finder.ear

object KoreanSounds {
    private class Syllable(var onset: Char, var vowel: Char, var coda: Char)

    private const val NONE = ' '
    private const val ONSETS = "ㄱㄲㄴㄷㄸㄹㅁㅂㅃㅅㅆㅇㅈㅉㅊㅋㅌㅍㅎ"
    private const val VOWELS = "ㅏㅐㅑㅒㅓㅔㅕㅖㅗㅘㅙㅚㅛㅜㅝㅞㅟㅠㅡㅢㅣ"
    private const val CODAS = " ㄱㄲㄳㄴㄵㄶㄷㄹㄺㄻㄼㄽㄾㄿㅀㅁㅂㅄㅅㅆㅇㅈㅊㅋㅌㅍㅎ"
    private const val HEARD_ONSETS = "ㄱㄲㄴㄷㄸㄹㅁㅂㅃㅅㅆㅈㅉㅊㅋㅌㅍㅎ"
    private const val HEARD_VOWELS = "ㅏㅑㅓㅕㅗㅛㅜㅠㅡㅣㅔㅖㅘㅚㅝㅟㅢ"
    private const val HEARD_CODAS = "ㄱㄴㄷㄹㅁㅂㅇ"
    private const val FIRST = 0xAC00
    private const val LAST = 0xD7A3

    const val COUNT = 1 + HEARD_ONSETS.length + HEARD_VOWELS.length + HEARD_CODAS.length

    private val merged = mapOf('ㅐ' to 'ㅔ', 'ㅒ' to 'ㅖ', 'ㅙ' to 'ㅚ', 'ㅞ' to 'ㅚ')
    private val plain = mapOf('ㅑ' to 'ㅏ', 'ㅕ' to 'ㅓ', 'ㅛ' to 'ㅗ', 'ㅠ' to 'ㅜ')
    private val split = mapOf(
        'ㄳ' to "ㄱㅆ", 'ㄵ' to "ㄴㅈ", 'ㄶ' to " ㄴ", 'ㄺ' to "ㄹㄱ", 'ㄻ' to "ㄹㅁ", 'ㄼ' to "ㄹㅂ", 'ㄽ' to "ㄹㅆ", 'ㄾ' to "ㄹㅌ", 'ㄿ' to "ㄹㅍ", 'ㅀ' to " ㄹ", 'ㅄ' to "ㅂㅆ",
    )
    private val closed = listOf("ㄱㄲㅋㄳㄺ" to 'ㄱ', "ㄷㅅㅆㅈㅊㅌㅎ" to 'ㄷ', "ㅂㅍㅄㄿ" to 'ㅂ', "ㄹㄼㄽㄾㅀ" to 'ㄹ', "ㅁㄻ" to 'ㅁ', "ㄴㄵㄶ" to 'ㄴ', "ㅇ" to 'ㅇ', " " to NONE)
        .flatMap { (from, to) -> from.map { it to to } }.toMap()
    private val breathed = mapOf('ㄱ' to 'ㅋ', 'ㄷ' to 'ㅌ', 'ㅂ' to 'ㅍ', 'ㅈ' to 'ㅊ')
    private val tense = mapOf('ㄱ' to 'ㄲ', 'ㄷ' to 'ㄸ', 'ㅂ' to 'ㅃ', 'ㅅ' to 'ㅆ', 'ㅈ' to 'ㅉ')
    private val nasal = mapOf('ㄱ' to 'ㅇ', 'ㄷ' to 'ㄴ', 'ㅂ' to 'ㅁ')

    private const val RIEUL = 8

    private fun coda(letter: Char): Int = (letter.code - FIRST) % CODAS.length

    fun fits(word: String, ending: String): Boolean {
        val shut = word.lastOrNull()?.takeIf { it.code in FIRST..LAST }?.let { coda(it) } ?: return true
        return when (ending) {
            "을", "이", "은", "아" -> shut != 0
            "를", "가", "는", "야" -> shut == 0
            "로" -> shut == 0 || shut == RIEUL
            "으로" -> shut != 0 && shut != RIEUL
            else -> true
        }
    }

    fun carried(sound: Int): Int {
        val first = 1 + HEARD_ONSETS.length + HEARD_VOWELS.length
        val onset = if (sound < first) -1 else HEARD_ONSETS.indexOf(HEARD_CODAS[sound - first])
        return if (onset < 0) -1 else 1 + onset
    }

    fun sayable(text: String): Boolean = text.any { it != ' ' } && text.all { it == ' ' || it.code in FIRST..LAST }

    fun of(text: String): IntArray = text.split(' ').flatMap { word ->
        val all = word.filter { it.code in FIRST..LAST }.map {
            val at = it.code - FIRST
            Syllable(ONSETS[at / 588], VOWELS[at / 28 % 21], CODAS[at % 28])
        }
        all.forEachIndexed { i, one -> meet(one, all.getOrNull(i + 1)) }
        all.flatMap { heard(it) }
    }.toIntArray()

    private fun meet(one: Syllable, next: Syllable?) {
        val coda = one.coda
        val shut = closed.getValue(coda)
        if (next == null) {
            one.coda = shut
            return
        }
        val onset = next.onset
        if (onset == 'ㅇ' && coda != NONE && coda != 'ㅇ') {
            carry(one, next)
            return
        }
        if (coda == 'ㅎ' || coda == 'ㄶ' || coda == 'ㅀ') {
            breathe(one, next)
            return
        }
        if (onset == 'ㅎ' && coda != NONE && puff(one, next, shut)) return
        one.coda = when {
            shut in nasal && onset in "ㄴㅁ" -> nasal.getValue(shut)
            shut in nasal && onset == 'ㄹ' -> nasal.getValue(shut).also { next.onset = 'ㄴ' }
            shut in nasal -> shut.also { next.onset = tense[onset] ?: onset }
            shut == 'ㄴ' && onset == 'ㄹ' -> 'ㄹ'
            shut == 'ㄹ' && onset == 'ㄴ' -> shut.also { next.onset = 'ㄹ' }
            (shut == 'ㅁ' || shut == 'ㅇ') && onset == 'ㄹ' -> shut.also { next.onset = 'ㄴ' }
            else -> shut
        }
    }

    private fun carry(one: Syllable, next: Syllable) {
        val coda = one.coda
        val pair = split[coda]
        when {
            coda == 'ㅎ' -> one.coda = NONE
            pair != null -> {
                one.coda = pair[0]
                next.onset = pair[1]
            }
            else -> {
                one.coda = NONE
                next.onset = if (next.vowel == 'ㅣ' && coda == 'ㄷ') 'ㅈ' else if (next.vowel == 'ㅣ' && coda == 'ㅌ') 'ㅊ' else coda
            }
        }
        if (coda == 'ㄾ' && next.vowel == 'ㅣ') next.onset = 'ㅊ'
    }

    private fun breathe(one: Syllable, next: Syllable) {
        val coda = one.coda
        val left = if (coda == 'ㄶ') 'ㄴ' else if (coda == 'ㅀ') 'ㄹ' else NONE
        val strong = if (next.onset == 'ㅅ') 'ㅆ' else breathed[next.onset]
        if (strong != null) {
            next.onset = strong
            one.coda = left
            return
        }
        one.coda = if (next.onset == 'ㄴ') (if (left == NONE) 'ㄴ' else left) else if (coda == 'ㅎ') 'ㄷ' else left
        if (one.coda == 'ㄹ' && next.onset == 'ㄴ') next.onset = 'ㄹ'
    }

    private fun puff(one: Syllable, next: Syllable, shut: Char): Boolean {
        val coda = one.coda
        val (left, onset) = when {
            coda == 'ㅈ' -> NONE to 'ㅊ'
            coda == 'ㄵ' -> 'ㄴ' to 'ㅊ'
            coda == 'ㄼ' -> 'ㄹ' to 'ㅍ'
            coda == 'ㄺ' -> 'ㄹ' to 'ㅋ'
            next.vowel == 'ㅣ' && (coda == 'ㄷ' || coda == 'ㅌ') -> NONE to 'ㅊ'
            shut in "ㄱㄷㅂ" -> NONE to breathed.getValue(shut)
            else -> return false
        }
        one.coda = left
        next.onset = onset
        return true
    }

    private fun heard(one: Syllable): List<Int> {
        var vowel = merged[one.vowel] ?: one.vowel
        if (vowel == 'ㅖ' && one.onset != 'ㅇ') vowel = 'ㅔ'
        if (vowel == 'ㅢ' && one.onset != 'ㅇ') vowel = 'ㅣ'
        if (one.onset in "ㅈㅉㅊ") vowel = plain[vowel] ?: vowel
        val row = ArrayList<Int>(3)
        if (one.onset != 'ㅇ') row.add(1 + HEARD_ONSETS.indexOf(one.onset))
        row.add(1 + HEARD_ONSETS.length + HEARD_VOWELS.indexOf(vowel))
        if (one.coda != NONE) row.add(1 + HEARD_ONSETS.length + HEARD_VOWELS.length + HEARD_CODAS.indexOf(one.coda))
        return row
    }
}
