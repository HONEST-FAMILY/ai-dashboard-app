package com.honestfamily.dashboard.wear.work

import org.junit.Assert.assertEquals
import org.junit.Test

class StepTest {
    private fun steps(ai: Ai? = null, issue: Long? = 9, here: Boolean = true) = Step.of(work(1, ai = ai, issue = issue), here)

    private fun after(state: String, vararg todo: String) = ended(at(13), state = state).copy(todo = todo.toList())

    @Test
    fun myOwnWorkIsFinishedFirst() {
        assertEquals(listOf(Step.DONE, Step.SPEAK), steps())
        assertEquals(listOf(Step.DONE, Step.HAND), steps(issue = null))
        assertEquals(listOf(Step.DONE, Step.SPEAK), steps(after(Ai.DONE).copy(open = false)))
    }

    @Test
    fun workOfAnotherDayIsBroughtHereFirst() {
        assertEquals(listOf(Step.TODAY, Step.DONE, Step.SPEAK), steps(here = false))
        assertEquals(Step.DONE, steps(after(Ai.DONE), here = false).first())
        assertEquals(false, Step.TODAY in steps(working(at(13)), here = false))
    }

    @Test
    fun theFirstButtonFollowsWhatTheAiLeft() {
        assertEquals(listOf(Step.MORE, Step.DONE), steps(working(at(13))))
        assertEquals(listOf(Step.DONE, Step.SPEAK, Step.GO_ON), steps(after(Ai.DONE)))
        assertEquals(listOf(Step.GO_ON, Step.SPEAK, Step.DONE), steps(after(Ai.PART)))
        assertEquals(listOf(Step.GO_ON, Step.SPEAK, Step.DONE), steps(after(Ai.FAIL)))
        assertEquals(listOf(Step.PHONE, Step.AGAIN, Step.DONE), steps(after(Ai.STUCK)))
        assertEquals(listOf(Step.ANSWER, Step.DONE), steps(after(Ai.ASK)))
    }

    @Test
    fun whenTheAiNeedsMeIAnswerFirst() {
        assertEquals(listOf(Step.ANSWER, Step.DONE, Step.GO_ON), steps(after(Ai.DONE, "사진 고르기")))
        assertEquals(listOf(Step.ANSWER, Step.GO_ON, Step.DONE), steps(after(Ai.PART, "문구 정하기")))
    }

    @Test
    fun aJobOutsideThePlanIsCheckedInsteadOfFinished() {
        val loose = { ai: Ai -> Step.of(other(9, ai), false) }
        assertEquals(listOf(Step.CHECK, Step.SPEAK, Step.GO_ON), loose(after(Ai.DONE)))
        assertEquals(listOf(Step.ANSWER, Step.CHECK, Step.GO_ON), loose(after(Ai.DONE, "사진 고르기")))
        assertEquals(listOf(Step.GO_ON, Step.SPEAK, Step.CHECK), loose(after(Ai.FAIL)))
    }

    @Test
    fun onlyTheShortOrdersCarryWords() {
        assertEquals(mapOf(Step.GO_ON to "마저 해", Step.AGAIN to "다시 해 줘"), Step.entries.filter { it.words != null }.associateWith { it.words })
    }
}
