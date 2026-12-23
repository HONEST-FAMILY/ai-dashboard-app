package com.honestfamily.dashboard.voice

enum class Phase { OFF, WAITING, RESTING, ANSWERING, HEARING, THINKING }

data class VoiceState(
    val phase: Phase = Phase.OFF,
    val mic: Mic = Mic.OFF,
    val both: Boolean = false,
    val why: MicWhy? = null,
    val retryAt: Long = 0,
    val earphoneName: String? = null,
    val silenced: Boolean = false,
    val speaking: Boolean = false,
    val asking: Boolean = false,
    val turn: VoiceTurn? = null,
    val clip: String? = null,
    val note: String? = null,
)
