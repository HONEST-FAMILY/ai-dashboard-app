package com.honestfamily.dashboard.wear.workout

import com.honestfamily.dashboard.wear.Gap

sealed interface Home {
    data object Loading : Home
    data class Pair(val code: String?, val failed: Boolean) : Home
    data class Trouble(val offline: Boolean, val busy: Boolean) : Home
    data object NotStarted : Home
    data class Late(val doc: Doc) : Home
    data class Work(val doc: Doc) : Home
    data class Done(val outcome: Outcome, val more: NextDay?, val canPull: Boolean) : Home
    data class Rest(val next: NextDay?, val canPull: Boolean) : Home
}

data class Link(
    val waiting: Int = 0,
    val offline: Boolean = false,
    val gap: Gap = Gap.INTERNET,
    val signedOut: Boolean = false,
    val busy: Boolean = false,
)

data class Cue(val id: Long, val row: WorkoutRow?, val until: Long)
