package com.honestfamily.dashboard.voice

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import org.json.JSONObject
import java.util.concurrent.CopyOnWriteArraySet

object VoiceCenter {
    private const val KEPT_TURNS = 12
    private val listeners = CopyOnWriteArraySet<() -> Unit>()
    private val turns = object : LinkedHashMap<Long, VoiceTurn>() {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Long, VoiceTurn>?): Boolean = size > KEPT_TURNS
    }

    @Volatile
    var state = VoiceState()
        private set

    @Volatile
    var practising = false
        private set

    @Volatile
    var testing: MicTest? = null
        private set

    @Volatile
    var learning: Learning? = null
        private set

    @Volatile
    var screenOpen = false

    @Volatile
    var cardOpen = false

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

    fun test(next: MicTest?) {
        testing = next
        tell()
    }

    fun learn(next: Learning?) {
        synchronized(this) { learning = next }
        tell()
    }

    fun learnMore(next: Learning) {
        synchronized(this) {
            if (learning?.going != true) return
            learning = next
        }
        tell()
    }

    fun remember(turn: VoiceTurn) {
        synchronized(turns) {
            turns.remove(turn.id)
            turns[turn.id] = turn
        }
    }

    fun turn(id: Long): VoiceTurn? = synchronized(turns) { turns[id] }

    fun personal(order: Long): Boolean = synchronized(turns) { turns.values.any { it.personal && it.order?.id == order } }

    fun settled(turn: VoiceTurn) {
        remember(turn)
        change { now -> if (now.turn?.change != null && now.turn.change.id == turn.change?.id) now.copy(turn = turn) else now }
    }

    fun micAllowed(context: Context): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

    fun status(context: Context): JSONObject = JSONObject()
        .put("enabled", VoicePrefs.on(context) && micAllowed(context))
        .put("listening", state.phase != Phase.OFF)
        .put("mic", if (state.both) "both" else state.mic.key)
        .put("why", state.why?.key ?: JSONObject.NULL)

    private fun tell() = listeners.forEach { it() }
}
