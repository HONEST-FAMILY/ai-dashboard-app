package com.honestfamily.dashboard.voice

enum class Mic { OFF, PHONE, EARPHONE }

data class Surroundings(
    val inCall: Boolean,
    val earphone: Boolean,
    val screenOn: Boolean,
    val otherRecording: Boolean,
    val mediaAt: Long,
    val workoutAt: Long,
    val earphoneFailedAt: Long,
)

object MicRule {
    const val MEDIA_QUIET_MS = 8_000L
    const val WORKOUT_QUIET_MS = 10 * 60_000L
    const val RETRY_MS = 3 * 60_000L

    fun forWaiting(around: Surroundings, now: Long): Mic = when {
        around.inCall -> Mic.OFF
        !around.earphone || around.screenOn || around.otherRecording -> Mic.PHONE
        now - around.mediaAt < MEDIA_QUIET_MS -> Mic.PHONE
        now - around.workoutAt < WORKOUT_QUIET_MS -> Mic.PHONE
        now - around.earphoneFailedAt < RETRY_MS -> Mic.PHONE
        else -> Mic.EARPHONE
    }

    fun forTalking(around: Surroundings, now: Long): Mic = when {
        around.inCall -> Mic.OFF
        !around.earphone || around.screenOn || around.otherRecording -> Mic.PHONE
        now - around.earphoneFailedAt < RETRY_MS -> Mic.PHONE
        else -> Mic.EARPHONE
    }

    fun checkAgainIn(around: Surroundings, now: Long): Long? {
        if (around.inCall || !around.earphone || around.screenOn || around.otherRecording) return null
        return listOf(
            around.mediaAt + MEDIA_QUIET_MS,
            around.workoutAt + WORKOUT_QUIET_MS,
            around.earphoneFailedAt + RETRY_MS,
        ).filter { it > now }.maxOrNull()?.let { it - now }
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
