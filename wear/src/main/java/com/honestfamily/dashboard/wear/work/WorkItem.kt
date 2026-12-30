package com.honestfamily.dashboard.wear.work

import com.honestfamily.dashboard.wear.workout.flag
import com.honestfamily.dashboard.wear.workout.int
import com.honestfamily.dashboard.wear.workout.long
import com.honestfamily.dashboard.wear.workout.objects
import com.honestfamily.dashboard.wear.workout.text
import com.honestfamily.dashboard.wear.workout.texts
import org.json.JSONArray
import org.json.JSONObject

data class Ai(
    val state: String,
    val run: Long? = null,
    val from: Long? = null,
    val until: Long? = null,
    val open: Boolean = false,
    val summary: String? = null,
    val todo: List<String> = emptyList(),
) {
    val busy: Boolean get() = state == SENT || state == WAIT || state == WORK || state == BOOK

    val moving: Boolean get() = busy && state != BOOK

    fun toJson(): JSONObject = JSONObject()
        .put("state", state)
        .put("run", run ?: JSONObject.NULL)
        .put("from", from ?: JSONObject.NULL)
        .put("until", until ?: JSONObject.NULL)
        .put("open", open)
        .put("summary", summary ?: JSONObject.NULL)
        .put("todo", JSONArray(todo))

    companion object {
        const val SENT = "sent"
        const val WAIT = "wait"
        const val WORK = "work"
        const val BOOK = "book"
        const val ASK = "ask"
        const val DONE = "done"
        const val PART = "part"
        const val FAIL = "fail"
        const val STUCK = "stuck"

        fun of(json: JSONObject?): Ai? {
            val state = json?.text("state") ?: return null
            return Ai(
                state = state,
                run = json.long("run"),
                from = json.long("from"),
                until = json.long("until"),
                open = json.flag("open"),
                summary = json.text("summary"),
                todo = json.optJSONArray("todo").texts(),
            )
        }
    }
}

data class WorkItem(
    val id: Long,
    val title: String,
    val project: String? = null,
    val projectId: Long? = null,
    val color: String? = null,
    val date: String,
    val until: String? = null,
    val start: Int? = null,
    val end: Int? = null,
    val position: Int = 0,
    val note: String? = null,
    val rev: String? = null,
    val issue: Long? = null,
    val closed: Boolean = false,
    val ai: Ai? = null,
    val loose: Boolean = false,
) {
    val waiting: Boolean get() = id < 0

    val lastDay: String get() = until ?: date

    fun toJson(): JSONObject = JSONObject()
        .put("id", id)
        .put("title", title)
        .put("project", project ?: JSONObject.NULL)
        .put("project_id", projectId ?: JSONObject.NULL)
        .put("color", color ?: JSONObject.NULL)
        .put("date", date)
        .put("until", until ?: JSONObject.NULL)
        .put("start", start ?: JSONObject.NULL)
        .put("end", end ?: JSONObject.NULL)
        .put("position", position)
        .put("note", note ?: JSONObject.NULL)
        .put("rev", rev ?: JSONObject.NULL)
        .put("issue", issue ?: JSONObject.NULL)
        .put("closed", closed)
        .put("ai", ai?.toJson() ?: JSONObject.NULL)

    companion object {
        fun of(json: JSONObject?): WorkItem? {
            val id = json?.long("id") ?: return null
            val date = json.text("date") ?: return null
            return WorkItem(
                id = id,
                title = json.text("title") ?: "제목 없는 일정",
                project = json.text("project"),
                projectId = json.long("project_id"),
                color = json.text("color"),
                date = date,
                until = json.text("until"),
                start = json.int("start"),
                end = json.int("end"),
                position = json.int("position") ?: 0,
                note = json.text("note"),
                rev = json.text("rev"),
                issue = json.long("issue"),
                closed = json.flag("closed"),
                ai = Ai.of(json.optJSONObject("ai")),
            )
        }
    }
}

data class DoneItem(
    val id: Long,
    val title: String,
    val project: String?,
    val at: Long,
    val was: WorkItem? = null,
    val color: String? = null,
    val rev: String? = null,
) {
    fun toJson(): JSONObject = JSONObject()
        .put("id", id)
        .put("title", title)
        .put("project", project ?: JSONObject.NULL)
        .put("color", color ?: JSONObject.NULL)
        .put("at", at)
        .put("rev", rev ?: JSONObject.NULL)

    companion object {
        fun of(json: JSONObject?): DoneItem? {
            val id = json?.long("id") ?: return null
            return DoneItem(
                id = id,
                title = json.text("title") ?: "제목 없는 일정",
                project = json.text("project"),
                at = json.long("at") ?: 0,
                color = json.text("color"),
                rev = json.text("rev"),
            )
        }
    }
}

data class Project(val id: Long, val name: String)

data class WorkBoard(
    val day: String,
    val now: Long,
    val actedAt: Long,
    val items: List<WorkItem>,
    val done: List<DoneItem>,
    val projects: List<Project>,
    val others: List<WorkItem>? = null,
    val look: Int? = null,
    val rings: Int? = null,
    val fitnessMark: String? = null,
) {
    val all: List<WorkItem> get() = items + others.orEmpty()

    fun item(id: Long): WorkItem? = all.find { it.id == id }

    fun toJson(): JSONObject = JSONObject()
        .put("day", day)
        .put("now", now)
        .put("acted_at", actedAt)
        .put("look", look ?: JSONObject.NULL)
        .put("rings", rings ?: JSONObject.NULL)
        .put("fitness_mark", fitnessMark ?: JSONObject.NULL)
        .put("items", JSONArray(items.map { it.toJson() }))
        .put("others", others?.let { list -> JSONArray(list.map { it.toJson() }) } ?: JSONObject.NULL)
        .put("done", JSONArray(done.map { it.toJson() }))
        .put("projects", JSONArray(projects.map { JSONObject().put("id", it.id).put("name", it.name) }))

    companion object {
        fun of(json: JSONObject?): WorkBoard? {
            val day = json?.text("day") ?: return null
            if (json.optJSONArray("items") == null) return null
            return WorkBoard(
                day = day,
                now = json.long("now") ?: 0,
                actedAt = json.long("acted_at") ?: 0,
                items = json.optJSONArray("items").objects().mapNotNull { WorkItem.of(it) },
                done = json.optJSONArray("done").objects().mapNotNull { DoneItem.of(it) },
                projects = json.optJSONArray("projects").objects().mapNotNull { p ->
                    val id = p.long("id") ?: return@mapNotNull null
                    Project(id, p.text("name") ?: return@mapNotNull null)
                },
                others = json.optJSONArray("others")?.let { list -> list.objects().mapNotNull { WorkItem.of(it)?.copy(loose = true) } },
                look = json.int("look"),
                rings = json.int("rings"),
                fitnessMark = json.text("fitness_mark"),
            )
        }
    }
}
