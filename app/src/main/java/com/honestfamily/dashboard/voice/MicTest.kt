package com.honestfamily.dashboard.voice

enum class MicTest(val key: String) {
    LINKING("linking"),
    SPEAK("speak"),
    SPEAK_PHONE("speak_phone"),
    GOOD("good"),
    WEAK("weak"),
    NO_LINK("no_link"),
    NO_SOUND("no_sound"),
    NOTHING_SAID("nothing_said");

    val running: Boolean get() = this <= SPEAK_PHONE

    companion object {
        const val SPEAK_MS = 6_000L
        private const val SAID_MS = 1_200L
        private const val ENOUGH = 0.4

        fun failed(why: MicWhy?): MicTest = when (why) {
            MicWhy.NO_SOUND, MicWhy.STALLED, MicWhy.WRONG_MIC, MicWhy.WEAK_SOUND, MicWhy.NO_START -> NO_SOUND
            else -> NO_LINK
        }

        fun of(earphoneMs: Long, phoneMs: Long): MicTest = when {
            earphoneMs >= SAID_MS && earphoneMs >= phoneMs * ENOUGH -> GOOD
            phoneMs >= SAID_MS -> WEAK
            else -> NOTHING_SAID
        }
    }
}
