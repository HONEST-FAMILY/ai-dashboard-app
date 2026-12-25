package com.honestfamily.dashboard.act

import com.honestfamily.dashboard.voice.Phase
import com.honestfamily.dashboard.voice.VoiceState
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId

class ClockTest {
    private val seoul = ZoneId.of("Asia/Seoul")

    private fun at(text: String) = LocalDateTime.parse(text).atZone(seoul).toInstant().toEpochMilli()

    private fun alarm(json: String, now: String) = Clock.alarm(JSONObject(json), at(now), seoul)

    @Test
    fun `a timer counts from now`() {
        val clock = Clock.timer(JSONObject("""{"id":"a","seconds":180,"label":"라면"}"""), 1_000)!!
        assertEquals(181_000L, clock.at)
        assertEquals(180L, clock.json().getLong("seconds"))
        assertTrue(clock.timer && clock.label == "라면" && clock.days.isEmpty())
        assertNull(Clock.timer(JSONObject("""{"id":"a","seconds":0}"""), 1_000))
        assertNull(Clock.timer(JSONObject("""{"seconds":5}"""), 1_000))
        assertNull(Clock.timer(JSONObject("""{"id":"a","seconds":99999999}"""), 1_000))
        assertEquals("", Clock.timer(JSONObject("""{"id":"a","seconds":5,"label":null}"""), 0)!!.label)
    }

    @Test
    fun `an alarm that has passed is not set`() {
        val seven = at("2026-12-26T07:00:00")
        assertEquals(seven, alarm("""{"id":"a","at":$seven,"label":"기상"}""", "2026-12-25T22:00:00")!!.at)
        assertNull(alarm("""{"id":"a","at":$seven,"label":"기상"}""", "2026-12-26T07:00:00"))
        assertNull(alarm("""{"id":"a","label":"기상"}""", "2026-12-26T07:00:00"))
    }

    @Test
    fun `a weekday alarm skips the weekend`() {
        val friday = at("2026-12-25T07:00:00")
        val clock = alarm("""{"id":"a","at":$friday,"days":[1,2,3,4,5]}""", "2026-12-25T06:00:00")!!
        assertEquals(friday, clock.at)
        assertEquals(at("2026-12-28T07:00:00"), clock.after(friday, seoul)!!.at)
        assertEquals(at("2026-12-29T07:00:00"), clock.after(at("2026-12-28T07:00:00"), seoul)!!.at)
        assertEquals(at("2027-01-04T07:00:00"), clock.after(at("2027-01-02T12:00:00"), seoul)!!.at)
    }

    @Test
    fun `the first day follows the chosen days even when the time given is on another day`() {
        val saturday = at("2026-12-26T07:00:00")
        assertEquals(at("2026-12-28T07:00:00"), alarm("""{"id":"a","at":$saturday,"days":[1]}""", "2026-12-25T22:00:00")!!.at)
        val passed = at("2026-12-25T07:00:00")
        assertEquals(at("2026-12-26T07:00:00"), alarm("""{"id":"a","at":$passed,"days":[1,2,3,4,5,6,7]}""", "2026-12-25T22:00:00")!!.at)
        assertEquals(at("2027-01-01T07:00:00"), alarm("""{"id":"a","at":$passed,"days":[5]}""", "2026-12-25T07:00:01")!!.at)
    }

    @Test
    fun `five more minutes keeps the weekly alarm`() {
        val weekly = Clock("a", false, "기상", 10, setOf(1))
        val more = weekly.again(1_000)
        assertEquals(301_000L, more.at)
        assertTrue(more.id != weekly.id && more.isFor("a") && more.days.isEmpty() && more.label == "기상")
        assertEquals(more.id, more.again(400_000).id)
        assertEquals("b", Clock("b", true, "", 10).again(0).id)
        assertTrue(weekly.isFor("a") && !weekly.isFor("b"))
    }

