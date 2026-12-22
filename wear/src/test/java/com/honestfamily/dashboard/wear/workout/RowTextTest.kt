package com.honestfamily.dashboard.wear.workout

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RowTextTest {

    @Test
    fun timesReadLikeSpeech() {
        assertEquals("30초", RowText.span(30))
        assertEquals("2분", RowText.span(120))
        assertEquals("1분 30초", RowText.span(90))
        assertEquals("쉬는 시간 2분", RowText.rest(Sample.strength[1]))
        assertNull(RowText.rest(Sample.strength[0]))
    }

    @Test
    fun countIsHiddenWhenThereIsOnlyOne() {
        assertEquals("5분", RowText.amount(Sample.strength[0]))
        assertEquals("105kg × 10회 · 1/3", RowText.amount(Sample.strength[1]))
        assertEquals("3/8", RowText.amount(Sample.swim("free", "자유형 25m", 8, 30)[2]))
    }

    @Test
    fun phaseWithItsOwnCountShowsOnlyThat() {
        val rows = Sample.phases("interval", Triple("워밍업", 480, false), Triple("강하게 1/3", 240, true))
        assertEquals("4분", RowText.amount(rows[1]))
    }

    @Test
    fun newWeightKeepsTheRestOfTheText() {
        val pair = Sample.lift("row", "덤벨 로우", 16.0, 10, 1, 60, 2.0, "kg_each", "덤벨 한 손 ")[0]
        assertEquals("덤벨 한 손 18kg × 10회", RowText.withWeight(pair, 18.0).amount)
        val machine = Sample.lift("chest", "체스트프레스", 60.0, 12, 1, 60, 2.5)[0]
        assertEquals("62.5kg × 12회", RowText.withWeight(machine, 62.5).amount)
    }

    @Test
    fun longTitlesKeepTheirNumber() {
        val title = "접영 발차기 드릴(킥판 잡고 돌고래 발차기) 25m"
        assertEquals("접영 발차기 드릴 25m", RowText.fitTitle(title) { it.length <= 20 })
        val short = RowText.fitTitle(title) { it.length <= 11 }
        assertTrue(short, short.endsWith("… 25m") && short.length <= 11)
        assertEquals(title, RowText.fitTitle(title) { true })
    }

    @Test
    fun detailsBreakOnlyBetweenParts() {
        val parts = RowText.parts(Sample.strength[1])
        assertEquals(listOf("105kg × 10회", "1/3", "쉬는 시간 2분"), parts)
        assertEquals(listOf("105kg × 10회 · 1/3", "쉬는 시간 2분"), RowText.lines(parts) { it.length <= 18 })
        assertEquals(listOf("105kg × 10회", "1/3 · 쉬는 시간 2분"), RowText.lines(parts) { it.length <= 15 })
        assertEquals(listOf("105kg × 10회 · 1/3 · 쉬는 시간 2분"), RowText.lines(parts) { true })
    }

    @Test
    fun longDetailsBreakWhereTheyReadWell() {
        val parts = listOf("덤벨 한 손 14kg × 10회", "1/3", "쉬는 시간 1분 30초")
        assertEquals(listOf("덤벨 한 손", "14kg × 10회 · 1/3", "쉬는 시간 1분 30초"), RowText.lines(parts) { it.length <= 16 })
        assertEquals(listOf("쉬는 시간", "1분 30초"), RowText.lines(listOf("쉬는 시간 1분 30초")) { it.length <= 9 })
        assertEquals(listOf("종아리·허벅지", "앞 각 30초"), RowText.lines(listOf("종아리·허벅지 앞 각 30초")) { it.length <= 8 })
        assertEquals(listOf("5분", "자전거"), RowText.lines(listOf("5분 자전거")) { it.length <= 4 })
    }

    @Test
    fun wordsAreNotSplitInTheMiddle() {
        assertEquals("쉬\u2060는 시\u2060간 30\u2060초", RowText.keepWords("쉬는 시간 30초"))
        assertEquals("횟\u2060수 2\u2060개\u2060씩 더", RowText.keepWords("횟수 2개씩 더"))
        assertEquals("25m", RowText.keepWords("25m"))
    }
}
