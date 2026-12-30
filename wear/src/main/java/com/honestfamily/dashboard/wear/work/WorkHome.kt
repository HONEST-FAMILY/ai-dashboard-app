package com.honestfamily.dashboard.wear.work

import com.honestfamily.dashboard.wear.Gap

sealed interface WorkHome {
    data object Loading : WorkHome
    data class Pair(val code: String?, val failed: Boolean) : WorkHome
    data class Trouble(val offline: Boolean, val busy: Boolean) : WorkHome
    data class Ready(val lineup: Lineup, val projects: List<Project>, val now: Long) : WorkHome
}

data class WorkLink(
    val waiting: Boolean = false,
    val offline: Boolean = false,
    val gap: Gap = Gap.INTERNET,
    val signedOut: Boolean = false,
    val busy: Boolean = false,
    val fetchedAt: Long = 0,
)

data class Lost(val title: String, val why: String)

data class Pill(val text: String, val key: String? = null, val item: Long? = null, val until: Long = 0)
