package com.honestfamily.dashboard.voice

import android.content.Context
import org.json.JSONObject

object WakeModel {
    private const val FOLDER = "voice/wake"

    fun load(context: Context): WakeWatcher {
        val meta = JSONObject(String(read(context, "meta.json"), Charsets.UTF_8))
        val engine = WakeWordEngine(read(context, meta.getString("embedding")), read(context, meta.getString("head")))
        val threshold = meta.getJSONObject("thresholds").getDouble(VoicePrefs.sensitivity(context).key).toFloat()
        val decider = WakeDecider(threshold, meta.optInt("average", 2), meta.optInt("refractory", 25))
        return WakeWatcher(Scorer(engine), decider)
    }

    fun guard(context: Context) = CheckedGuard.of(String(read(context, "check.json")), { read(context, "check.onnx") }) { VoicePrefs.sensitivity(context).key }

    private fun read(context: Context, name: String): ByteArray = context.assets.open("$FOLDER/$name").use { it.readBytes() }

    private class Scorer(private val engine: WakeWordEngine) : WakeScorer {
        override fun accept(pcm: ShortArray, length: Int, onScore: (Float) -> Unit) {
            engine.accept(pcm, length, onScore)
        }

        override fun reset() = engine.reset()

        override fun close() = engine.close()
    }
}
