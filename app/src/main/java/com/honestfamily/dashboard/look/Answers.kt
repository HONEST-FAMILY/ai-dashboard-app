package com.honestfamily.dashboard.look

import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.round

object Answers {
    const val OK = "ok"
    const val NONE = "none"
    const val DENIED = "denied"
    const val FAILED = "failed"

    fun of(
        ask: Ask,
        status: String,
        people: List<Person> = emptyList(),
        rows: List<JSONObject> = emptyList(),
        seen: Pair<Int, Long?>? = null,
        why: String? = null,
    ): JSONObject = JSONObject()
        .put("id", ask.id)
        .put("status", status)
        .put("people", JSONArray(people.map { person(it) }))
        .put("rows", JSONArray(rows))
        .put("seen", seen?.let { JSONObject().put("count", it.first).put("newest", it.second ?: JSONObject.NULL) } ?: JSONObject.NULL)
        .put("why", why ?: JSONObject.NULL)

    fun letter(one: Letter, name: String?, org: String?, person: Person?, by: String?, called: Long? = null): JSONObject {
        val row = JSONObject()
            .put("ref", one.ref)
            .put("kind", one.kind)
            .put("way", if (one.out) Ask.OUT else Ask.IN)
            .put("at", one.at)
            .put("phone", one.phone.ifEmpty { null } ?: JSONObject.NULL)
            .put("name", person?.name ?: name ?: JSONObject.NULL)
            .put("org", org ?: JSONObject.NULL)
            .put("person", person?.id ?: JSONObject.NULL)
            .put("text", one.text)
            .put("cut", one.cut)
            .put("pictures", JSONArray(one.pictures.map { JSONObject().put("ref", it.ref).put("mime", it.mime).put("size", it.size) }))
            .put("others", one.others)
        if (one.hidden) row.put("hidden", true)
        if (called != null) row.put("called", called)
        if (by != null) row.put("by", by)
        return row
    }

    fun call(one: Call, name: String?, org: String?, person: Person?, tape: Tape?, by: String? = null): JSONObject {
        val row = JSONObject()
            .put("ref", "call:${one.id}")
            .put("way", one.way)
            .put("at", one.at)
            .put("sec", one.sec)
            .put("phone", one.phone.ifEmpty { null } ?: JSONObject.NULL)
            .put("name", person?.name ?: name ?: JSONObject.NULL)
            .put("org", org ?: JSONObject.NULL)
            .put("person", person?.id ?: JSONObject.NULL)
            .put("recording", tape?.let { JSONObject().put("ref", "rec:${it.id}").put("sec", it.sec).put("size", it.size) } ?: JSONObject.NULL)
        if (by != null) row.put("by", by)
        return row
    }

    fun tape(one: Tape, call: Call?, name: String?, org: String?, person: Person?): JSONObject = JSONObject()
        .put("ref", "rec:${one.id}")
        .put("at", call?.at ?: one.at)
        .put("sec", one.sec)
        .put("size", one.size)
        .put("file", one.file)
        .put("phone", call?.phone?.ifEmpty { null } ?: one.phone ?: JSONObject.NULL)
        .put("name", person?.name ?: name ?: one.name ?: JSONObject.NULL)
        .put("org", org ?: JSONObject.NULL)
        .put("person", person?.id ?: JSONObject.NULL)
        .put("way", call?.way ?: JSONObject.NULL)

    fun photo(one: Photo): JSONObject = JSONObject()
        .put("ref", "img:${one.id}")
        .put("at", one.at)
        .put("name", one.name)
        .put("folder", one.folder)
        .put("album", one.album)
        .put("w", one.wide)
        .put("h", one.high)
        .put("size", one.size)

    fun paper(one: Paper): JSONObject = JSONObject()
        .put("ref", "file:${one.id}")
        .put("at", one.at)
        .put("name", one.name)
        .put("folder", one.folder)
        .put("size", one.size)
        .put("mime", one.mime)

    fun opened(ask: Ask, file: LookFile): JSONObject = JSONObject()
        .put("id", ask.id)
        .put("status", OK)
        .put("ref", ask.ref)
        .put("name", file.name)
        .put("mime", file.mime)
        .put("size", file.size)

    private fun person(one: Person): JSONObject = JSONObject()
        .put("id", one.id)
        .put("name", one.name)
        .put("org", one.company ?: JSONObject.NULL)
        .put("phones", JSONArray(one.phones))
        .put("score", round(one.score * 100) / 100)
        .put("by", one.by)
        .put("last", one.last ?: JSONObject.NULL)
}
