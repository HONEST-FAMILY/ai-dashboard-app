package com.honestfamily.dashboard.wear.workout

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
    val apart: Boolean = false,
    val signedOut: Boolean = false,
    val busy: Boolean = false,
) {
    val why: String get() = if (apart) "폰과 끊김" else "인터넷 없음"
    val need: String get() = if (apart) "폰 블루투스나 와이파이" else "폰 데이터나 와이파이"
}

data class Cue(val id: Long, val row: WorkoutRow?, val until: Long)
