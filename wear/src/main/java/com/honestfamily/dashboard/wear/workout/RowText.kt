package com.honestfamily.dashboard.wear.workout

import java.util.Locale

object RowText {
    private val tail = Regex("^(.*\\S)\\s+(\\d+(?:[.,]\\d+)?\\s?(?:m|km|kg|초|분|회|번|바퀴))$")
    private val aside = Regex("\\s*\\([^)]*\\)")
    private val gap = Regex("(?<!×)(?<!\\d분) (?!×)|(?<=\\d분) (?!\\d+초)")

    fun kg(value: Double): String =
        (if (value % 1.0 == 0.0) value.toLong().toString() else String.format(Locale.US, "%.1f", value).trimEnd('0').trimEnd('.')) + "kg"

    fun span(seconds: Int): String {
        val m = seconds / 60
        val s = seconds % 60
        return when {
            m == 0 -> "${s}초"
            s == 0 -> "${m}분"
            else -> "${m}분 ${s}초"
        }
    }

    fun rest(row: WorkoutRow): String? = if (row.restSec > 0) "쉬는 시간 ${span(row.restSec)}" else null

    fun count(row: WorkoutRow): String? = when {
        row.of <= 1 -> null
        row.kind == WorkoutRow.PHASE && Regex("\\d+/\\d+").containsMatchIn(row.title) -> null
        else -> "${row.n}/${row.of}"
    }

    fun amount(row: WorkoutRow): String =
        listOfNotNull(row.amount.ifEmpty { null }, count(row)).joinToString(" · ")

    fun parts(row: WorkoutRow): List<String> = listOfNotNull(row.amount.ifEmpty { null }, count(row), rest(row))

    fun lines(parts: List<String>, fits: (String) -> Boolean): List<String> {
        val out = ArrayList<String>()
        for (part in parts) {
            val joined = out.lastOrNull()?.let { "$it · $part" }
            when {
                joined != null && fits(joined) -> out[out.size - 1] = joined
                fits(part) -> out += part
                else -> out += pieces(part, fits)
            }
        }
        return out
    }

    private fun pieces(part: String, fits: (String) -> Boolean): List<String> {
        val out = ArrayList<String>()
        for (word in part.split(gap)) {
            val joined = out.lastOrNull()?.let { "$it $word" }
            if (joined != null && fits(joined)) out[out.size - 1] = joined else out += word
        }
        return out
    }

    fun line(row: WorkoutRow): String {
        val text = amount(row)
        return if (text.isEmpty()) row.title else "${row.title} $text"
    }

    fun withWeight(row: WorkoutRow, value: Double): WorkoutRow {
        val old = row.weight ?: return row
        if (old == value) return row
        val from = kg(old)
        val amount = if (row.amount.contains(from)) {
            row.amount.replaceFirst(from, kg(value))
        } else {
            val hand = when (row.unit) {
                "kg_each" -> "덤벨 한 손 "
                "kg_one" -> "덤벨 1개 "
                else -> ""
            }
            hand + kg(value) + (row.reps?.let { " × ${it}회" } ?: "")
        }
        return row.copy(weight = value, amount = amount)
    }

    fun fitTitle(title: String, fits: (String) -> Boolean): String {
        if (fits(title)) return title
        val match = tail.find(title)
        val name = match?.groupValues?.get(1) ?: title
        val end = match?.groupValues?.get(2)?.let { " $it" } ?: ""
        val short = name.replace(aside, "").trim()
        if (short.isNotEmpty() && fits(short + end)) return short + end
        var cut = short.ifEmpty { name }
        while (cut.length > 1) {
            cut = cut.dropLast(1).trimEnd()
            if (fits("$cut…$end")) return "$cut…$end"
        }
        return title
    }

    fun keepWords(text: String): String {
        if (text.none { it in '가'..'힣' }) return text
        val out = StringBuilder(text.length * 2)
        for (i in text.indices) {
            out.append(text[i])
            if (i + 1 < text.length && (text[i] in '가'..'힣' || text[i].isDigit()) && text[i + 1] in '가'..'힣') out.append('\u2060')
        }
        return out.toString()
    }
}
