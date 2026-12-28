package com.honestfamily.dashboard.wear.work

import com.honestfamily.dashboard.wear.workout.long
import org.json.JSONArray
import org.json.JSONObject

data class WorkSaved(
    val board: WorkBoard? = null,
    val fetchedAt: Long = 0,
    val box: WorkBox = WorkBox(),
    val pins: Map<Long, Long> = emptyMap(),
    val later: Map<Long, Long> = emptyMap(),
    val heard: Set<Long>? = null,
    val actedAt: Long = 0,
) {
    val view: WorkBoard? get() = board?.with(box.ops)

    val lastAct: Long get() = maxOf(actedAt, board?.actedAt ?: 0)

    fun lineup(now: Long): Lineup? = view?.let { Lineup.of(it, pins, later, now) }

    fun done(op: WorkOp): WorkSaved = copy(box = box.add(op), pins = pins - op.id, actedAt = op.at)

    fun undone(op: WorkOp): WorkSaved =
        copy(box = box.unsentFinish(op.id)?.let { box.without(it) } ?: box.add(op), actedAt = op.at)

    fun takenBack(key: String, before: WorkSaved): WorkSaved? =
        box.without(key)?.let { copy(box = it, pins = before.pins, later = before.later) }

    fun checked(id: Long, at: Long): WorkSaved =
        copy(later = view?.item(id)?.ai?.until?.let { later + (id to it) } ?: later, actedAt = at)

    fun placed(op: WorkOp, today: String): WorkSaved {
        val until = view?.items?.find { it.id == op.id }?.ai?.until
        return copy(
            box = box.add(op),
            pins = if (op.first && op.date == today) pins + (op.id to op.at) else pins - op.id,
            later = if (!op.first && until != null) later + (op.id to until) else later - op.id,
            actedAt = op.at,
        )
    }

    fun ordered(op: WorkOp): WorkSaved = copy(box = box.add(op), pins = pins - op.id, later = later - op.id, actedAt = op.at)

    fun added(op: WorkOp): WorkSaved = copy(box = box.add(op), actedAt = op.at)

    fun received(fresh: WorkBoard, at: Long): WorkSaved {
        val ids = fresh.all.map { it.id }.toSet()
        return copy(
            board = fresh,
            fetchedAt = at,
            pins = Lineup.held(fresh.with(box.ops), pins, later, at),
            later = later.filter { (id, until) -> id in ids || at - until < Lineup.FRESH_MS },
        )
    }

    fun toJson(): JSONObject = JSONObject()
        .put("ops", box.toJson())
        .put("pins", pairs(pins))
        .put("later", pairs(later))
        .put("heard", heard?.let { JSONArray(it.toList()) } ?: JSONObject.NULL)
        .put("acted_at", actedAt)

    private fun pairs(map: Map<Long, Long>): JSONObject = JSONObject().also { json -> map.forEach { (k, v) -> json.put(k.toString(), v) } }

    companion object {
        fun of(json: JSONObject?, board: WorkBoard?, fetchedAt: Long): WorkSaved = WorkSaved(
            board = board,
            fetchedAt = fetchedAt,
            box = WorkBox.of(json?.optJSONArray("ops")),
            pins = pairs(json?.optJSONObject("pins")),
            later = pairs(json?.optJSONObject("later")),
            heard = json?.optJSONArray("heard")?.let { list -> (0 until list.length()).map { list.optLong(it) }.toSet() },
            actedAt = json?.long("acted_at") ?: 0,
        )

        private fun pairs(json: JSONObject?): Map<Long, Long> {
            if (json == null) return emptyMap()
            return json.keys().asSequence().mapNotNull { key ->
                val id = key.toLongOrNull() ?: return@mapNotNull null
                val at = json.long(key) ?: return@mapNotNull null
                id to at
            }.toMap()
        }
    }
}
