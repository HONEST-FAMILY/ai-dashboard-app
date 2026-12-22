package com.honestfamily.dashboard.voice

import android.content.Context
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class StoredOrder(val clientId: String, val sound: File, val spokenAt: String, val trigger: String, val cut: Boolean)

object OrderStore {
    private const val FOLDER = "voice-orders"

    fun soundFile(context: Context, clientId: String): File = File(folder(context), "$clientId.aac")

    fun keep(context: Context, clientId: String, spokenAt: Long, trigger: String, cut: Boolean) {
        val text = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ssXXX", Locale.US).format(Date(spokenAt))
        val note = JSONObject().put("client_id", clientId).put("spoken_at", text).put("trigger", trigger).put("cut", cut)
        noteFile(context, clientId).writeText(note.toString())
    }

    fun waiting(context: Context): List<StoredOrder> = folder(context).listFiles().orEmpty()
        .filter { it.name.endsWith(".json") }
        .sortedBy { it.lastModified() }
        .mapNotNull { file ->
            try {
                val note = JSONObject(file.readText())
                val id = note.getString("client_id")
                val sound = soundFile(context, id)
                if (sound.length() > 0) {
                    StoredOrder(id, sound, note.getString("spoken_at"), note.getString("trigger"), note.optBoolean("cut"))
                } else {
                    null
                }
            } catch (e: Exception) {
                null
            }
        }

    fun remove(context: Context, clientId: String) {
        noteFile(context, clientId).delete()
        soundFile(context, clientId).delete()
    }

    fun clean(context: Context) {
        folder(context).listFiles().orEmpty()
            .filter { it.name.endsWith(".aac") && !noteFile(context, it.name.removeSuffix(".aac")).exists() }
            .forEach { it.delete() }
    }

    private fun noteFile(context: Context, clientId: String): File = File(folder(context), "$clientId.json")

    private fun folder(context: Context): File = File(context.noBackupFilesDir, FOLDER).apply { mkdirs() }
}
