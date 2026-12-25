package com.honestfamily.dashboard.act

object SongWords {
    private const val LONGEST = 60
    private val BRACKETS = Regex("""\([^()]*\)|\[[^\[\]]*]|【[^【】]*】|「[^「」]*」|\{[^{}]*\}""")
    private val NOISE = Regex(
        """\b(?:official\s*)?(?:music\s*video|lyrics?\s*video|video|audio|visuali[sz]er)\b|\bofficial\b|\blyrics?\b|\bm/?v\b|\bteaser\b|\b(?:4k|hd|uhd)\b|공식\s*(?:뮤직비디오|영상)|뮤직비디오|(?:한글\s*)?가사(?:\s*영상)?(?=\s|$)""",
        RegexOption.IGNORE_CASE,
    )
    private val EDITION = Regex(
        """\s+-\s+(?=[^-]*(?:remaster|version|live|edit|mix|from\s|feat|single|mono|stereo|bonus|inst|ost|explicit|acoustic))[^-]*$""",
        RegexOption.IGNORE_CASE,
    )
    private val CHANNEL = Regex("""\s*-\s*topic$|\s*vevo$|\s+official(?:\s+channel)?$""", RegexOption.IGNORE_CASE)
    private val QUOTED = Regex("""^(.+?)\s*['‘"“](.+?)['’"”]\s*$""")
    private val EDGE = Regex("""^[\s\-_|:·,~]+|[\s\-_|:·,~]+$""")
    private val VOWEL_DIGITS = setOf('2', '4', '5', '9')

    fun say(title: String?, artist: String?, video: Boolean): String? {
        val whole = tidy(title.orEmpty(), video)
        val pair = if (video) split(whole) else null
        val song = short(pair?.second ?: whole)
        if (song.isEmpty()) return null
        val who = short(pair?.first ?: person(artist.orEmpty()))
        val words = if (who.isEmpty() || who.equals(song, true) || song.startsWith("$who ", true)) song else "${who}의 $song"
        return words + if (closed(song)) "이에요" else "예요"
    }

    fun closed(word: String): Boolean {
        val last = word.lastOrNull { it.isLetterOrDigit() } ?: return false
        if (last in '가'..'힣') return (last - '가') % 28 != 0
        if (last.isDigit()) return last !in VOWEL_DIGITS
        val letters = word.filter { it.isLetterOrDigit() }.lowercase()
        return when (last.lowercaseChar()) {
            'l', 'm', 'n' -> true
            'g' -> letters.endsWith("ng")
            'b', 'c', 'k', 'p', 't' -> {
                val before = letters.dropLast(1)
                before.lastOrNull() in VOWELS && before.dropLast(1).lastOrNull() !in VOWELS || letters.endsWith("ck")
            }
            else -> false
        }
    }

    private fun split(title: String): Pair<String, String>? {
        val parts = title.split(Regex("""\s+[-–—_]\s+"""), 2)
        val found = if (parts.size == 2) parts[0] to parts[1] else QUOTED.find(title)?.let { it.groupValues[1] to it.groupValues[2] }
        return found?.let { tidy(it.first, false) to tidy(it.second, false) }?.takeIf { it.first.isNotEmpty() && it.second.isNotEmpty() }
    }

    private fun tidy(title: String, video: Boolean): String {
        val open = unbracketed(title)
        val cut = if (video) open.split(Regex("""\s*[|｜]\s*""")).first { it.isNotBlank() || open.isBlank() } else open.replace(EDITION, "")
        return edged(cut.replace(NOISE, " ")).ifEmpty { edged(open) }
    }

    private fun person(artist: String): String {
        val name = artist.replace(CHANNEL, "").trim()
        val start = name.indexOfFirst { it.isLetterOrDigit() }
        val front = if (start > 0 && name[0] in "([") name.substringAfter(if (name[0] == '(') ')' else ']', name) else name
        return if (front === name) edged(unbracketed(name)) else edged(name.replace(Regex("""[()\[\]]"""), ""))
    }

    private fun unbracketed(text: String): String {
        var left = text
        while (true) {
            val next = left.replace(BRACKETS, " ")
            if (next == left) break
            left = next
        }
        return if (left.any { it.isLetterOrDigit() }) edged(left) else edged(text.replace(Regex("""[()\[\]【】「」{}]"""), " "))
    }

    private fun edged(text: String): String = text.replace(Regex("""\s+"""), " ").replace(EDGE, "")

    private fun short(text: String): String {
        if (text.length <= LONGEST) return text
        return text.take(LONGEST).substringBeforeLast(' ').ifEmpty { text.take(LONGEST) }
    }

    private val VOWELS = setOf('a', 'e', 'i', 'o', 'u', 'y')
}
