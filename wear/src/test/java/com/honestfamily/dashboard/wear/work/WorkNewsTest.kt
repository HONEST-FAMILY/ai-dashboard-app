package com.honestfamily.dashboard.wear.work

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WorkNewsTest {
    private val now = at(14)
    private val minute = 60_000L

    private fun ids(list: List<WorkItem>) = list.map { it.id }

    @Test
    fun theFirstLookTellsNothing() {
        val b = board(work(1, ai = ended(at(13, 55))))
        assertEquals(emptyList<Long>(), ids(WorkNews.of(b, null, now)))
        assertEquals(emptyList<Long>(), ids(WorkNews.of(b, WorkNews.heard(b, null), now)))
    }

    @Test
    fun eachEndIsToldOnce() {
        val before = WorkNews.heard(board(work(1, ai = working(at(13)))), null)
        val b = board(work(1, ai = ended(at(13, 55), run = 71)), work(2, ai = ended(at(13, 58), run = 72, state = Ai.FAIL)))
        assertEquals(listOf(2L, 1L), ids(WorkNews.of(b, before, now)))
        val after = WorkNews.heard(b, before)
        assertEquals(emptyList<Long>(), ids(WorkNews.of(b, after, now)))
        val again = board(work(1, ai = ended(at(13, 59), run = 80)))
        assertEquals(listOf(1L), ids(WorkNews.of(again, after, now)))
    }

    @Test
    fun oldOrAnsweredEndsAreNotTold() {
        val b = board(
            work(1, ai = ended(at(10, 30))),
            work(2, ai = ended(at(13, 50), open = false)),
            work(3, ai = ended(at(13, 50), told = true)),
            work(4, ai = Ai(Ai.STUCK, null, until = at(13, 59), open = true)),
        )
        assertEquals(listOf(4L, 3L), ids(WorkNews.of(b, emptySet(), now)))
        assertTrue(WorkNews.heard(b, emptySet()).contains(-at(13, 59)))
    }

    @Test
    fun oneIssueOnTwoDaysIsToldOnce() {
        val ai = ended(at(13, 50))
        val b = board(work(1, YESTERDAY, ai = ai, issue = 7), work(2, ai = ai, issue = 7))
        assertEquals(listOf(2L), ids(WorkNews.of(b, emptySet(), now)))
        val rest = board(work(1, YESTERDAY, ai = ai, issue = 7), work(3, TOMORROW, ai = ai, issue = 7), work(4, "2027-01-02", ai = ai, issue = 7))
        assertEquals(listOf(1L), ids(WorkNews.of(rest, emptySet(), now)))
    }

    @Test
    fun nightIsQuietUnlessTheCeoIsStillWorking() {
        assertTrue(WorkNews.quiet(at(2), at(0)))
        assertFalse(WorkNews.quiet(at(2), at(1, 30)))
        assertFalse(WorkNews.quiet(at(7), at(0)))
        assertFalse(WorkNews.quiet(at(23), at(9)))
    }

    @Test
    fun looksOftenOnlyWhileTheAiIsWorking() {
        val idle = board(work(1))
        val busy = board(work(1, ai = working(at(13))))
        assertEquals(15 * minute, WorkBeat.next(idle, now, false, now, true))
        assertEquals(3 * minute, WorkBeat.next(busy, now, false, now, true))
        assertEquals(5 * minute, WorkBeat.next(busy, now, true, now, true))
        assertEquals(60 * minute, WorkBeat.next(busy, now, false, now, false))
        assertEquals(60 * minute, WorkBeat.next(null, now, false, now, true))
        assertEquals(60 * minute, WorkBeat.next(busy, at(3), false, at(0), true))
        assertEquals(20 * minute + 5000, WorkBeat.next(busy, at(6, 40), false, at(0), true))
    }

    @Test
    fun staysWithinTheHourlyLimitTheWatchSetsForAppsNotJustUsed() {
        val busy = board(work(1, ai = working(at(13))))
        val idle = board(work(1))
        assertEquals(6 * minute, WorkBeat.next(busy, now, false, now, true, WorkBeat.OFTEN))
        assertEquals(6 * minute, WorkBeat.next(busy, now, true, now, true, WorkBeat.OFTEN))
        assertEquals(15 * minute, WorkBeat.next(idle, now, false, now, true, WorkBeat.OFTEN))
        assertEquals(30 * minute, WorkBeat.next(busy, now, false, now, true, WorkBeat.AT_TIMES))
        assertEquals(60 * minute, WorkBeat.next(busy, now, false, now, true, 40))
    }

    @Test
    fun wakesForBookedStarts() {
        val booked = board(work(1, ai = Ai(Ai.BOOK, from = at(14, 4))))
        assertEquals(6 * minute, WorkBeat.next(booked, now, false, now, true))
        assertEquals(15 * minute, WorkBeat.next(board(work(1, ai = Ai(Ai.BOOK, from = at(18)))), now, false, now, true))
    }
}
