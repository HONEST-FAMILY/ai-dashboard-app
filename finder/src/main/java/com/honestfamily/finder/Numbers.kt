package com.honestfamily.finder

object Numbers {
    private const val SHORTEST = 7

    fun plain(raw: String?): String {
        if (raw.isNullOrBlank()) return ""
        var digits = raw.filter { it in '0'..'9' }
        if (raw.trim().startsWith("+")) digits = "00$digits"
        if (digits.startsWith("0082")) digits = home(digits.drop(4))
        if (digits.startsWith("8210") && digits.length == 12) digits = home(digits.drop(2))
        return digits
    }

    fun dialable(raw: String?): Boolean = plain(raw).length >= SHORTEST

    fun same(one: String?, other: String?): Boolean {
        val a = plain(one)
        return a.length >= SHORTEST && a == plain(other)
    }

    fun pretty(raw: String?): String {
        val digits = plain(raw)
        val head = when {
            digits.startsWith("02") -> 2
            digits.startsWith("0") -> 3
            else -> 0
        }
        val rest = digits.drop(head)
        if (rest.length !in 7..8) return digits
        return listOf(digits.take(head), rest.dropLast(4), rest.takeLast(4)).filter { it.isNotEmpty() }.joinToString("-")
    }

    private fun home(rest: String) = if (rest.startsWith("0")) rest else "0$rest"
}
