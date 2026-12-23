package com.honestfamily.dashboard

import org.json.JSONException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.text.SimpleDateFormat
import java.util.Locale

class RemindersTest {
    private fun time(text: String) = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).parse(text)!!.time

    private val now = time("2026-12-24 12:00")

    private fun schedules(vararg rows: String) = Reminders.ofSchedules("""{"data":[${rows.joinToString(",")}]}""", now)

    private fun alarms(vararg rows: String) = Reminders.ofAlarms("""{"data":[${rows.joinToString(",")}]}""", now)

    @Test
    fun `each time before a schedule is one alert`() {
        val rows = schedules("""{"id":12,"title":"치과 예약","scheduled_date":"2026-12-24","start_minute":900,"is_done":false,"reminders":[0,10,60,1440]}""")
        assertEquals(listOf("2026-12-24 15:00", "2026-12-24 14:50", "2026-12-24 14:00").map { time(it) }, rows.map { it.at })
        assertEquals(listOf("곧 시작 (15:00)", "10분 뒤 시작 (15:00)", "1시간 뒤 시작 (15:00)"), rows.map { it.text })
        assertEquals(listOf(1_200_000, 1_200_010, 1_200_060), rows.map { it.code })
        assertEquals("REMINDER_1200010", rows[1].key)
        assertNull(rows[1].tag)
        assertEquals("치과 예약", rows[1].title)
    }

    @Test
    fun `a whole day begins at nine`() {
        val rows = schedules("""{"id":3,"title":"소풍","scheduled_date":"2026-12-26","start_minute":null,"reminders":[1440,60]}""")
        assertEquals(listOf(time("2026-12-25 09:00"), time("2026-12-26 08:00")), rows.map { it.at })
        assertEquals("1일 뒤 예정된 일정이에요", rows[0].text)
    }

    @Test
    fun `done, without alerts and broken days are left out`() {
        assertTrue(
            schedules(
                """{"id":1,"title":"끝난 일","scheduled_date":"2026-12-25","start_minute":600,"is_done":true,"reminders":[10]}""",
                """{"id":2,"title":"알림 없음","scheduled_date":"2026-12-25","start_minute":600}""",
                """{"id":3,"title":"날짜 없음","scheduled_date":"","start_minute":600,"reminders":[10]}""",
                """{"id":4,"title":"지난 일","scheduled_date":"2026-12-24","start_minute":600,"reminders":[10]}""",
            ).isEmpty()
        )
    }

    @Test
    fun `an alert that repeats is one row each time`() {
        val noon = time("2026-12-25 12:00")
        val next = time("2026-12-26 12:00")
        val rows = alarms("""{"id":7,"title":"약 먹기","at":$noon}""", """{"id":7,"title":"약 먹기","at":$next}""", """{"id":8,"title":"지난 알림","at":${now - 1}}""")
        assertEquals(listOf("ALARM_7_$noon", "ALARM_7_$next"), rows.map { it.key })
        assertEquals(listOf(7, 7), rows.map { it.code })
        assertEquals("오후 12:00에 알려 달라고 하셨어요", rows[0].text)
        assertEquals("ALARM", rows[0].tag)
    }

    @Test
    fun `an alert and a schedule with the same number stay apart`() {
        val schedule = schedules("""{"id":7,"title":"회의","scheduled_date":"2026-12-24","start_minute":900,"reminders":[1]}""").single()
        val alarm = alarms("""{"id":700001,"title":"약 먹기","at":${schedule.at}}""").single()
        assertEquals(schedule.code, alarm.code)
        assertTrue(schedule.key != alarm.key && schedule.tag != alarm.tag)
    }

    @Test
    fun `an answer that is not a list is not an empty list`() {
        assertThrows(JSONException::class.java) { Reminders.ofAlarms("", now) }
        assertThrows(JSONException::class.java) { Reminders.ofAlarms("""{"message":"no"}""", now) }
        assertThrows(JSONException::class.java) { Reminders.ofSchedules("<html>", now) }
        assertTrue(alarms().isEmpty())
    }

    @Test
    fun `kept rows come back as they were, also those of the app before`() {
        val rows = alarms("""{"id":7,"title":"약 \"한 알\" 먹기","at":${now + 60_000}}""")
        assertEquals(rows, Reminders.read(Reminders.write(rows)))
        assertTrue(Reminders.read(null).isEmpty())
        assertTrue(Reminders.read("").isEmpty())
        assertTrue(Reminders.read(Reminders.write(emptyList())).isEmpty())
        assertEquals(listOf("REMINDER_1200010" to 1_200_010, "REMINDER_300060" to 300_060), Reminders.read("1200010,300060").map { it.key to it.code })
    }
}
