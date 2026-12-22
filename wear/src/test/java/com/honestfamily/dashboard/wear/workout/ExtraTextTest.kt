package com.honestfamily.dashboard.wear.workout

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ExtraTextTest {

    @Test
    fun readsTheSameWayAsTheServer() {
        val expected = """
            자유형 25m 빠르게 3세트 30초 휴식|자유형 25m 빠르게|3|30|0
            자유형 25m 빠르게 3세트 30초 쉬기|자유형 25m 빠르게|3|30|0
            플랭크 1분 3세트 쉬는 시간 45초|플랭크|3|45|60
            푸시업 3세트|푸시업|3|0|0
            배영 50m 두 번|배영 50m|2|0|0
            스쿼트 20kg 12회 네 세트 1분 30초 휴식|스쿼트 20kg 12회|4|90|0
            접영 25미터 다섯 번 휴식 40초|접영 25미터|5|40|0
            킥판 발차기 25m x 4, 30초 휴식|킥판 발차기 25m|4|30|0
            사이클 10분|사이클|1|0|600
            줄넘기 1분 30초 5세트 30초씩 쉬고|줄넘기|5|30|90
            턱걸이 5회 세 세트 2분 쉬었다가|턱걸이 5회|3|120|0
            스트레칭|스트레칭|1|0|0
            자유형 100m 2세트, 쉬는 시간은 1분|자유형 100m|2|60|0
            평영 25m 4번씩 20초 쉼|평영 25m|4|20|0
            데드리프트 60kg × 8회 3세트|데드리프트 60kg × 8회|3|0|0
            벽 스쿼트 40초 3 세트 쉬기 20초|벽 스쿼트|3|20|40
            자유형 한 바퀴 열 번 30초 휴식|자유형 한 바퀴|10|30|0
            런지 10회 × 3|런지 10회|3|0|0
        """.trimIndent()
        val mine = expected.lines().joinToString("\n") { line ->
            val text = line.substringBefore('|')
            val extra = ExtraText.parse(text, 1)!!
            listOf(text, extra.title, extra.sets, extra.restSec, extra.workSec).joinToString("|")
        }
        assertEquals(expected, mine)
    }

    @Test
    fun nothingToDoMeansNoRow() {
        assertNull(ExtraText.parse("  ", 1))
        assertNull(ExtraText.parse("3세트 30초 휴식", 1))
    }
}
