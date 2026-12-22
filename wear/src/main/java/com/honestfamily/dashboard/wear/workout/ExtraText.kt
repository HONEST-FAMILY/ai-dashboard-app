package com.honestfamily.dashboard.wear.workout

object ExtraText {
    private val words = linkedMapOf(
        "한" to 1, "두" to 2, "세" to 3, "네" to 4, "다섯" to 5,
        "여섯" to 6, "일곱" to 7, "여덟" to 8, "아홉" to 9, "열" to 10,
    )
    private val names = words.keys.joinToString("|")
    private const val TIME = "(?:(\\d{1,2})\\s*분)?\\s*(?:(\\d{1,3})\\s*초)?"
    private const val PAUSE = "(?:휴식|쉬는\\s*시간|쉬기|쉬고|쉬었다가?|쉼)"
    private val restAfter = Regex("$TIME\\s*(?:씩\\s*)?$PAUSE(?:은|는|을|를|이다|으로|요)?")
    private val restBefore = Regex("$PAUSE(?:은|는|을|를)?\\s*$TIME")
    private val setWord = Regex("(?:(\\d{1,2})|($names))\\s*(?:세트|셋트|셋|set)(?:씩|를|을|이다|요)?", RegexOption.IGNORE_CASE)
    private val times = Regex("[x×*]\\s*(\\d{1,2})(?!\\s*(?:kg|회|m|초|분))", RegexOption.IGNORE_CASE)
    private val turns = Regex("(?:(\\d{1,2})|($names))\\s*번(?:씩|을|이다|요)?")
    private val work = Regex("(?:(\\d{1,2})\\s*분)(?:\\s*(\\d{1,3})\\s*초)?|(\\d{1,3})\\s*초")

    fun parse(text: String, at: Long): Extra? {
        var line = text.replace(Regex("\\s+"), " ").trim()
        var rest = 0
        var sets: Int? = null
        var hold = 0

        for (pattern in listOf(restAfter, restBefore)) {
            val hit = pattern.findAll(line).firstOrNull { seconds(it.groupValues[1], it.groupValues[2]) > 0 } ?: continue
            rest = seconds(hit.groupValues[1], hit.groupValues[2]).coerceAtMost(1800)
            line = line.replace(hit.value, " ")
            break
        }

        val group = setWord.find(line) ?: times.find(line) ?: turns.find(line)
        if (group != null) {
            sets = group.groupValues[1].toIntOrNull() ?: words[group.groupValues.getOrNull(2)]
            line = line.replace(group.value, " ")
        }

        work.find(line)?.let { hit ->
            val value = seconds(hit.groupValues[1], hit.groupValues[2]) + (hit.groupValues[3].toIntOrNull() ?: 0)
            if (value > 0) {
                hold = value.coerceAtMost(7200)
                line = line.replace(hit.value, " ")
            }
        }

        val title = line
            .replace(Regex("\\s*,\\s*"), " ")
            .replace(Regex("\\s+"), " ")
            .trim(' ', '\t', ',', '.', '·', '/', '-', '—')
            .take(60)
            .trim()
        if (title.isEmpty()) return null
        return Extra(title, (sets ?: 1).coerceIn(1, 20), rest, hold, false, at)
    }

    private fun seconds(minutes: String, seconds: String): Int =
        (minutes.toIntOrNull() ?: 0) * 60 + (seconds.toIntOrNull() ?: 0)
}
