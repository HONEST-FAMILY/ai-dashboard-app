package com.honestfamily.dashboard.wear.work

import com.honestfamily.dashboard.wear.workout.TileFace
import org.junit.Assert.assertEquals
import org.junit.Test

class WorkFaceTest {
    private val now = at(14)

    private fun face(board: WorkBoard) = WorkFace.of(WorkHome.Ready(Lineup.of(board, emptyMap(), emptyMap(), now), board.projects, now))

    @Test
    fun showsTheFirstThingToDo() {
        val done = listOf(DoneItem(9, "끝", null, at(9)))
        assertEquals(
            TileFace("업무 남은 3개", "일 2", "AI가 다 했어요", 0.25f, big = false, name = "가나다"),
            face(board(work(1), work(2, ai = ended(at(13))), work(3, ai = working(at(13))), done = done)),
        )
        assertEquals(TileFace("업무 남은 1개", "일 1", "", 0f, big = false, name = "가나다"), face(board(work(1))))
        assertEquals(TileFace("업무 남은 1개", "일 1", "", 0f, big = false), face(board(work(1, project = null))))
        assertEquals("오후 2:05~3:00", face(board(work(1), work(2, start = 845, end = 900))).line)
    }

    @Test
    fun saysWhenNothingIsMine() {
        assertEquals(TileFace("업무", "지금 할 일은 없어요", "AI가 1개 하는 중", 0f, big = false), face(board(work(1, ai = working(at(13))))))
        assertEquals(TileFace("업무", "오늘 할 일이 없어요", "내일 할 일 1개"), face(board(work(1, TOMORROW))))
        assertEquals(TileFace("업무", "오늘 할 일을 다 했어요"), face(board(done = listOf(DoneItem(9, "끝", null, at(9))))))
        assertEquals("연결하기", WorkFace.of(WorkHome.Pair(null, false)).button)
        assertEquals("오늘 할 일 보기", WorkFace.of(WorkHome.Trouble(true, false)).title)
    }

    @Test
    fun theTileDoesNotChangeEveryMinute() {
        val b = board(work(1, ai = ended(at(13))))
        val later = WorkFace.of(WorkHome.Ready(Lineup.of(b, emptyMap(), emptyMap(), at(14, 7)), b.projects, at(14, 7)))
        assertEquals(face(b), later)
    }
}
