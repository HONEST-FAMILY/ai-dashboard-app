package com.honestfamily.dashboard.act

import java.time.Instant
import java.time.ZoneId

object ClockWords {
    private const val DAYS = "월화수목금토일"

    fun name(clock: Clock): String {
        val kind = if (clock.timer) "타이머" else "알람"
        return when {
            clock.label.isEmpty() -> kind
            clock.label.endsWith(kind) -> clock.label
            else -> "${clock.label} $kind"
        }
    }

    fun title(rows: List<Clock>): String {
        val first = rows.firstOrNull() ?: return "알람"
        val more = if (rows.size > 1) " 외 ${rows.size - 1}개" else ""
        return name(first) + more + if (first.timer) "가 끝났어요" else ""
    }

    fun time(at: Long, zone: ZoneId = ZoneId.systemDefault()): String {
        val time = Instant.ofEpochMilli(at).atZone(zone)
        val hour = if (time.hour % 12 == 0) 12 else time.hour % 12
        return "${if (time.hour < 12) "오전" else "오후"} $hour:${time.minute.toString().padStart(2, '0')}"
    }

    fun days(days: Set<Int>): String = when (days) {
        setOf(1, 2, 3, 4, 5, 6, 7) -> "매일"
        setOf(1, 2, 3, 4, 5) -> "평일"
        setOf(6, 7) -> "주말"
        else -> days.sorted().joinToString("·") { DAYS[it - 1].toString() }
    }
}
