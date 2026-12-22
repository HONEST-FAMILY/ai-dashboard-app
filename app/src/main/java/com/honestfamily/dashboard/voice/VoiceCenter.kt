package com.honestfamily.dashboard.voice

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import org.json.JSONObject
import java.util.concurrent.CopyOnWriteArraySet

enum class Phase { OFF, WAITING, RESTING, ANSWERING, HEARING, THINKING }

data class VoiceState(
    val phase: Phase = Phase.OFF,
    val mic: Mic = Mic.OFF,
    val earphoneName: String? = null,
    val silenced: Boolean = false,
    val speaking: Boolean = false,
    val order: VoiceOrder? = null,
    val clip: String? = null,
)

object VoiceCenter {
    private val listeners = CopyOnWriteArraySet<() -> Unit>()

    @Volatile
    var state = VoiceState()
        private set

    @Volatile
    var practising = false
        private set

    @Volatile
    var screenOpen = false

    @Volatile
    var score = 0f

    @Volatile
    var loudness = 0.0

    @Volatile
    var heardAt = 0L
        private set

    @Volatile
    var heardCount = 0
        private set

    val talking: Boolean get() = state.phase in setOf(Phase.ANSWERING, Phase.HEARING, Phase.THINKING)

    fun listen(listener: () -> Unit) {
        listeners.add(listener)
    }

    fun unlisten(listener: () -> Unit) {
        listeners.remove(listener)
    }

    @Synchronized
    fun change(next: (VoiceState) -> VoiceState) {
        val after = next(state)
        if (after == state) return
        state = after
        tell()
    }

    fun heard() {
        heardAt = System.currentTimeMillis()
        heardCount++
        tell()
    }

    fun startPractice() {
        heardCount = 0
        heardAt = 0
        practising = true
        tell()
    }

    fun stopPractice() {
        practising = false
        tell()
    }

    fun micAllowed(context: Context): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

    fun status(context: Context): JSONObject = JSONObject()
        .put("enabled", VoicePrefs.on(context) && micAllowed(context))
        .put("listening", state.phase != Phase.OFF)

    private fun tell() = listeners.forEach { it() }
}
