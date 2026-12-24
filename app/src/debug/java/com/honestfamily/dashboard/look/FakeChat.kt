package com.honestfamily.dashboard.look

import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.net.Uri

class FakeChat : ContentProvider() {
    override fun onCreate(): Boolean = true

    override fun query(uri: Uri, projection: Array<String>?, selection: String?, args: Array<String>?, sort: String?): Cursor? = when (mode) {
        "none" -> null
        "closed" -> throw SecurityException("closed")
        "strange" -> throw IllegalArgumentException("Unknown URL")
        else -> db.query(uri.lastPathSegment!!, projection, selection, args, null, null, sort)
    }

    override fun getType(uri: Uri): String? = null

    override fun insert(uri: Uri, values: ContentValues?): Uri? = null

    override fun delete(uri: Uri, selection: String?, args: Array<String>?): Int = 0

    override fun update(uri: Uri, values: ContentValues?, selection: String?, args: Array<String>?): Int = 0

    companion object {
        @Volatile
        var mode = "none"
        val db: SQLiteDatabase by lazy {
            SQLiteDatabase.create(null).apply {
                execSQL("CREATE TABLE chat (_id INTEGER PRIMARY KEY, thread_id INTEGER, address TEXT, body TEXT, date INTEGER, type INTEGER, read INTEGER, status INTEGER, remote_uri TEXT, service_type INTEGER, imdn_message_id TEXT, content_type TEXT, sim_slot INTEGER)")
                execSQL("CREATE TABLE ft (_id INTEGER PRIMARY KEY, thread_id INTEGER, address TEXT, date INTEGER, type INTEGER, file_path TEXT, file_name TEXT, file_size INTEGER, content_type TEXT)")
            }
        }
    }
}
