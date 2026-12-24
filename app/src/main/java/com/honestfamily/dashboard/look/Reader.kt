package com.honestfamily.dashboard.look

import android.content.ContentResolver
import android.content.Context
import android.database.Cursor
import android.net.Uri
import android.os.CancellationSignal
import android.os.SystemClock

class Where {
    private val parts = ArrayList<String>()
    private val values = ArrayList<String>()

    val text: String? get() = parts.joinToString(" AND ").ifEmpty { null }
    val args: Array<String>? get() = if (values.isEmpty()) null else values.toTypedArray()

    fun and(part: String, vararg args: Any): Where = apply {
        parts.add(part)
        args.forEach { values.add(it.toString()) }
    }

    fun among(column: String, numbers: Collection<Number>): Where = and("$column IN (${numbers.joinToString(",")})")

    fun span(column: String, from: Long, to: Long): Where = apply {
        if (from > 0) and("$column >= ?", from)
        if (to < Long.MAX_VALUE) and("$column <= ?", to)
    }

    fun spans(column: String, spans: List<LongRange>): Where =
        if (spans.isEmpty()) this else and(spans.joinToString(" OR ", "(", ")") { "($column >= ${it.first} AND $column <= ${it.last})" })

    fun like(columns: List<String>, patterns: Collection<String>): Where = apply {
        if (patterns.isEmpty()) return@apply
        val both = columns.flatMap { column -> patterns.map { column to it } }
        parts.add(both.joinToString(" OR ", "(", ")") { "${it.first} LIKE ?" })
        both.forEach { values.add(it.second) }
    }
}

class Reader(context: Context, private val signal: CancellationSignal, private val until: Long) {
    private val resolver: ContentResolver = context.contentResolver

    private val lost = HashSet<String>()

    var trouble: String? = null
        private set

    val late: Boolean get() = signal.isCanceled || SystemClock.elapsedRealtime() >= until

    fun missed(authority: String): Boolean = late || authority in lost

    val left: Long get() = until - SystemClock.elapsedRealtime()

    fun rows(uri: Uri, columns: List<String>, where: Where = Where(), order: String? = null, each: (Cursor) -> Boolean): Boolean =
        open(uri, columns.toTypedArray(), where, order) { cursor ->
            while (!late && cursor.moveToNext()) if (!each(cursor)) break
            true
        } ?: false

    fun count(uri: Uri, column: String, where: Where): Pair<Int, Long?>? =
        open(uri, arrayOf(column), where, "$column DESC") { cursor ->
            cursor.count to (if (cursor.moveToFirst()) cursor.getLong(0) else null)
        }

    fun columns(uri: Uri): List<String> =
        open(uri, null, Where().and("_id < 0"), null) { it.columnNames.toList() } ?: emptyList()

    private fun <T> open(uri: Uri, columns: Array<String>?, where: Where, order: String?, take: (Cursor) -> T): T? = try {
        val cursor = resolver.query(uri, columns, where.text, where.args, order, signal)
        if (cursor == null) lose(uri, "nothing")
        cursor?.use(take)
    } catch (e: Exception) {
        lose(uri, e.javaClass.simpleName)
        null
    }

    private fun lose(uri: Uri, why: String) {
        trouble = why
        uri.authority?.let { lost.add(it) }
    }

    fun bytes(uri: Uri): ByteArray? = try {
        resolver.openInputStream(uri)?.use { it.readBytes() }
    } catch (e: Exception) {
        null
    }

    fun size(uri: Uri): Long = try {
        resolver.openAssetFileDescriptor(uri, "r")?.use { file ->
            file.length.takeIf { it >= 0 } ?: file.parcelFileDescriptor.statSize.coerceAtLeast(0)
        } ?: 0L
    } catch (e: Exception) {
        0L
    }
}
