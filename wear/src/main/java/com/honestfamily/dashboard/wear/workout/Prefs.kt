package com.honestfamily.dashboard.wear.workout

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

data class Options(
    val sound: Boolean = true,
    val vibration: Boolean = true,
    val screenOn: Boolean = false,
    val noticeAsked: Boolean = false,
)

class Prefs(context: Context) {
    private val store = context.getSharedPreferences("hf_workout", Context.MODE_PRIVATE)
    private val state = MutableStateFlow(
        Options(
            sound = store.getBoolean("sound", true),
            vibration = store.getBoolean("vibration", true),
            screenOn = store.getBoolean("screen_on", false),
            noticeAsked = store.getBoolean("notice_asked", false),
        ),
    )

    val options: StateFlow<Options> get() = state

    fun set(next: Options) {
        state.value = next
        store.edit()
            .putBoolean("sound", next.sound)
            .putBoolean("vibration", next.vibration)
            .putBoolean("screen_on", next.screenOn)
            .putBoolean("notice_asked", next.noticeAsked)
            .apply()
    }
}
