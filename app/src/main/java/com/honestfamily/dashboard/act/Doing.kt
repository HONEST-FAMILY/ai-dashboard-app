package com.honestfamily.dashboard.act

import org.json.JSONArray
import org.json.JSONObject

class Act(val name: String, val json: JSONObject)

class Step(val tries: List<Act>)

class Did(val tried: Int, val result: String, val ms: Long)

class Doing(val key: String, val unlocked: Boolean, val forMs: Long, val sound: String?, val steps: List<Step>) {
    fun has(name: String): Boolean = steps.any { step -> step.tries.any { it.name == name } }

    companion object {
        private const val FOR_MS = 120_000L

        fun parse(json: JSONObject?): Doing? {
            if (json == null) return null
            val steps = json.optJSONArray("acts").objects().map { step ->
                Step(step.optJSONArray("tries").objects().filter { it.optString("act").isNotEmpty() }.map { Act(it.optString("act"), it) })
            }.filter { it.tries.isNotEmpty() }
            if (steps.isEmpty()) return null
            return Doing(
                key = json.optString("key"),
                unlocked = json.optString("when") == "unlocked",
                forMs = json.optLong("for_s").takeIf { it > 0 }?.times(1000) ?: FOR_MS,
                sound = json.optString("sound").ifEmpty { null }.takeUnless { json.isNull("sound") },
                steps = steps,
            )
        }

        internal fun JSONArray?.objects(): List<JSONObject> = (0 until (this?.length() ?: 0)).mapNotNull { this!!.optJSONObject(it) }
    }
}

interface Doer {
    fun run(turnId: Long?, doing: Doing, say: (String) -> Unit, done: (List<Did>) -> Unit)

    fun able(): Map<String, String>
}
