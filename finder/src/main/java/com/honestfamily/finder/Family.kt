package com.honestfamily.finder

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

class Person(val name: String, val number: String)

object Family {
    private const val KEY = "family"

    fun all(context: Context): List<Person> = read(Shelf.of(context).getString(KEY, null))

    fun find(context: Context, number: String?): Person? = all(context).firstOrNull { Numbers.same(it.number, number) }

    fun add(context: Context, name: String, number: String) {
        if (!Numbers.dialable(number)) return
        val person = Person(name.trim().ifEmpty { Numbers.pretty(number) }, Numbers.plain(number))
        keep(context, all(context).filterNot { Numbers.same(it.number, number) } + person)
    }

    fun remove(context: Context, number: String) = keep(context, all(context).filterNot { Numbers.same(it.number, number) })

    private fun keep(context: Context, people: List<Person>) {
        val rows = JSONArray()
        people.forEach { rows.put(JSONObject().put("name", it.name).put("number", it.number)) }
        Shelf.of(context).edit().putString(KEY, rows.toString()).apply()
    }

    private fun read(text: String?): List<Person> {
        val rows = JSONArray(text ?: return emptyList())
        return (0 until rows.length()).map { rows.getJSONObject(it) }.map { Person(it.getString("name"), it.getString("number")) }
    }
}
