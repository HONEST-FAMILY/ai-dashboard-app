package com.honestfamily.dashboard.wear.work

data class Lineup(
    val today: String,
    val mine: List<WorkItem> = emptyList(),
    val busy: List<WorkItem> = emptyList(),
    val late: List<WorkItem> = emptyList(),
    val tomorrow: List<WorkItem> = emptyList(),
    val done: List<DoneItem> = emptyList(),
    val fresh: Set<Long> = emptySet(),
    val others: List<WorkItem> = emptyList(),
) {
    val left: Int get() = mine.size + busy.size

    val share: Float get() = if (left + done.size == 0) 0f else done.size.toFloat() / (left + done.size)

    val all: List<WorkItem> get() = mine + busy + late + tomorrow + others

    fun item(id: Long): WorkItem? = all.find { it.id == id }

    fun sheet(id: Long): Sheet? =
        item(id)?.let { Sheet(it.title, it.project, it.color, it.note, it.rev) }
            ?: done.find { it.id == id }?.let { Sheet(it.title, it.project, it.color, it.was?.note, it.rev) }

    companion object {
        const val FRESH_MS = 16L * 60 * 60 * 1000
        const val SOON_MIN = 10
        const val LONG_MIN = 60

        fun of(board: WorkBoard, pins: Map<Long, Long>, later: Map<Long, Long>, now: Long): Lineup {
            val today = WorkDay.of(now)
            val minute = WorkDay.minute(now)
            val here = board.items.filter { it.date <= today && it.lastDay >= today }
            val issues = here.mapNotNull { it.issue }.toSet()
            val up = board.items
                .filter { it.lastDay < today && it.issue != null && it.issue !in issues }
                .filter { it.ai?.busy == true || fresh(it, later, now) }
                .sortedByDescending { it.date }
                .distinctBy { it.issue }
            val shown = here + up
            val (busy, mine) = shown.partition { it.ai?.busy == true }

            val pinnedAt = { item: WorkItem -> pins[item.id]?.takeIf { it >= WorkDay.start(now) } }
            val front = mine.mapNotNull { item ->
                val at = listOfNotNull(pinnedAt(item), if (due(item, minute)) dueAt(item, now) else null).maxOrNull()
                at?.let { item to it }
            }.sortedByDescending { it.second }.map { it.first }
            val rest = mine - front.toSet()
            val (back, plain) = rest.partition { fresh(it, later, now) }
            val (soon, row) = plain.partition { it.start != null && minute < it.start }

            return Lineup(
                today = today,
                mine = front + back.sortedByDescending { it.ai?.until } + row.sortedWith(order) + soon.sortedBy { it.start },
                busy = busy.sortedWith(compareBy({ rank(it.ai) }, { it.ai?.from ?: Long.MAX_VALUE }, { it.id })),
                late = (board.items.filter { it.lastDay < today } - up.toSet()).sortedWith(compareByDescending<WorkItem> { it.lastDay }.thenBy { it.position }.thenBy { it.id }),
                tomorrow = board.items.filter { it.date > today }.sortedWith(order),
                done = board.done.filter { it.at >= WorkDay.start(now) }.sortedByDescending { it.at },
                fresh = board.all.filter { fresh(it, later, now) }.map { it.id }.toSet(),
                others = board.others.orEmpty().filter { fresh(it, later, now) }.sortedByDescending { it.ai?.until },
            )
        }

        fun held(board: WorkBoard, pins: Map<Long, Long>, later: Map<Long, Long>, now: Long): Map<Long, Long> {
            val today = WorkDay.of(now)
            val own = pins.filterValues { it >= WorkDay.start(now) }
            val top = board.items
                .filter { it.id in own || (it.date == today && it.start == null && it.ai?.busy != true && !fresh(it, later, now)) }
                .sortedWith(order)
                .takeWhile { it.id in own }
                .map { it.id }
                .toSet()
            return own.filterKeys { it in top }
        }

        fun fresh(item: WorkItem, later: Map<Long, Long>, now: Long): Boolean {
            val ai = item.ai ?: return false
            val until = ai.until ?: return false
            return ai.open && !ai.busy && now - until < FRESH_MS && later[item.id] != until
        }

        fun due(item: WorkItem, minute: Int): Boolean {
            val start = item.start ?: return false
            return minute >= start - SOON_MIN && minute < (item.end?.takeIf { it > start } ?: (start + LONG_MIN))
        }

        fun dueAt(item: WorkItem, now: Long): Long? = item.start?.let { WorkDay.at(now, it - SOON_MIN) }

        private val order: Comparator<WorkItem> = compareBy({ it.position }, { it.date }, { it.id })

        private fun rank(ai: Ai?): Int = when (ai?.state) {
            Ai.WORK -> 0
            Ai.SENT, Ai.WAIT -> 1
            else -> 2
        }
    }
}
