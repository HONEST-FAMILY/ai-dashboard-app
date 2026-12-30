package com.honestfamily.dashboard.wear.work

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WorkPopTest {
    private fun ended(id: Long, state: String, summary: String? = null, todo: List<String> = emptyList()) =
        WorkItem(id = id, title = "시안 만들기", project = "꽃집", date = "2026-12-31", ai = Ai(state, run = id, until = 1, open = true, summary = summary, todo = todo))

    @Test
    fun saysWhatEndedAndWhatIsLeftForMe() {
        val pop = Pop.ended(listOf(ended(7, Ai.DONE, "첫 화면을 바꿨습니다.", listOf("사진 고르기"))))!!
        assertEquals(7L, pop.id)
        assertEquals("꽃집", pop.project)
        assertEquals("AI가 다 했어요", pop.status)
        assertEquals("사진 고르기", pop.detail)
        assertEquals(0, pop.more)
    }

    @Test
    fun fallsBackToTheSummaryAndCountsTheRest() {
        val pop = Pop.ended(listOf(ended(7, Ai.ASK, "색을 골라 주세요."), ended(8, Ai.DONE), ended(9, Ai.DONE)))!!
        assertEquals("AI가 물어봐요", pop.status)
        assertEquals("색을 골라 주세요.", pop.detail)
        assertEquals(2, pop.more)
    }

    @Test
    fun nothingEndedNothingShown() = assertNull(Pop.ended(emptyList()))
}
