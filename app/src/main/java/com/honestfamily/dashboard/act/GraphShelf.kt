package com.honestfamily.dashboard.act

import org.json.JSONObject
import java.io.File
import java.security.MessageDigest

class GraphShelf(private val file: File) {
    fun graph(phrases: List<List<String>>, rules: JSONObject?, around: JSONObject?): MoveGraph {
        val key = mark("$phrases $rules $around".toByteArray())
        return kept(key) ?: MoveGraph(phrases, rules, around).also { keep(key, it.saved()) }
    }

    private fun kept(key: ByteArray): MoveGraph? = try {
        val all = file.readBytes()
        val body = all.copyOfRange(MARK * 2, all.size)
        if (all.copyOf(MARK).contentEquals(key) && all.copyOfRange(MARK, MARK * 2).contentEquals(mark(body))) MoveGraph.of(body) else null
    } catch (e: Exception) {
        null
    }

    private fun keep(key: ByteArray, body: ByteArray) {
        try {
            file.parentFile?.mkdirs()
            val fresh = File.createTempFile(file.name, null, file.parentFile)
            fresh.writeBytes(key + mark(body) + body)
            if (!fresh.renameTo(file)) fresh.delete()
        } catch (e: Exception) {
            file.delete()
        }
    }

    private fun mark(bytes: ByteArray): ByteArray = MessageDigest.getInstance("SHA-256").digest(bytes)

    private companion object {
        const val MARK = 32
    }
}
