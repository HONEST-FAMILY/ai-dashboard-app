package com.honestfamily.dashboard.act

private const val RECIPE = "recipe"
private const val RECIPE_END = "recipe_end"
private const val QUIET_S = 180L
private val SPOKEN = setOf("say", "playing")
private val KEPT = setOf("timer", "alarm", "clock_stop")

private val Step.cooks: Boolean get() = tries.first().name.let { it == RECIPE || it == RECIPE_END }

val Doing.cooked: Boolean get() = has(RECIPE_END)

val Doing.quietMs: Long?
    get() = steps.firstOrNull { it.tries.first().name == RECIPE }?.let { (it.tries.first().json.optLong("quiet_s").takeIf { s -> s > 0 } ?: QUIET_S) * 1_000 }

val Doing.speaks: Boolean get() = steps.any { step -> step.tries.any { it.name in SPOKEN } }

val Doing.kept: Boolean get() = steps.all { step -> step.tries.all { it.name in KEPT } }

fun Doing.rest(): Doing? = steps.filter { !it.cooks }.ifEmpty { null }?.let { Doing(key, unlocked, forMs, sound, it) }

fun Doing.whole(did: List<Did>): List<Did> {
    val left = did.iterator()
    return steps.mapNotNull { step -> if (step.cooks) Did(0, "ok", 0) else if (left.hasNext()) left.next() else null }
}
