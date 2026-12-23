package com.honestfamily.dashboard.voice

import org.json.JSONObject
import java.io.File

class LogBook(private val file: File, private val most: Int = 600) {
    private var count = -1

    @Synchronized
    fun add(key: String, at: Long, event: String, detail: Map<String, Any?>) {
        val short = JSONObject()
        detail.forEach { (name, value) ->
            when (value) {
                null -> Unit
                is String -> short.put(name, value.take(TEXT_MAX))
                is Number, is Boolean -> short.put(name, value)
            }
        }
        val row = JSONObject().put("key", key).put("at", at).put("event", event.take(EVENT_MAX)).put("detail", short)
        file.parentFile?.mkdirs()
        file.appendText("$row\n")
        count = if (count < 0) lines().size else count + 1
        if (count > most + SPARE) write(lines().takeLast(most))
    }

    @Synchronized
    fun oldest(limit: Int): List<JSONObject> = rows().take(limit)

    @Synchronized
    fun drop(keys: Set<String>) = write(lines().filter { read(it)?.optString("key") !in keys && read(it) != null })

    @Synchronized
    fun size(): Int = rows().size

    private fun rows(): List<JSONObject> = lines().mapNotNull { read(it) }

    private fun read(line: String): JSONObject? = try {
        JSONObject(line)
    } catch (e: Exception) {
        null
    }

    private fun lines(): List<String> = if (file.exists()) file.readLines().filter { it.isNotBlank() } else emptyList()

    private fun write(lines: List<String>) {
        val fresh = File(file.path + ".new")
        fresh.writeText(lines.joinToString("") { "$it\n" })
        if (!fresh.renameTo(file)) {
            file.delete()
            fresh.renameTo(file)
        }
        count = lines.size
    }

    companion object {
        const val TEXT_MAX = 60
        const val EVENT_MAX = 20
        private const val SPARE = 100
    }
}
