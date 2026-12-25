package com.honestfamily.dashboard.voice

enum class Phase { OFF, WAITING, RESTING, ANSWERING, HEARING, THINKING }

class Learning(val step: Step, val line: Int = 0, val note: Lesson.Note = Lesson.Note.NONE) {
    enum class Step { OPENING, READING, MEASURING, DONE, STOPPED }

    val going: Boolean get() = step < Step.DONE
}

data class VoiceState(
    val phase: Phase = Phase.OFF,
    val mic: Mic = Mic.OFF,
    val both: Boolean = false,
    val why: MicWhy? = null,
    val retryAt: Long = 0,
    val earphoneName: String? = null,
    val silenced: Boolean = false,
    val blocked: Boolean = false,
    val mute: Boolean = false,
    val speaking: Boolean = false,
    val asking: Boolean = false,
    val pressing: Boolean = false,
    val turn: VoiceTurn? = null,
    val clip: String? = null,
    val note: String? = null,
    val limit: Limit? = null,
    val gone: Boolean = false,
    val cooking: Boolean = false,
    val did: String? = null,
) {
    fun over(): VoiceState = VoiceState(turn = turn, clip = clip, note = note, limit = limit, gone = gone, did = did)
}
