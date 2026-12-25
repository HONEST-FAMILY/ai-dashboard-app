package com.honestfamily.dashboard.act

object Dial {
    private val URGENT = setOf("112", "119", "111", "113", "117", "118", "122", "125", "127", "128", "129", "182", "110", "911", "999", "000")
    private const val PAID = "060"

    fun number(text: String): String? {
        val kept = text.filter { it.isDigit() || it == '+' }
        val plain = text.all { it.isDigit() || it in "+-. ()" } && kept.lastIndexOf('+') <= 0
        return kept.takeIf { plain && it.count { c -> c.isDigit() } in 3..15 }
    }

    fun refused(number: String): Boolean {
        val digits = local(number)
        val short = digits.length <= 6 && URGENT.any { digits.endsWith(it) } && (digits.length <= 3 || digits.startsWith("0"))
        return digits in URGENT || short || digits.startsWith(PAID)
    }

    private fun local(number: String): String {
        val digits = number.filter { it.isDigit() }
        return if (number.startsWith("+82") || digits.startsWith("0082")) "0" + digits.removePrefix("00").removePrefix("82").removePrefix("0") else digits
    }
}
