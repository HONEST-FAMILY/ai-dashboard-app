package com.honestfamily.dashboard.wear.work

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

object WorkDay {
    const val STARTS_AT = 5
    private const val MINUTE = 60_000L
    private const val SHIFT = STARTS_AT * 60 * MINUTE
    private val zone: ZoneId = ZoneId.of("Asia/Seoul")

    fun of(ms: Long): String = date(ms).toString()

    fun next(day: String): String = LocalDate.parse(day).plusDays(1).toString()

    fun minute(ms: Long): Int = ((ms - midnight(ms)) / MINUTE).toInt()

    fun hour(ms: Long): Int = Instant.ofEpochMilli(ms).atZone(zone).hour

    fun start(ms: Long): Long = midnight(ms) + SHIFT

    fun at(ms: Long, minute: Int): Long = midnight(ms) + minute * MINUTE

    fun untilNext(ms: Long): Long = start(ms) + 24 * 60 * MINUTE - ms + 2000

    private fun date(ms: Long): LocalDate = Instant.ofEpochMilli(ms - SHIFT).atZone(zone).toLocalDate()

    private fun midnight(ms: Long): Long = date(ms).atStartOfDay(zone).toInstant().toEpochMilli()
}
