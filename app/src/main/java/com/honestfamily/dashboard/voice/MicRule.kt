package com.honestfamily.dashboard.voice

enum class Mic(val key: String) { OFF("off"), PHONE("phone"), EARPHONE("earphone") }

enum class MicWhy(val key: String) {
    CALL("call"),
    SCREEN("screen"),
    OTHER_APP("other_app"),
    MEDIA("media"),
    WORKOUT("workout"),
    REFUSED("refused"),
    NO_LINK("no_link"),
    MODE("mode"),
    NO_START("no_start"),
    WRONG_MIC("wrong_mic"),
    NO_SOUND("no_sound"),
    STALLED("stalled"),
    WEAK_SOUND("weak_sound"),
    LOST("lost");

    val failure: Boolean get() = this >= REFUSED
}

data class MicWish(val mic: Mic, val why: MicWhy? = null)

data class Surroundings(
    val inCall: Boolean,
    val earphone: Boolean,
    val screenOn: Boolean,
    val otherRecording: Boolean,
    val mediaAt: Long,
    val workoutAt: Long,
    val earphoneName: String? = null,
)

object MicRule {
    const val MEDIA_QUIET_MS = 8_000L
    const val WORKOUT_QUIET_MS = 10 * 60_000L

    fun forWaiting(around: Surroundings, now: Long): MicWish {
        val talking = forTalking(around)
        return when {
            talking.mic != Mic.EARPHONE -> talking
            now - around.mediaAt < MEDIA_QUIET_MS -> MicWish(Mic.PHONE, MicWhy.MEDIA)
            now - around.workoutAt < WORKOUT_QUIET_MS -> MicWish(Mic.PHONE, MicWhy.WORKOUT)
            else -> talking
        }
    }

    fun forTalking(around: Surroundings): MicWish = when {
        around.inCall -> MicWish(Mic.OFF, MicWhy.CALL)
        !around.earphone -> MicWish(Mic.PHONE)
        around.screenOn -> MicWish(Mic.PHONE, MicWhy.SCREEN)
        around.otherRecording -> MicWish(Mic.PHONE, MicWhy.OTHER_APP)
        else -> MicWish(Mic.EARPHONE)
    }

    fun checkAgainIn(around: Surroundings, now: Long): Long? {
        if (forTalking(around).mic != Mic.EARPHONE) return null
        return listOf(around.mediaAt + MEDIA_QUIET_MS, around.workoutAt + WORKOUT_QUIET_MS)
            .filter { it > now }
            .maxOrNull()
            ?.let { it - now }
    }

    fun isEarphone(name: String): Boolean {
        val lower = name.lowercase()
        return EARPHONES.any { it in lower }
    }

    private val EARPHONES = listOf(
        "buds", "버즈", "airpods", "에어팟", "이어폰", "헤드폰", "헤드셋", "earphone", "earbud", "headphone", "headset",
        "wf-", "wh-", "linkbuds", "beats", "bose", "jabra", "shokz", "openrun", "openfit", "qcy", "soundcore",
        "liberty", "sennheiser", "momentum", "freebuds", "earfun", "nothing ear", "plantronics", "voyager",
    )
}
