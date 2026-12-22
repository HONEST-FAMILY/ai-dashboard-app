package com.honestfamily.dashboard.wear.workout

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OutboxTest {

    private val day = Sample.TODAY
    private val slot = Sample.STRENGTH

    @Test
    fun changesOfOneDayTravelTogether() {
        val box = Outbox()
            .change(day, slot, Sample.checks("a#1" to 1))
            .change(day, slot, Sample.checks("a#2" to 2))
            .change(day, slot, LiveState(checks = mapOf("a#1" to Check(false, 3))))
        assertEquals(1, box.ops.size)
        val state = (box.head as LiveOp).state
        assertFalse(state.isOn("a#1"))
        assertTrue(state.isOn("a#2"))
    }

    @Test
    fun changeMadeWhileSendingWaitsForTheNextRound() {
        val first = Outbox().change(day, slot, Sample.checks("a#1" to 1))
        val busy = first.start(first.head!!.id).change(day, slot, Sample.checks("a#2" to 2))
        assertEquals(2, busy.ops.size)
        val after = busy.sent(first.head!!.id)
        assertEquals(setOf("a#2"), (after.head as LiveOp).state.checks.keys)
        assertEquals(setOf("a#2"), after.pending(day, slot).checks.keys)
    }

    @Test
    fun finishGoesAfterTheChecksAndOtherDaysKeepTheirTurn() {
        val box = Outbox()
            .change(day, slot, Sample.checks("a#1" to 1))
            .finish(day, slot, "ok", "id-1")
            .change(Sample.TOMORROW, Sample.SWIM, Sample.checks("b#1" to 2))
        assertEquals(listOf(LiveOp::class, FinishOp::class, LiveOp::class), box.ops.map { it::class })
        assertTrue(box.pending(day, slot).empty)
        assertEquals(setOf("b#1"), box.pending(Sample.TOMORROW, Sample.SWIM).checks.keys)
    }

    @Test
    fun sameDayPulledOnlyOnce() {
        val box = Outbox().pull(day, slot).pull(day, slot)
        assertEquals(1, box.ops.size)
    }

    @Test
    fun survivesBeingSavedWhileSending() {
        val box = Outbox()
            .change(day, slot, Sample.checks("a#1" to 1))
            .finish(day, slot, null, "id-1")
            .pull(Sample.TOMORROW, slot)
        val back = Outbox.of(JSONObject(box.start(1).toJson().toString()))
        assertEquals(box.ops, back.ops)
        assertEquals(null, back.sending)
        val more = back.change(day, slot, Sample.checks("a#2" to 5))
        assertEquals(more.ops.map { it.id }.distinct().size, more.ops.size)
        assertEquals(more.ops.map { it.id }.sorted(), more.ops.map { it.id })
    }
}