    @Test
    fun `clocks are written and read back`() {
        val rows = listOf(Clock("a", true, "라면", 5, seconds = 180), Clock("b", false, "", 7, setOf(5, 1)))
        assertEquals(rows, Clock.read(Clock.write(rows)))
        assertEquals("""[1,5]""", rows[1].json().getJSONArray("days").toString())
        assertEquals("timer", rows[0].json().getString("kind"))
        assertTrue(!rows[0].json().has("days") && !rows[1].json().has("seconds"))
        assertEquals(emptyList<Clock>(), Clock.read(null))
        assertEquals(emptyList<Clock>(), Clock.read("{broken"))
    }

    @Test
    fun `a clock is named in plain words`() {
        val ramen = Clock("a", true, "라면", 0)
        assertEquals("라면 타이머", ClockWords.name(ramen))
        assertEquals("타이머", ClockWords.name(ramen.copy(label = "")))
        assertEquals("약 알람", ClockWords.name(Clock("b", false, "약 알람", 0)))
        assertEquals("라면 타이머가 끝났어요", ClockWords.title(listOf(ramen)))
        assertEquals("라면 타이머 외 1개가 끝났어요", ClockWords.title(listOf(ramen, ramen.copy(id = "c"))))
        assertEquals("기상 알람", ClockWords.title(listOf(Clock("b", false, "기상", 0))))
        assertEquals("오전 12:05", ClockWords.time(at("2026-12-25T00:05:00"), seoul))
        assertEquals("오후 12:30", ClockWords.time(at("2026-12-25T12:30:00"), seoul))
        assertEquals("오후 7:00", ClockWords.time(at("2026-12-25T19:00:00"), seoul))
        assertEquals("평일", ClockWords.days(setOf(5, 4, 3, 2, 1)))
        assertEquals("주말", ClockWords.days(setOf(6, 7)))
        assertEquals("월·수·금", ClockWords.days(setOf(5, 3, 1)))
        assertEquals("", ClockWords.days(emptySet()))
    }

    @Test
    fun `the ring goes to the phone and to the earphones`() {
        val speaker = 2
        val buds = 8
        assertEquals(emptySet<Int>(), Loud.unheard(setOf(speaker), setOf(1, speaker)))
        assertEquals(emptySet<Int>(), Loud.unheard(setOf(speaker, buds), setOf(1, speaker, buds)))
        assertEquals(setOf(speaker), Loud.unheard(setOf(buds), setOf(1, speaker, buds)))
        assertEquals(setOf(buds), Loud.unheard(setOf(speaker), setOf(1, speaker, buds)))
        assertEquals(setOf(speaker, buds), Loud.unheard(emptySet(), setOf(1, speaker, buds)))
        assertEquals(emptySet<Int>(), Loud.unheard(setOf(speaker), setOf(speaker, 7)))
    }

    @Test
    fun `the ring has a silent gap to hear a voice in`() {
        val samples = ClockTone.samples()
        val quiet = samples.indexOfLast { it > 300 || it < -300 }
        assertTrue(samples.size - quiet > ClockTone.RATE * 5 / 4)
        assertTrue(samples.maxOf { it.toInt() } > 28_000)
    }

    @Test
    fun `a ring waits while we talk but not while the phone only listens for long`() {
        listOf(Phase.OFF, Phase.WAITING, Phase.RESTING).forEach { assertEquals(0L, Hush.left(VoiceState(phase = it), 0)) }
        assertTrue(Hush.left(VoiceState(phase = Phase.ANSWERING), 60_000) > 0)
        assertTrue(Hush.left(VoiceState(phase = Phase.THINKING, speaking = true), 60_000) > 0)
        assertEquals(Hush.LONGEST_MS - 4_000, Hush.left(VoiceState(phase = Phase.HEARING), 4_000))
        assertEquals(0L, Hush.left(VoiceState(phase = Phase.HEARING), Hush.LONGEST_MS))
        assertEquals(0L, Hush.left(VoiceState(phase = Phase.THINKING), 60_000))
        assertEquals(0L, Hush.left(VoiceState(phase = Phase.WAITING, speaking = true), 0))
    }
}
