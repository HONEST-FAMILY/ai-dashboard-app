package com.honestfamily.finder

import android.content.Context
import android.provider.CallLog

class Logged(val number: String, val at: Long, val kind: Int, private val seconds: Long = 0L) {
    val missed: Boolean get() = kind == CallLog.Calls.MISSED_TYPE
    val refused: Boolean get() = kind == CallLog.Calls.REJECTED_TYPE
    val telling: Boolean get() = missed || refused || seconds > 0
}

object CallBook {
    private val COLUMNS = arrayOf(CallLog.Calls.NUMBER, CallLog.Calls.DATE, CallLog.Calls.TYPE, CallLog.Calls.DURATION)

    fun since(context: Context, at: Long): List<Logged> = try {
        context.contentResolver.query(
            CallLog.Calls.CONTENT_URI,
            COLUMNS,
            "${CallLog.Calls.DATE} >= ?",
            arrayOf(at.toString()),
            "${CallLog.Calls.DATE} ASC",
        )?.use { rows ->
            generateSequence { if (rows.moveToNext()) Logged(rows.getString(0).orEmpty(), rows.getLong(1), rows.getInt(2), rows.getLong(3)) else null }
                .filter { it.telling }
                .toList()
        }.orEmpty()
    } catch (e: Exception) {
        emptyList()
    }
}
