package com.honestfamily.dashboard.wear.workout

import org.json.JSONArray
import org.json.JSONObject

data class WorkoutRow(
    val key: String,
    val block: String,
    val n: Int = 1,
    val of: Int = 1,
    val kind: String = CHECK,
    val title: String,
    val amount: String = "",
    val restSec: Int = 0,
    val workSec: Int = 0,
    val chain: Boolean = false,
    val weight: Double? = null,
    val unit: String? = null,
    val increment: Double = 0.0,
    val reps: Int? = null,
    val level: Int? = null,
    val heart: String? = null,
    val hard: Boolean = false,
    val cue: String = "",
) {
    val timed: Boolean get() = workSec > 0

    val weighted: Boolean get() = weight != null && increment > 0

    fun toJson(): JSONObject = JSONObject()
        .put("key", key)
        .put("block", block)
        .put("n", n)
        .put("of", of)
        .put("kind", kind)
        .put("title", title)
        .put("amount", amount)
        .put("rest_sec", restSec)
        .put("work_sec", if (workSec > 0) workSec else JSONObject.NULL)
        .put("chain", chain)
        .put("weight", weight?.let { plainNumber(it) } ?: JSONObject.NULL)
        .put("unit", unit ?: JSONObject.NULL)
        .put("increment", if (increment > 0) plainNumber(increment) else JSONObject.NULL)
        .put("reps", reps ?: JSONObject.NULL)
        .put("level", level ?: JSONObject.NULL)
        .put("heart", heart ?: JSONObject.NULL)
        .put("hard", hard)
        .put("cue", cue)

    companion object {
        const val SET = "set"
        const val TIMED = "timed"
        const val PHASE = "phase"
        const val SWIM = "swim"
        const val CHECK = "check"
        const val EXTRA = "extra"

        fun list(array: JSONArray?): List<WorkoutRow> = array.objects().mapNotNull { of(it) }.distinctBy { it.key }

        fun of(json: JSONObject): WorkoutRow? {
            val key = json.text("key") ?: return null
            val block = json.text("block") ?: key.substringBefore('#')
            return WorkoutRow(
                key = key,
                block = block,
                n = (json.int("n") ?: 1).coerceAtLeast(1),
                of = (json.int("of") ?: 1).coerceAtLeast(1),
                kind = json.text("kind") ?: CHECK,
                title = json.text("title") ?: block,
                amount = json.text("amount") ?: "",
                restSec = (json.int("rest_sec") ?: 0).coerceAtLeast(0),
                workSec = (json.int("work_sec") ?: 0).coerceAtLeast(0),
                chain = json.flag("chain"),
                weight = json.number("weight"),
                unit = json.text("unit"),
                increment = json.number("increment") ?: 0.0,
                reps = json.int("reps"),
                level = json.int("level"),
                heart = json.text("heart"),
                hard = json.flag("hard"),
                cue = json.text("cue") ?: "",
            )
        }
    }
}
