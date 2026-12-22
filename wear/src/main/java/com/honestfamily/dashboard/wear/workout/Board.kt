package com.honestfamily.dashboard.wear.workout

class Board(base: List<WorkoutRow>, val live: LiveState) {

    val all: List<WorkoutRow> = merged(base, live)

    val left: List<WorkoutRow> = ordered(all, live)

    val done: List<WorkoutRow> = all
        .filter { live.isOn(it.key) }
        .sortedByDescending { live.checks[it.key]?.at ?: 0 }

    val total: Int get() = all.size

    val next: WorkoutRow? get() = left.firstOrNull()

    val finished: Boolean get() = all.isNotEmpty() && left.isEmpty()

    val share: Float get() = if (all.isEmpty()) 0f else done.size.toFloat() / all.size

    fun row(key: String): WorkoutRow? = all.firstOrNull { it.key == key }

    fun chained(row: WorkoutRow): WorkoutRow? {
        if (!row.chain) return null
        val at = all.indexOfFirst { it.key == row.key }
        if (at < 0) return null
        return all.drop(at + 1).firstOrNull { it.block == row.block && it.timed && !live.isOn(it.key) }
    }

    companion object {
        private fun merged(base: List<WorkoutRow>, live: LiveState): List<WorkoutRow> {
            val rows = base
                .filter { live.extra[it.block]?.off != true }
                .map { row ->
                    val value = live.weights[row.block]?.v
                    if (value != null && row.weight != null) RowText.withWeight(row, value) else row
                }
            val known = rows.mapTo(HashSet()) { it.block }
            val added = live.extra.entries
                .filter { !it.value.off && it.key !in known }
                .sortedBy { it.value.at }
                .flatMap { (id, extra) -> extraRows(id, extra) }
            return rows + added
        }

        fun extraRows(id: String, extra: Extra): List<WorkoutRow> = (1..extra.sets).map { n ->
            WorkoutRow(
                key = "$id#$n",
                block = id,
                n = n,
                of = extra.sets,
                kind = WorkoutRow.EXTRA,
                title = extra.title,
                amount = if (extra.workSec > 0) RowText.span(extra.workSec) else "",
                restSec = extra.restSec,
                workSec = extra.workSec,
            )
        }

        private fun ordered(all: List<WorkoutRow>, live: LiveState): List<WorkoutRow> {
            val open = all.filter { !live.isOn(it.key) }
            val last = all.filter { live.isOn(it.key) }.maxByOrNull { live.checks[it.key]?.at ?: 0 } ?: return open
            val (same, others) = open.partition { it.block == last.block }
            return if (same.isEmpty()) open else same + others
        }
    }
}
