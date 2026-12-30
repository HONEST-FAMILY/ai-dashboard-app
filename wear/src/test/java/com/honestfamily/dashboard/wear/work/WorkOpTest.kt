package com.honestfamily.dashboard.wear.work

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WorkOpTest {
    private val now = at(14)

    private fun op(type: String, id: Long, date: String? = null, first: Boolean = false, text: String? = null, key: String = "$type$id") =
        WorkOp(key, now, type, id, date, first, text)

    @Test
    fun finishingMovesTheRowToTheFinishedList() {
        val b = board(work(1), work(2)).with(op(WorkOp.DONE, 1))
        assertEquals(listOf(2L), b.items.map { it.id })
        assertEquals(DoneItem(1, "일 1", "가나다", now, work(1), "#2563EB"), b.done.single())
        assertEquals(b, b.with(op(WorkOp.DONE, 1)))
    }

    @Test
    fun puttingBackKeepsTheTitleUntilTheServerAnswers() {
        val b = board(work(1), done = listOf(DoneItem(5, "보고서", "가나다", now))).with(op(WorkOp.UNDO, 5))
        assertEquals(emptyList<DoneItem>(), b.done)
        assertEquals("보고서", b.items.last().title)
        assertEquals(TODAY, b.items.last().date)
        assertTrue(b.items.last().position > b.items.first().position)
    }

    @Test
    fun placingFirstAndLastAndOnAnotherDay() {
        val b = board(work(1), work(2), work(3))
        assertEquals(listOf(3L, 1L, 2L), Lineup.of(b.with(op(WorkOp.PLACE, 3, TODAY, true)), emptyMap(), emptyMap(), now).mine.map { it.id })
        assertEquals(listOf(2L, 3L, 1L), Lineup.of(b.with(op(WorkOp.PLACE, 1, TODAY)), emptyMap(), emptyMap(), now).mine.map { it.id })
        val moved = Lineup.of(b.with(op(WorkOp.PLACE, 1, TOMORROW)), emptyMap(), emptyMap(), now)
        assertEquals(listOf(2L, 3L), moved.mine.map { it.id })
        assertEquals(listOf(1L), moved.tomorrow.map { it.id })
    }

    @Test
    fun placingWorkOfSeveralDaysKeepsItsDays() {
        val long = work(1, "2027-01-04", until = "2027-01-09")
        val same = board(long, work(2)).with(op(WorkOp.PLACE, 1, TODAY)).items.first()
        assertEquals("2027-01-04", same.date)
        assertEquals("2027-01-09", same.until)
        val old = board(work(1, "2027-01-02", until = YESTERDAY)).with(op(WorkOp.PLACE, 1, TODAY)).items.first()
        assertEquals(TODAY, old.date)
        assertNull(old.until)
    }

    @Test
    fun orderingHandsTheRowToTheAi() {
        val b = board(work(1, ai = ended(at(13))), work(2)).with(op(WorkOp.ORDER, 1, text = "마저 해"))
        assertEquals(Ai.SENT, b.items.first().ai?.state)
        assertTrue(b.items.first().ai!!.busy)
        val more = board(work(1, ai = working(at(13)))).with(op(WorkOp.ORDER, 1, text = "이것도"))
        assertEquals(Ai.WORK, more.items.first().ai?.state)
    }

    @Test
    fun orderingAnOtherJobTakesItOffTheList() {
        val b = board(work(1), others = listOf(other(900, ended(at(13))), other(901, ended(at(13)))))
        assertEquals(listOf(901L), b.with(op(WorkOp.ORDER, 900, text = "하나 더")).others?.map { it.id })
        assertEquals(b.items, b.with(op(WorkOp.ORDER, 900, text = "하나 더")).items)
        assertNull(board(work(1)).with(op(WorkOp.ORDER, 1, text = "해")).others)
    }

    @Test
    fun theBoardKeepsItsOtherJobsOnDisk() {
        val b = board(work(1), others = listOf(other(900, ended(at(13)))), look = 60).copy(rings = 3, fitnessMark = "a1")
        assertEquals(b, WorkBoard.of(JSONObject(b.toJson().toString())))
        val old = board(work(1))
        assertEquals(old, WorkBoard.of(JSONObject(old.toJson().toString())))
        assertNull(WorkBoard.of(JSONObject(old.toJson().toString()))!!.others)
        assertNull(WorkBoard.of(JSONObject(old.toJson().toString()))!!.fitnessMark)
    }

    @Test
    fun addedWorkWaitsAtTheEndOfTheDay() {
        val b = board(work(1), work(2, TOMORROW)).with(op(WorkOp.ADD, -now, TODAY, text = "우체국"))
        val item = b.items.last()
        assertTrue(item.waiting)
        assertEquals("우체국", item.title)
        assertEquals(listOf(1L, -now), Lineup.of(b, emptyMap(), emptyMap(), now).mine.map { it.id })
    }

    @Test
    fun anUnsentFinishIsSimplyTakenBack() {
        var s = WorkSaved(board(work(1), work(2)), now)
        s = s.done(op(WorkOp.DONE, 1))
        assertEquals(1, s.box.ops.size)
        s = s.undone(op(WorkOp.UNDO, 1))
        assertTrue(s.box.empty)
        assertEquals(2, s.view!!.items.size)
        s = s.done(op(WorkOp.DONE, 1))
        s = s.copy(box = s.box.tried("done1"))
        s = s.undone(op(WorkOp.UNDO, 1))
        assertEquals(listOf(WorkOp.DONE, WorkOp.UNDO), s.box.ops.map { it.type })
        assertEquals(setOf(1L, 2L), s.view!!.items.map { it.id }.toSet())
    }

    @Test
    fun aFinishThatMayHaveArrivedIsUndoneOnTheServerToo() {
        val item = work(1, YESTERDAY, position = 4, ai = ended(at(13)))
        var s = WorkSaved(board(item, work(2)), now).done(op(WorkOp.DONE, 1))
        s = s.copy(box = s.box.tried("done1"))
        s = WorkSaved.of(org.json.JSONObject(s.toJson().toString()), s.board, s.fetchedAt)
        assertNull(s.box.unsentFinish(1))
        assertNull(s.takenBack("done1", s))
        s = s.undone(op(WorkOp.UNDO, 1))
        assertEquals(listOf(WorkOp.DONE, WorkOp.UNDO), s.box.ops.map { it.type })
        assertEquals(item, s.view!!.items.single { it.id == 1L })
        assertTrue(s.view!!.done.isEmpty())
    }

    @Test
    fun aPinGivesWayWhenTheWebChangesTheOrder() {
        fun pinned(vararg ids: Long) = ids.fold(WorkSaved(board(work(1), work(2), work(3)), now)) { s, id ->
            s.placed(op(WorkOp.PLACE, id, TODAY, true, key = "p$id"), TODAY)
        }
        fun after(s: WorkSaved, vararg items: WorkItem) = s.copy(box = WorkBox()).received(board(*items), now).pins.keys
        assertEquals(setOf(3L), after(pinned(3), work(3, position = 0), work(1, position = 1), work(2, position = 2)))
        assertEquals(setOf(2L, 3L), after(pinned(2, 3), work(3, position = 0), work(2, position = 1), work(1, position = 2)))
        assertEquals(emptySet<Long>(), after(pinned(3), work(1, position = 0), work(2, position = 1), work(3, position = 2)))
        assertEquals(setOf(3L), after(pinned(2, 3), work(3, position = 0), work(1, position = 1), work(2, position = 2)))
        val busy = work(1, position = 0, ai = working(at(13)))
        val back = work(1, position = 0, ai = ended(at(13)))
        val timed = work(1, position = 0, start = 1000)
        listOf(busy, back, timed).forEach { assertEquals(setOf(3L), after(pinned(3), it, work(3, position = 1), work(2, position = 2))) }
        assertEquals(setOf(3L), pinned(3).received(board(work(1), work(2), work(3)), now).pins.keys)
    }

    @Test
    fun firstLaterAndTomorrow() {
        var s = WorkSaved(board(work(1), work(2, ai = ended(at(13))), work(3)), now)
        fun order() = s.lineup(now)!!.mine.map { it.id }
        assertEquals(listOf(2L, 1L, 3L), order())
        s = s.placed(op(WorkOp.PLACE, 3, TODAY, true, key = "a"), TODAY)
        assertEquals(listOf(3L, 2L, 1L), order())
        s = s.placed(op(WorkOp.PLACE, 2, TODAY, false, key = "b"), TODAY)
        assertEquals(listOf(3L, 1L, 2L), order())
        s = s.placed(op(WorkOp.PLACE, 3, TODAY, false, key = "c"), TODAY)
        assertEquals(listOf(1L, 2L, 3L), order())
        s = s.placed(op(WorkOp.PLACE, 1, TOMORROW, false, key = "d"), TODAY)
        assertEquals(listOf(2L, 3L), order())
        assertEquals(listOf(1L), s.lineup(now)!!.tomorrow.map { it.id })
        s = s.placed(op(WorkOp.PLACE, 2, TODAY, true, key = "e"), TODAY)
        assertEquals(listOf(2L, 3L), order())
    }

    @Test
    fun theWholeBackAndForth() {
        var s = WorkSaved(board(work(1), work(2), work(3)), at(9))
        fun order(at: Long) = s.lineup(at)!!.mine.map { it.id }
        s = s.ordered(op(WorkOp.ORDER, 1, text = "만들어 줘").copy(at = at(9)))
        assertEquals(listOf(2L, 3L), order(at(9)))
        s = s.copy(box = WorkBox()).received(board(work(1, ai = working(at(9)), issue = 7), work(2), work(3)), at(9, 1))
        s = s.done(op(WorkOp.DONE, 2).copy(at = at(9, 30)))
        assertEquals(listOf(3L), order(at(9, 30)))
        s = s.copy(box = WorkBox()).received(board(work(1, ai = ended(at(9, 40)), issue = 7), work(3), done = listOf(DoneItem(2, "일 2", null, at(9, 30)))), at(9, 41))
        assertEquals(listOf(1L, 3L), order(at(9, 41)))
        s = s.done(op(WorkOp.DONE, 1).copy(at = at(9, 50)))
        assertEquals(listOf(3L), order(at(9, 50)))
        assertEquals(listOf(1L, 2L), s.lineup(at(9, 50))!!.done.map { it.id })
    }

    @Test
    fun savedStateSurvivesTheDisk() {
        var s = WorkSaved(board(work(1), work(2, ai = ended(at(13)))), now, heard = setOf(5L, -9L))
        s = s.placed(op(WorkOp.PLACE, 1, TODAY, true), TODAY)
        s = s.placed(op(WorkOp.PLACE, 2, TODAY, false), TODAY)
        s = s.added(op(WorkOp.ADD, -now, TOMORROW, text = "\"따옴표\" 있는 일"))
        val back = WorkSaved.of(org.json.JSONObject(s.toJson().toString()), s.board, s.fetchedAt)
        assertEquals(s, back)
        val empty = WorkSaved.of(null, null, 0)
        assertNull(empty.heard)
        assertTrue(empty.box.empty)
    }

    @Test
    fun boardSurvivesTheDisk() {
        val b = board(
            work(1, ai = ended(at(13), state = Ai.PART).copy(todo = listOf("가격 정하기"))),
            work(2, start = 600, end = 660, until = TOMORROW, project = null, closed = true),
            done = listOf(DoneItem(3, "끝", null, now)),
        )
        assertEquals(b, WorkBoard.of(org.json.JSONObject(b.toJson().toString())))
    }

    @Test
    fun brokenOpsAreDropped() {
        assertTrue(WorkBox.of(JSONArray("[{\"type\":\"fly\",\"key\":\"a\",\"at\":1,\"id\":2},{\"type\":\"done\"}]")).empty)
        assertNotNull(WorkBox.of(JSONArray("[{\"type\":\"done\",\"key\":\"a\",\"at\":1,\"id\":2}]")).head)
        assertNull(WorkBoard.of(org.json.JSONObject("{\"day\":\"2027-01-06\"}")))
    }

    @Test
    fun anAnswerFromTheServerClearsOldPins() {
        var s = WorkSaved(board(work(1), work(2)), now)
        s = s.placed(op(WorkOp.PLACE, 1, TODAY, true), TODAY)
        s = s.received(board(work(2)), now)
        assertTrue(s.pins.isEmpty())
        s = s.placed(op(WorkOp.PLACE, 2, TODAY, true), TODAY).received(board(work(2)), at(6, 0, 7))
        assertTrue(s.pins.isEmpty())
    }
}
