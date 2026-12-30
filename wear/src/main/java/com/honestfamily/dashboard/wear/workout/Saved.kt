package com.honestfamily.dashboard.wear.workout

import org.json.JSONObject
import java.util.UUID
import kotlin.math.abs

data class Saved(
    val payload: Payload? = null,
    val doc: Doc? = null,
    val late: Doc? = null,
    val outcome: Outcome? = null,
    val outbox: Outbox = Outbox(),
) {
    fun toJson(): JSONObject = JSONObject()
        .put("doc", doc?.toJson() ?: JSONObject.NULL)
        .put("late", late?.toJson() ?: JSONObject.NULL)
        .put("outcome", outcome?.toJson() ?: JSONObject.NULL)
        .put("outbox", outbox.toJson())

    fun change(change: LiveState, now: Long): Saved {
        val open = doc ?: return this
        return copy(
            doc = open.copy(live = mergeLive(open.live, change), touchedAt = now),
            outbox = outbox.change(open.date, open.slot, change),
        )
    }

    fun stamp(now: Long, last: Long?): Long = maxOf(now, (last ?: 0) + 1)

    fun checked(key: String, on: Boolean, now: Long): Saved {
        val at = stamp(now, doc?.live?.checks?.get(key)?.at)
        return change(LiveState(checks = mapOf(key to Check(on, at))), now)
    }

    fun weighed(block: String, value: Double, now: Long): Saved {
        val at = stamp(now, doc?.live?.weights?.get(block)?.at)
        return change(LiveState(weights = mapOf(block to Weight(value, at))), now)
    }

    fun added(id: String, extra: Extra, now: Long): Saved =
        change(LiveState(extra = mapOf(id to extra)), now)

    fun removed(id: String, now: Long): Saved {
        val extra = doc?.live?.extra?.get(id) ?: return this
        return change(LiveState(extra = mapOf(id to extra.copy(off = true, at = stamp(now, extra.at)))), now)
    }

    fun finished(rating: String?, clientId: String, now: Long): Saved {
        val open = doc ?: return this
        if (open.closed) return this
        return copy(
            doc = open.copy(closedAt = now),
            outcome = Outcome(open.date, open.slot, open.title, next = payload?.after(open.date)),
            outbox = outbox.finish(open.date, open.slot, rating, clientId),
        )
    }

    fun lateFinished(clientId: String): Saved {
        val open = late ?: return this
        return copy(late = null, outbox = outbox.finish(open.date, open.slot, null, clientId))
    }

    fun answered(op: FinishOp, refusal: String? = null): Saved {
        val mine = outcome?.takeIf { it.date == op.date && it.slot == op.slot }
        return copy(
            outcome = mine?.copy(sent = refusal == null, refusal = refusal) ?: outcome,
            outbox = outbox.sent(op.id),
        )
    }

    fun pulled(today: String): Saved {
        val plan = payload?.preview ?: return this
        return copy(
            doc = Doc(today, plan.slot, plan.title, plan.rows),
            outcome = null,
            outbox = outbox.pull(today, plan.slot),
        )
    }

    fun received(live: ServerLive): Saved {
        val open = doc ?: return this
        if (open.date != live.date || open.slot != live.slot) return this
        return copy(
            doc = open.copy(
                rows = live.rows.ifEmpty { open.rows },
                live = mergeLive(live.state, outbox.pending(open.date, open.slot)),
            ),
        )
    }

    fun received(fresh: Payload, now: Long, busy: Boolean = false): Saved {
        var next = copy(payload = fresh)
        val open = doc
        val plan = fresh.workout
        if (open != null && !open.closed && plan != null && fresh.date == open.date && plan.slot == open.slot) {
            next = next.copy(
                doc = open.copy(
                    title = plan.title.ifEmpty { open.title },
                    rows = plan.rows,
                    live = mergeLive(fresh.live?.state ?: LiveState(), outbox.pending(open.date, open.slot)),
                ),
            )
        }
        val waiting = outcome
        if (waiting != null && outbox.ops.none { it is FinishOp && it.date == waiting.date && it.slot == waiting.slot }) {
            val result = fresh.completed?.takeIf { it.slot == waiting.slot }
                ?: fresh.done.lastOrNull { it.slot == waiting.slot && fresh.date == waiting.date }
            if (result != null) {
                next = next.copy(outcome = waiting.copy(lines = result.lines, next = fresh.after(waiting.date), sent = true, refusal = null))
            }
        }
        return next.settled(now, busy)
    }

    fun settled(now: Long, busy: Boolean = false): Saved {
        val today = Day.of(now)
        return leftBehind(today, now).replaced(today, busy).opened(today)
    }

    private fun leftBehind(today: String, now: Long): Saved {
        val open = doc ?: return this
        if (open.date == today) return this
        if (open.closed) return if (abs(now - open.closedAt) < RESULT_MS) this else copy(doc = null, outcome = null)
        if (!open.started || open.touchedAt == 0L) return copy(doc = null)
        if (now - open.touchedAt < CARRY_MS) return this
        if (open.board.finished) {
            return copy(doc = null, outbox = outbox.finish(open.date, open.slot, null, UUID.randomUUID().toString()))
        }
        return copy(doc = null, late = open)
    }

    private fun replaced(today: String, busy: Boolean): Saved {
        val open = doc ?: return this
        val fresh = payload ?: return this
        if (open.date != today || fresh.date != today || fresh.setupNeeded) return this
        val plan = fresh.workout
        if (outbox.ops.any { it.date == open.date && (it is FinishOp || it is PullOp) }) return this
        if (open.closed) {
            return if (plan != null && fresh.at > open.closedAt) copy(doc = null, outcome = null) else this
        }
        val over = fresh.done.any { it.slot == open.slot } && plan?.slot != open.slot
        val other = plan?.slot != open.slot && !busy && (!open.started || open.touchedAt == 0L)
        return if (over || other) copy(doc = null, outcome = null) else this
    }

    private fun opened(today: String): Saved {
        if (doc != null) return this
        val fresh = payload ?: return this
        if (fresh.setupNeeded) return this
        val plan = fresh.workout
        if (fresh.date == today && plan != null) {
            val live = fresh.live?.takeIf { it.date == today && it.slot == plan.slot }?.state ?: LiveState()
            return copy(
                doc = Doc(today, plan.slot, plan.title, plan.rows, mergeLive(live, outbox.pending(today, plan.slot))),
                outcome = null,
            )
        }
        val ahead = fresh.preview
        if (fresh.date < today && fresh.next?.date == today && ahead != null && ahead.slot == fresh.next.slot) {
            return copy(
                doc = Doc(today, ahead.slot, ahead.title, ahead.rows, outbox.pending(today, ahead.slot)),
                outcome = null,
            )
        }
        return this
    }

    companion object {
        const val CARRY_MS = 4L * 60 * 60 * 1000
        const val RESULT_MS = 30L * 60 * 1000

        fun of(json: JSONObject?, payload: Payload?): Saved {
            if (json == null) return Saved(payload = payload)
            return Saved(
                payload = payload,
                doc = Doc.of(json.optJSONObject("doc")),
                late = Doc.of(json.optJSONObject("late")),
                outcome = Outcome.of(json.optJSONObject("outcome")),
                outbox = Outbox.of(json.optJSONObject("outbox")),
            )
        }
    }
}
