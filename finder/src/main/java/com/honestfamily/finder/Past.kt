package com.honestfamily.finder

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

class Rang(val at: Long, val why: Why, val who: String)

object Past {
    private const val KEY = "past"
    private const val MOST = 20

    fun all(context: Context): List<Rang> {
        val rows = JSONArray(Shelf.of(context).getString(KEY, null) ?: return emptyList())
        return (0 until rows.length()).map { rows.getJSONObject(it) }.mapNotNull { row ->
            val why = Why.entries.firstOrNull { it.name == row.optString("why") } ?: return@mapNotNull null
            Rang(row.getLong("at"), why, row.optString("who"))
        }
    }

    fun add(context: Context, why: Why, who: String) {
        val rows = JSONArray()
        (listOf(Rang(System.currentTimeMillis(), why, who)) + all(context)).take(MOST).forEach {
            rows.put(JSONObject().put("at", it.at).put("why", it.why.name).put("who", it.who))
        }
        Shelf.of(context).edit().putString(KEY, rows.toString()).apply()
    }
}
