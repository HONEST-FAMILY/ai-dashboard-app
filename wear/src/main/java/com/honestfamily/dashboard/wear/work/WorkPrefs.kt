package com.honestfamily.dashboard.wear.work

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

data class WorkOptions(val notice: Boolean = true, val asked: Boolean = false)

class WorkPrefs(context: Context) {
    private val store = context.getSharedPreferences("hf_work", Context.MODE_PRIVATE)
    private val state = MutableStateFlow(WorkOptions(store.getBoolean("notice", true), store.getBoolean("asked", false)))

    val options: StateFlow<WorkOptions> get() = state

    fun set(next: WorkOptions) {
        state.value = next
        store.edit().putBoolean("notice", next.notice).putBoolean("asked", next.asked).apply()
    }
}
