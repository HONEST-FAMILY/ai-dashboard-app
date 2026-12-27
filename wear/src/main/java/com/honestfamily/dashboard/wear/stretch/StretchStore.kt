package com.honestfamily.dashboard.wear.stretch

import android.content.Context
import com.honestfamily.dashboard.wear.workout.parseObject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

data class StretchOptions(val sound: Boolean = true, val vibration: Boolean = true)

class StretchStore(context: Context) {
    private val store = context.getSharedPreferences("hf_stretch", Context.MODE_PRIVATE)
    private val state = MutableStateFlow(StretchOptions(store.getBoolean("sound", true), store.getBoolean("vibration", true)))

    val options: StateFlow<StretchOptions> get() = state

    var run: StretchRun?
        get() = StretchRun.of(parseObject(store.getString("run", null)))
        set(value) = store.edit().putString("run", value?.toJson()?.toString()).apply()

    fun set(next: StretchOptions) {
        state.value = next
        store.edit().putBoolean("sound", next.sound).putBoolean("vibration", next.vibration).apply()
    }
}
