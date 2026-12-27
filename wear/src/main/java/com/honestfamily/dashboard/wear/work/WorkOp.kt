package com.honestfamily.dashboard.wear.work

import com.honestfamily.dashboard.wear.workout.flag
import com.honestfamily.dashboard.wear.workout.long
import com.honestfamily.dashboard.wear.workout.objects
import com.honestfamily.dashboard.wear.workout.text
import org.json.JSONArray
import org.json.JSONObject

data class WorkOp(
    val key: String,
    val at: Long,
    val type: String,
    val id: Long,
    val date: String? = null,
    val first: Boolean = false,
    val text: String? = null,
    val project: Long? = null,
) {
    fun toJson(): JSONObject = JSONObject()
        .put("key", key)
        .put("at", at)
        .put("type", type)
        .put("id", id)
        .put("date", date ?: JSONObject.NULL)
        .put("first", first)
        .put("text", text ?: JSONObject.NULL)
        .put("project_id", project ?: JSONObject.NULL)

    companion object {
        const val DONE = "done"
        const val UNDO = "undo"
        const val PLACE = "place"
        const val ORDER = "order"
        const val ADD = "add"

        fun of(json: JSONObject?): WorkOp? {
            val type = json?.text("type") ?: return null
            if (type !in setOf(DONE, UNDO, PLACE, ORDER, ADD)) return null
            return WorkOp(
                key = json.text("key") ?: return null,
                at = json.long("at") ?: return null,
                type = type,
                id = json.long("id") ?: return null,
                date = json.text("date"),
                first = json.flag("first"),
                text = json.text("text"),
                project = json.long("project_id"),
            )
        }
    }
}

data class WorkBox(val ops: List<WorkOp> = emptyList(), val sending: String? = null) {
    val head: WorkOp? get() = ops.firstOrNull()

    val empty: Boolean get() = ops.isEmpty()

    fun add(op: WorkOp): WorkBox = copy(ops = ops + op)

    fun start(key: String): WorkBox = copy(sending = key)

    fun rest(): WorkBox = copy(sending = null)

    fun sent(key: String): WorkBox = copy(ops = ops.filterNot { it.key == key }, sending = null)

    fun without(key: String): WorkBox? =
        if (key == sending || ops.none { it.key == key }) null else copy(ops = ops.filterNot { it.key == key })

    fun unsentFinish(id: Long): String? =
        ops.lastOrNull { it.id == id }?.takeIf { it.type == WorkOp.DONE && it.key != sending }?.key

    fun toJson(): JSONArray = JSONArray(ops.map { it.toJson() })

    companion object {
        fun of(json: JSONArray?): WorkBox = WorkBox(json.objects().mapNotNull { WorkOp.of(it) })
    }
}

fun WorkBoard.with(ops: List<WorkOp>): WorkBoard = ops.fold(this) { board, op -> board.with(op) }

fun WorkBoard.with(op: WorkOp): WorkBoard = when (op.type) {
    WorkOp.DONE -> items.find { it.id == op.id }?.let { item ->
        copy(
            items = items - item,
            done = listOf(DoneItem(item.id, item.title, item.project, op.at)) + done.filterNot { it.id == item.id },
        )
    } ?: this
    WorkOp.UNDO -> done.find { it.id == op.id }?.let { old ->
        copy(
            items = items.filterNot { it.id == old.id } + WorkItem(old.id, old.title, old.project, date = op.date ?: day, position = spot(op.date ?: day, false)),
            done = done - old,
        )
    } ?: this
    WorkOp.PLACE -> change(op.id) { item ->
        val date = op.date ?: day
        val covers = item.until != null && item.date <= date && item.until >= date
        item.copy(
            date = if (covers) item.date else date,
            until = item.until?.takeIf { it > date || covers },
            position = spot(date, op.first, item.id),
        )
    }
    WorkOp.ORDER -> change(op.id) { item ->
        if (item.ai?.moving == true) item else item.copy(ai = Ai(Ai.SENT, from = op.at), closed = false)
    }
    WorkOp.ADD -> if (op.text == null || items.any { it.id == op.id }) this else {
        val date = op.date ?: day
        copy(items = items + WorkItem(op.id, op.text, date = date, position = spot(date, false)))
    }
    else -> this
}

private fun WorkBoard.change(id: Long, by: (WorkItem) -> WorkItem): WorkBoard =
    if (items.none { it.id == id }) this else copy(items = items.map { if (it.id == id) by(it) else it })

private fun WorkBoard.spot(date: String, first: Boolean, but: Long? = null): Int {
    val row = items.filter { it.id != but && it.date <= date && it.lastDay >= date }.map { it.position }
    return if (first) (row.minOrNull() ?: 0) - 1 else (row.maxOrNull() ?: -1) + 1
}
