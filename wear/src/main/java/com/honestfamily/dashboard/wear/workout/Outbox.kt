package com.honestfamily.dashboard.wear.workout

import org.json.JSONArray
import org.json.JSONObject

sealed interface Op {
    val id: Long
    val date: String
    val slot: String
}

data class LiveOp(
    override val id: Long,
    override val date: String,
    override val slot: String,
    val state: LiveState,
) : Op

data class FinishOp(
    override val id: Long,
    override val date: String,
    override val slot: String,
    val rating: String?,
    val clientId: String,
) : Op

data class PullOp(
    override val id: Long,
    override val date: String,
    override val slot: String,
) : Op

data class Outbox(
    val ops: List<Op> = emptyList(),
    val seq: Long = 1,
    val sending: Long? = null,
) {
    val head: Op? get() = ops.firstOrNull()

    val empty: Boolean get() = ops.isEmpty()

    val waiting: Int
        get() = ops.sumOf { op ->
            when (op) {
                is LiveOp -> op.state.checks.size + op.state.weights.size + op.state.extra.size
                else -> 1
            }
        }

    fun change(date: String, slot: String, change: LiveState): Outbox {
        if (change.empty) return this
        val last = ops.lastOrNull()
        if (last is LiveOp && last.id != sending && last.date == date && last.slot == slot) {
            return copy(ops = ops.dropLast(1) + last.copy(state = mergeLive(last.state, change)))
        }
        return add { LiveOp(it, date, slot, change) }
    }

    fun finish(date: String, slot: String, rating: String?, clientId: String): Outbox =
        add { FinishOp(it, date, slot, rating, clientId) }

    fun pull(date: String, slot: String): Outbox {
        if (ops.any { it is PullOp && it.date == date }) return this
        return add { PullOp(it, date, slot) }
    }

    fun start(id: Long): Outbox = copy(sending = id)

    fun rest(): Outbox = copy(sending = null)

    fun sent(id: Long): Outbox = copy(ops = ops.filterNot { it.id == id }, sending = null)

    fun pending(date: String, slot: String): LiveState {
        val same = ops.filter { it.date == date && it.slot == slot }
        val from = same.indexOfLast { it !is LiveOp } + 1
        return same.drop(from).filterIsInstance<LiveOp>().fold(LiveState()) { all, op -> mergeLive(all, op.state) }
    }

    private fun add(make: (Long) -> Op): Outbox = copy(ops = ops + make(seq), seq = seq + 1)

    fun toJson(): JSONObject {
        val list = JSONArray()
        for (op in ops) {
            val json = JSONObject().put("id", op.id).put("date", op.date).put("slot", op.slot)
            when (op) {
                is LiveOp -> json.put("op", "live").put("state", op.state.toJson())
                is FinishOp -> json.put("op", "finish").put("rating", op.rating ?: JSONObject.NULL).put("client_id", op.clientId)
                is PullOp -> json.put("op", "pull")
            }
            list.put(json)
        }
        return JSONObject().put("seq", seq).put("ops", list)
    }

    companion object {
        fun of(json: JSONObject?): Outbox {
            if (json == null) return Outbox()
            val ops = json.optJSONArray("ops").objects().mapNotNull { o ->
                val id = o.long("id") ?: return@mapNotNull null
                val date = o.text("date") ?: return@mapNotNull null
                val slot = o.text("slot") ?: return@mapNotNull null
                when (o.text("op")) {
                    "live" -> LiveOp(id, date, slot, LiveState.of(o.optJSONObject("state")))
                    "finish" -> FinishOp(id, date, slot, o.text("rating"), o.text("client_id") ?: "w-$id-$date")
                    "pull" -> PullOp(id, date, slot)
                    else -> null
                }
            }
            val seq = maxOf(json.long("seq") ?: 1, (ops.maxOfOrNull { it.id } ?: 0) + 1)
            return Outbox(ops, seq)
        }
    }
}
