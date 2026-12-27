package com.honestfamily.dashboard.wear.work

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WorkTextTest {
    private val now = at(14)

    private fun status(item: WorkItem, fresh: Boolean = true, at: Long = now) = WorkText.status(item, at, fresh)

    private fun said(tone: Tone, vararg texts: String) = Status(texts.first(), tone, texts.drop(1))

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
        assertEquals(said(Tone.GOOD, "AI가 다 했어요 · 12분 전", "AI가 다 했어요", "다 했어요"), status(work(1, ai = ended(at(13, 48)))))
        assertEquals(Status("AI 끝남", Tone.FAINT), status(work(1, ai = ended(at(13, 48))), fresh = false))
        assertEquals(said(Tone.WARN, "AI가 덜 끝냈어요 · 방금", "AI가 덜 끝냈어요", "덜 끝냈어요"), status(work(1, ai = ended(now, state = Ai.PART))))
        assertEquals(said(Tone.BAD, "AI가 멈췄어요 · 1시간 전", "AI가 멈췄어요", "멈췄어요"), status(work(1, ai = ended(at(13), state = Ai.FAIL))))
        assertEquals("AI가 시작 못 했어요", WorkText.ended(Ai(Ai.STUCK)).text)
        assertEquals(said(Tone.BLUE, "30분째 하는 중", "30분째"), status(work(1, ai = working(at(13, 30)))))
        assertEquals(said(Tone.BLUE, "방금 시작했어요", "방금 시작"), status(work(1, ai = working(now - 9_000))))
        assertEquals(said(Tone.BLUE, "순서 기다리는 중", "기다리는 중"), status(work(1, ai = Ai(Ai.WAIT, 3, from = now))))
        assertEquals(said(Tone.FAINT, "오후 6:00 시작 예정", "오후 6:00"), status(work(1, ai = Ai(Ai.BOOK, from = at(18)))))
        assertEquals(said(Tone.FAINT, "내일 시작 예정", "내일"), status(work(1, ai = Ai(Ai.BOOK, from = at(9, 0, 7)))))
        assertEquals(said(Tone.FAINT, "1/9(토) 시작 예정", "1/9(토)"), status(work(1, ai = Ai(Ai.BOOK, from = at(9, 0, 9)))))
        assertEquals(Status("이슈는 끝났어요", Tone.FAINT), status(work(1, closed = true)))
        assertNull(status(work(1, ai = ended(at(13), open = false))))
    }

    @Test
    fun tellsWhenItIsTime() {
        val item = work(1, start = 900, end = 960)
        assertEquals(said(Tone.WARN, "8분 뒤 · 오후 3:00", "8분 뒤"), status(item, at = at(14, 52)))
        assertEquals(said(Tone.WARN, "지금 · 오후 3:00~4:00", "지금 · 오후 3:00", "지금"), status(item, at = at(15, 10)))
        assertEquals(said(Tone.WARN, "지금 · 오후 3:00", "지금"), status(work(1, start = 900), at = at(15, 10)))
        assertNull(status(item, at = at(13)))
        assertEquals("오후 3:00~4:00", WorkText.later(item, at(13)))
        assertNull(WorkText.later(item, at(15, 10)))
        assertNull(WorkText.later(work(1), at(13)))
    }

    @Test
    fun putsTheProjectBeforeTheTitle() {
        assertEquals("가나다 · 중간점검", WorkText.named("가나다", "중간점검"))
        assertEquals("가나다 시안 보기", WorkText.named("가나다", "가나다 시안 보기"))
        assertEquals("중간점검", WorkText.named(null, "중간점검"))
    }

    @Test
    fun namesOtherDaysOnly() {
        assertNull(WorkText.day(work(1), TODAY))
        assertNull(WorkText.day(work(1, "2027-01-04", until = TODAY), TODAY))
        assertEquals("어제", WorkText.day(work(1, YESTERDAY), TODAY))
        assertEquals("내일", WorkText.day(work(1, TOMORROW), TODAY))
        assertEquals("1/2(토)", WorkText.day(work(1, "2027-01-02"), TODAY))
    }
}
