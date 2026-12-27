package com.honestfamily.dashboard.wear.stretch

import com.honestfamily.dashboard.wear.workout.long
import com.honestfamily.dashboard.wear.workout.objects
import com.honestfamily.dashboard.wear.workout.text
import org.json.JSONObject

data class Beat(val at: Long, val text: String, val clip: String?)

data class Move(val name: String, val side: String?, val clip: String, val ms: Long, val beats: List<Beat>, val first: String? = null) {
    val called: String get() = listOfNotNull(name, side).joinToString(", ")
}

data class Mark(val at: Long, val move: Int, val beat: Int, val clip: String?) {
    val opens: Boolean get() = beat < 0
}

data class Scene(val move: Move, val index: Int, val next: Move?, val now: String?, val left: Long, val share: Float) {
    val beside: String? get() = move.side?.takeIf { now?.contains(it) != true }
}

data class Course(val key: String, val name: String, val about: String, val moves: List<Move>) {
    val starts: List<Long> = moves.runningFold(LEAD_MS) { at, move -> at + move.ms }

    val total: Long get() = starts.last()

    val length: Long get() = total - LEAD_MS

    val marks: List<Mark> = moves.flatMapIndexed { i, move ->
        listOf(Mark(starts[i], i, -1, move.clip)) + move.beats.mapIndexed { b, beat -> Mark(starts[i] + beat.at, i, b, beat.clip) }
    } + Mark(total, moves.size, -1, null)

    fun clips(from: Long = 0): Set<String> = (marks.filter { it.at > from } + marks).mapNotNull { it.clip }.toSet()

    fun after(elapsed: Long): Mark? = marks.firstOrNull { it.at > elapsed }

    fun said(elapsed: Long): String? = marks.lastOrNull { it.at <= elapsed }?.clip

    fun move(elapsed: Long): Int = starts.indexOfLast { it <= elapsed }.coerceAtMost(moves.size - 1)

    fun scene(elapsed: Long): Scene? {
        if (elapsed >= total) return null
        val at = move(elapsed)
        if (at < 0) return null
        val move = moves[at]
        val inside = elapsed - starts[at]
        val left = move.ms - inside
        return Scene(move, at, moves.getOrNull(at + 1), move.beats.lastOrNull { it.at <= inside }?.text ?: move.first ?: move.side, left, left.toFloat() / move.ms)
    }

    fun forward(elapsed: Long): Long = starts[(move(elapsed) + 1).coerceIn(0, moves.size)]

    fun backward(elapsed: Long): Long {
        val at = move(elapsed)
        if (at < 0) return LEAD_MS
        return starts[if (elapsed - starts[at] > AGAIN_MS) at else (at - 1).coerceAtLeast(0)]
    }

    companion object {
        const val LEAD_MS = 5_000L
        const val AGAIN_MS = 4_000L

        fun list(json: JSONObject?): List<Course> = json?.optJSONArray("courses").objects().mapNotNull { course ->
            Course(
                key = course.text("key") ?: return@mapNotNull null,
                name = course.text("name") ?: return@mapNotNull null,
                about = course.text("about").orEmpty(),
                moves = course.optJSONArray("moves").objects().mapNotNull { move ->
                    Move(
                        name = move.text("name") ?: return@mapNotNull null,
                        side = move.text("side"),
                        clip = move.text("clip") ?: return@mapNotNull null,
                        ms = move.long("ms") ?: return@mapNotNull null,
                        beats = move.optJSONArray("beats").objects().mapNotNull { beat ->
                            Beat(beat.long("at") ?: return@mapNotNull null, beat.text("text") ?: return@mapNotNull null, beat.text("clip"))
                        },
                        first = move.text("first"),
                    )
                },
            )
        }
    }
}
