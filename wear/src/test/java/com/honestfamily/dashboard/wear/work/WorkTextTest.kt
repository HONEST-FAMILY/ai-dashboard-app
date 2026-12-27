package com.honestfamily.dashboard.wear.work

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WorkTextTest {
    private val now = at(14)

    private fun status(item: WorkItem, fresh: Boolean = true, at: Long = now) = WorkText.status(item, at, fresh)

    @Test
    fun saysHowLongAgo() {
        assertEquals("방금", WorkText.ago(20_000))
        assertEquals("12분 전", WorkText.ago(12 * 60_000L))
        assertEquals("3시간 전", WorkText.ago(3 * 3_600_000L + 9))
        assertEquals("2일 전", WorkText.ago(50 * 3_600_000L))
        assertEquals("방금", WorkText.ago(-5000))
    }

    @Test
    fun saysHowLongItHasBeenWorking() {
        assertEquals("방금 시작", WorkText.span(5_000))
        assertEquals("18분째", WorkText.span(18 * 60_000L))
        assertEquals("1시간째", WorkText.span(60 * 60_000L))
        assertEquals("1시간 20분째", WorkText.span(80 * 60_000L))
    }

    @Test
    fun readsTheClockInKorean() {
        assertEquals("오전 12:05", WorkText.clock(5))
        assertEquals("오후 12:00", WorkText.clock(720))
        assertEquals("오후 3:30", WorkText.clock(930))
        assertEquals("오후 3:00~4:00", WorkText.hours(work(1, start = 900, end = 960)))
        assertEquals("오전 11:30~오후 1:00", WorkText.hours(work(1, start = 690, end = 780)))
        assertEquals("오후 3:00", WorkText.hours(work(1, start = 900, end = 900)))
    }

    @Test
    fun tellsTheStateOfTheRow() {
        assertNull(status(work(1)))
        assertEquals(Status("다 됐어요 · 12분 전", Tone.GOOD), status(work(1, ai = ended(at(13, 48)))))
        assertEquals(Status("AI 끝남", Tone.FAINT), status(work(1, ai = ended(at(13, 48))), fresh = false))
        assertEquals(Status("덜 끝났대요 · 방금", Tone.WARN), status(work(1, ai = ended(now, state = Ai.PART))))
        assertEquals(Status("멈췄어요 · 1시간 전", Tone.BAD), status(work(1, ai = ended(at(13), state = Ai.FAIL))))
        assertEquals(Status("30분째", Tone.BLUE), status(work(1, ai = working(at(13, 30)))))
        assertEquals(Status("순서 기다리는 중", Tone.BLUE), status(work(1, ai = Ai(Ai.WAIT, 3, from = now))))
        assertEquals(Status("오후 6:00에 시작", Tone.FAINT), status(work(1, ai = Ai(Ai.BOOK, from = at(18)))))
        assertEquals(Status("내일 1/7(목)에 시작", Tone.FAINT), status(work(1, ai = Ai(Ai.BOOK, from = at(9, 0, 7)))))
        assertEquals(Status("이슈는 끝났어요", Tone.FAINT), status(work(1, closed = true)))
        assertNull(status(work(1, ai = ended(at(13), open = false))))
    }

    @Test
    fun tellsWhenItIsTime() {
        val item = work(1, start = 900, end = 960)
        assertEquals(Status("8분 뒤 · 오후 3:00", Tone.WARN), status(item, at = at(14, 52)))
        assertEquals(Status("지금 · 오후 3:00~4:00", Tone.WARN), status(item, at = at(15, 10)))
        assertNull(status(item, at = at(13)))
        assertEquals(listOf("오후 3:00~4:00", "가나다"), WorkText.parts(item, at(13), true))
        assertEquals(listOf("가나다"), WorkText.parts(item, at(15, 10), true))
    }

    @Test
    fun namesOtherDaysOnly() {
        assertNull(WorkText.day(work(1), TODAY))
        assertNull(WorkText.day(work(1, "2027-01-04", until = TODAY), TODAY))
        assertEquals("어제 1/5(화)", WorkText.day(work(1, YESTERDAY), TODAY))
        assertEquals("내일 1/7(목)", WorkText.day(work(1, TOMORROW), TODAY))
    }
}
