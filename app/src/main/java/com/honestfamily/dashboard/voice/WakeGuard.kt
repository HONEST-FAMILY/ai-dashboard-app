package com.honestfamily.dashboard.voice

enum class Outlet(val key: String) { NONE("none"), SPEAKER("speaker"), EARPHONE("earphone") }

data class Playing(val kind: String? = null, val outlet: Outlet = Outlet.NONE, val volume: Int = 0) {
    val aloud: Boolean get() = kind != null && outlet == Outlet.SPEAKER
}

enum class SkipWhy(val key: String) { PLAYING_MATCH("playing_match"), STRICT("strict"), VOICE("voice"), CALM_DOWN("calm_down") }

class WakeCall(
    val mic: Mic,
    val sound: ShortArray,
    val score: Float,
    val strict: Boolean,
    val calm: Boolean,
    val againMs: Long?,
    val playing: Playing,
    val owner: Profile?,
    val turn: Int,
    val print: (ShortArray) -> FloatArray?,
)

class WakeVerdict(val why: SkipWhy? = null, val voice: Float? = null, val check: Float? = null, val sure: Boolean? = null) {
    val pass: Boolean get() = why == null
}

interface WakeGuard {
    val again: Int
    fun strict(playing: Playing, calm: Boolean): Boolean
    fun judge(call: WakeCall): WakeVerdict
    fun close() = Unit
}

object OpenGuard : WakeGuard {
    override val again = 0

    override fun strict(playing: Playing, calm: Boolean): Boolean = calm

    override fun judge(call: WakeCall): WakeVerdict = WakeVerdict()
}
