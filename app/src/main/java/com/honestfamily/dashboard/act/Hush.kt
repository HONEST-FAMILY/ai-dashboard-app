package com.honestfamily.dashboard.act

import android.os.SystemClock
import com.honestfamily.dashboard.voice.Phase
import com.honestfamily.dashboard.voice.VoiceCenter
import com.honestfamily.dashboard.voice.VoiceState

object Hush {
    const val LONGEST_MS = 15_000L
    private val LISTENING = setOf(Phase.HEARING, Phase.THINKING)
    private val changed: () -> Unit = { passed(VoiceCenter.state.phase) }
    private var phase = Phase.OFF
    private var since = 0L

    fun watch() {
        VoiceCenter.listen(changed)
        changed()
    }

    fun leftMs(): Long {
        val state = VoiceCenter.state
        return left(state, passed(state.phase))
    }

    fun left(state: VoiceState, passedMs: Long): Long = when {
        state.phase == Phase.ANSWERING -> LONGEST_MS
        state.phase !in LISTENING -> 0
        state.speaking -> LONGEST_MS
        state.cooking -> 0
        else -> maxOf(0, LONGEST_MS - passedMs)
    }

    @Synchronized
    private fun passed(now: Phase): Long {
        val at = SystemClock.elapsedRealtime()
        if (now != phase) {
            phase = now
            since = at
        }
        return at - since
    }
}
