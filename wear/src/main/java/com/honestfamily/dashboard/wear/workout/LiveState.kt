package com.honestfamily.dashboard.wear.workout

import org.json.JSONObject

data class Check(val on: Boolean, val at: Long)

data class Weight(val v: Double, val at: Long)

data class Extra(
    val title: String,
    val sets: Int,
    val restSec: Int,
    val workSec: Int,
    val off: Boolean,
    val at: Long,
)

data class Note(val v: String, val at: Long)

data class LiveState(
    val checks: Map<String, Check> = emptyMap(),
    val weights: Map<String, Weight> = emptyMap(),
    val extra: Map<String, Extra> = emptyMap(),
    val rating: Note? = null,
    val comment: Note? = null,
) {
    val empty: Boolean
        get() = checks.isEmpty() && weights.isEmpty() && extra.isEmpty() && rating == null && comment == null

    fun isOn(key: String): Boolean = checks[key]?.on == true

    fun toJson(): JSONObject {
        val json = JSONObject()
        if (checks.isNotEmpty()) {
            json.put("checks", JSONObject().also { all ->
                checks.forEach { (key, c) -> all.put(key, JSONObject().put("on", c.on).put("at", c.at)) }
            })
        }
        if (weights.isNotEmpty()) {
            json.put("weights", JSONObject().also { all ->
                weights.forEach { (key, w) -> all.put(key, JSONObject().put("v", plainNumber(w.v)).put("at", w.at)) }
            })
        }
        if (extra.isNotEmpty()) {
            json.put("extra", JSONObject().also { all ->
                extra.forEach { (key, e) ->
                    all.put(
                        key,
                        JSONObject()
                            .put("title", e.title)
                            .put("sets", e.sets)
                            .put("rest_sec", e.restSec)
                            .put("work_sec", if (e.workSec > 0) e.workSec else JSONObject.NULL)
                            .put("off", e.off)
                            .put("at", e.at),
                    )
                }
            })
        }
        rating?.let { json.put("rating", JSONObject().put("v", it.v).put("at", it.at)) }
        comment?.let { json.put("comment", JSONObject().put("v", it.v).put("at", it.at)) }
        return json
    }

    companion object {
        fun of(json: JSONObject?): LiveState {
            if (json == null) return LiveState()
            return LiveState(
                checks = each(json, "checks") { Check(it.flag("on"), it.long("at") ?: 0) },
                weights = each(json, "weights") { w -> w.number("v")?.let { Weight(it, w.long("at") ?: 0) } },
                extra = each(json, "extra") { e ->
                    e.text("title")?.let {
                        Extra(
                            title = it,
                            sets = (e.int("sets") ?: 1).coerceIn(1, 20),
                            restSec = (e.int("rest_sec") ?: 0).coerceAtLeast(0),
                            workSec = (e.int("work_sec") ?: 0).coerceAtLeast(0),
                            off = e.flag("off"),
                            at = e.long("at") ?: 0,
                        )
                    }
                },
                rating = note(json, "rating"),
                comment = note(json, "comment"),
            )
        }

        private fun note(json: JSONObject, key: String): Note? =
            json.optJSONObject(key)?.let { o -> Note(o.text("v") ?: "", o.long("at") ?: 0) }

        private fun <T : Any> each(json: JSONObject, key: String, read: (JSONObject) -> T?): Map<String, T> {
            val group = json.optJSONObject(key) ?: return emptyMap()
            val out = LinkedHashMap<String, T>()
            for (name in group.keys()) {
                val value = group.optJSONObject(name)?.let(read) ?: continue
                out[name] = value
            }
            return out
        }
    }
}

internal fun plainNumber(value: Double): Number = if (value % 1.0 == 0.0) value.toLong() else value

fun mergeLive(server: LiveState, mine: LiveState): LiveState = LiveState(
    checks = newest(server.checks, mine.checks) { it.at },
    weights = newest(server.weights, mine.weights) { it.at },
    extra = newest(server.extra, mine.extra) { it.at },
    rating = newer(server.rating, mine.rating),
    comment = newer(server.comment, mine.comment),
)

private fun newer(server: Note?, mine: Note?): Note? = when {
    mine == null -> server
    server == null -> mine
    mine.at > server.at -> mine
    else -> server
}

private fun <T> newest(server: Map<String, T>, mine: Map<String, T>, at: (T) -> Long): Map<String, T> {
    if (mine.isEmpty()) return server
    val out = LinkedHashMap(server)
    for ((key, value) in mine) {
        val current = out[key]
        if (current == null || at(value) > at(current)) out[key] = value
    }
    return out
}
