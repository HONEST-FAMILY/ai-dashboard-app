package com.honestfamily.dashboard.wear.work

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LineupTest {
    private val now = at(14)

    private fun line(board: WorkBoard, pins: Map<Long, Long> = emptyMap(), later: Map<Long, Long> = emptyMap(), at: Long = now) = Lineup.of(board, pins, later, at)

    private fun ids(list: List<WorkItem>) = list.map { it.id }

    @Test
    fun followsTheOrderOfTheDay() {
        val l = line(board(work(3), work(1), work(2)))
        assertEquals(listOf(1L, 2L, 3L), ids(l.mine))
        assertEquals(3, l.left)
    }

    @Test
    fun givenAwayWorkLeavesMyTurnAndComesBackFirstWhenItEnds() {
        val a = work(1)
        val b = work(2)
        val c = work(3)
        val away = line(board(a.copy(ai = working(at(13)), issue = 9), b, c))
        assertEquals(listOf(2L, 3L), ids(away.mine))
        assertEquals(listOf(1L), ids(away.busy))
        val back = line(board(a.copy(ai = ended(at(13, 50)), issue = 9), b, c))
        assertEquals(listOf(1L, 2L, 3L), ids(back.mine))
        assertEquals(emptyList<Long>(), ids(back.busy))
        val last = line(board(a, b, c.copy(ai = ended(at(13, 50)), issue = 9)))
        assertEquals(listOf(3L, 1L, 2L), ids(last.mine))
    }

    @Test
    fun newestResultComesFirst() {
        val l = line(board(work(1, ai = ended(at(10))), work(2, ai = ended(at(13))), work(3), work(4, ai = ended(at(11), state = Ai.FAIL))))
        assertEquals(listOf(2L, 4L, 1L, 3L), ids(l.mine))
        assertEquals(setOf(1L, 2L, 4L), l.fresh)
    }

    @Test
    fun oldOrAnsweredResultsStayInTheirPlace() {
        val old = work(5, ai = ended(at(21, 0, 5)))
        val answered = work(6, ai = ended(at(13), open = false))
        assertEquals(listOf(1L, 5L, 6L), ids(line(board(work(1), old, answered)).mine))
    }

    @Test
    fun pinnedWorkHoldsTheTop() {
        val b = board(work(1), work(2, ai = ended(at(13, 58))), work(3))
        assertEquals(listOf(3L, 2L, 1L), ids(line(b, pins = mapOf(3L to at(13))).mine))
        assertEquals(listOf(2L, 1L, 3L), ids(line(b, pins = mapOf(3L to at(23, 0, 5))).mine))
        assertEquals(listOf(1L, 3L, 2L), ids(line(b, pins = mapOf(3L to at(12), 1L to at(13))).mine))
    }

    @Test
    fun laterMeansTheResultWaitsInTheDayOrderUntilANewOne() {
        val b = board(work(1), work(2, ai = ended(at(13, 58))))
        assertEquals(listOf(1L, 2L), ids(line(b, later = mapOf(2L to at(13, 58))).mine))
        val again = board(work(1), work(2, ai = ended(at(13, 59))))
        assertEquals(listOf(2L, 1L), ids(line(again, later = mapOf(2L to at(13, 58))).mine))
    }

    @Test
    fun timedWorkWaitsAtTheEndAndTakesTheTopWhenItIsTime() {
        val b = board(work(1), work(2, start = 15 * 60, end = 16 * 60), work(3, ai = ended(at(14, 40))), work(4, start = 18 * 60))
        assertEquals(listOf(1L, 2L, 4L), ids(line(b.copy(items = b.items.filter { it.id != 3L }), at = at(14, 49)).mine))
        assertEquals(listOf(2L, 3L, 1L, 4L), ids(line(b, at = at(14, 50)).mine))
        assertEquals(2L, line(b, at = at(15, 59)).mine.first().id)
        assertEquals(listOf(3L, 1L, 2L, 4L), ids(line(b, at = at(16)).mine))
        assertEquals(4L, line(b, at = at(18, 59)).mine.first().id)
        assertEquals(3L, line(b, at = at(19)).mine.first().id)
    }

    @Test
    fun whatHappenedLastWinsBetweenAPinAndAnAppointment() {
        val b = board(work(1), work(2, start = 15 * 60, end = 16 * 60))
        assertEquals(listOf(2L, 1L), ids(line(b, pins = mapOf(1L to at(14)), at = at(14, 55)).mine))
        assertEquals(listOf(1L, 2L), ids(line(b, pins = mapOf(1L to at(14, 52)), at = at(14, 55)).mine))
    }

    @Test
    fun lateWorkStaysAsideUnlessTheAiJustFinishedIt() {
        val b = board(
            work(1),
            work(2, YESTERDAY),
            work(3, YESTERDAY, ai = ended(at(13))),
            work(4, "2027-01-04", ai = working(at(13))),
            work(5, "2027-01-02", ai = ended(at(12, 0, 4))),
        )
        val l = line(b)
        assertEquals(listOf(3L, 1L), ids(l.mine))
        assertEquals(listOf(4L), ids(l.busy))
        assertEquals(listOf(2L, 5L), ids(l.late))
    }

    @Test
    fun theSameIssueShowsOnlyOnTodaysRow() {
        val ai = ended(at(13))
        val l = line(board(work(1, YESTERDAY, ai = ai, issue = 7), work(2, ai = ai, issue = 7)))
        assertEquals(listOf(2L), ids(l.mine))
        assertEquals(listOf(1L), ids(l.late))
    }

    @Test
    fun otherJobsStayOutOfTheDayUntilTheyAreChecked() {
        val b = board(work(1), others = listOf(other(900, ended(at(13))), other(901, ended(at(13, 30)))))
        val l = line(b)
        assertEquals(listOf(1L), ids(l.mine))
        assertEquals(listOf(901L, 900L), ids(l.others))
        assertEquals(1, l.left)
        assertEquals("일 901", l.item(901)?.title)
        assertEquals(setOf(900L, 901L), l.fresh)
        val saved = WorkSaved(b, now).checked(901, now)
        assertEquals(listOf(900L), ids(saved.lineup(now)!!.others))
        assertEquals(null, saved.lineup(now)!!.item(901))
        val again = board(work(1), others = listOf(other(901, ended(at(13, 59)))))
        assertEquals(listOf(901L), ids(saved.received(again, now).lineup(now)!!.others))
        val away = saved.received(board(work(1), others = emptyList()), now)
        assertEquals(listOf(900L), ids(away.received(b, now).lineup(now)!!.others))
        assertEquals(emptyMap<Long, Long>(), away.received(board(work(1), others = emptyList()), at(6, day = 7)).later)
        assertEquals(emptyList<Long>(), ids(line(board(work(1))).others))
    }

    @Test
    fun tomorrowStaysOnItsOwnPage() {
        val l = line(board(work(1), work(2, TOMORROW, ai = ended(at(13)))))
        assertEquals(listOf(1L), ids(l.mine))
        assertEquals(listOf(2L), ids(l.tomorrow))
        assertEquals(1, l.left)
    }

    @Test
    fun workOverSeveralDaysIsTodaysWork() {
        val l = line(board(work(1, "2027-01-04", until = TOMORROW), work(2, "2027-01-03", until = YESTERDAY)))
        assertEquals(listOf(1L), ids(l.mine))
        assertEquals(listOf(2L), ids(l.late))
    }

    @Test
    fun theDayChangesAtFiveInTheMorning() {
        val b = board(work(1), work(2, TOMORROW), done = listOf(DoneItem(9, "끝", null, at(23))))
        val night = line(b, at = at(2, 0, 7))
        assertEquals(TODAY, night.today)
        assertEquals(listOf(1L), ids(night.mine))
        assertEquals(1, night.done.size)
        val morning = line(b, at = at(5, 0, 7))
        assertEquals(TOMORROW, morning.today)
        assertEquals(listOf(2L), ids(morning.mine))
        assertEquals(listOf(1L), ids(morning.late))
        assertEquals(0, morning.done.size)
    }

    @Test
    fun busyWorkIsSortedByWhatIsRunning() {
        val l = line(
            board(
                work(1, ai = Ai(Ai.BOOK, from = at(18))),
                work(2, ai = Ai(Ai.WAIT, 5, from = at(13))),
                work(3, ai = working(at(13, 30))),
                work(4, ai = working(at(13, 10))),
            ),
        )
        assertEquals(listOf(4L, 3L, 2L, 1L), ids(l.busy))
        assertTrue(l.mine.isEmpty())
    }

    @Test
    fun shareCountsWhatIsFinishedToday() {
        assertEquals(0f, line(board()).share, 0f)
        val l = line(board(work(1), work(2, ai = working(at(13))), done = listOf(DoneItem(8, "a", null, at(9)), DoneItem(9, "b", null, at(10)))))
        assertEquals(0.5f, l.share, 0.001f)
        assertFalse(l.done.isEmpty())
    }
}
