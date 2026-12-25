package com.honestfamily.dashboard.act

object Mend {
    private val GOING = setOf("next", "previous", "play", "restart")
    private val STOPPING = setOf("pause", "stop")

    fun press(pressed: String, before: Boolean, sounding: Boolean): String? = when (pressed) {
        in GOING -> "play".takeIf { !sounding && (before || pressed == "play") }
        in STOPPING -> "pause".takeIf { sounding }
        else -> null
    }
}
