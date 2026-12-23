package com.honestfamily.dashboard.voice

import android.content.Context
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

class StoredOrder(
    val clientId: String,
    val talkId: String,
    val sound: File,
    val spokenAt: String,
    val trigger: String,
    val cut: Boolean,
)

object OrderStore {
    private const val FOLDER = "voice-orders"
    private val sending = ConcurrentHashMap.newKeySet<String>()

    fun soundFile(context: Context, clientId: String): File = File(folder(context), "$clientId.aac")

    fun time(at: Long): String = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ssXXX", Locale.US).format(Date(at))

    fun keep(context: Context, stored: StoredOrder) {
        val note = JSONObject()
            .put("client_id", stored.clientId)
            .put("talk_id", stored.talkId)
            .put("spoken_at", stored.spokenAt)
            .put("trigger", stored.trigger)
            .put("cut", stored.cut)
        noteFile(context, stored.clientId).writeText(note.toString())
    }

    fun begin(clientId: String): Boolean = sending.add(clientId)

    fun end(clientId: String) = sending.remove(clientId)

    fun waiting(context: Context): List<StoredOrder> = folder(context).listFiles().orEmpty()
        .filter { it.name.endsWith(".json") }
        .sortedBy { it.lastModified() }
        .mapNotNull { file ->
            try {
                val note = JSONObject(file.readText())
                val id = note.getString("client_id")
                val sound = soundFile(context, id)
                if (sound.length() > 0) {
                    StoredOrder(
                        id,
                        note.optString("talk_id").ifEmpty { id },
                        sound,
                        note.getString("spoken_at"),
                        note.getString("trigger"),
                        note.optBoolean("cut"),
                    )
                } else {
                    null
                }
            } catch (e: Exception) {
                null
            }
        }
        .filter { it.clientId !in sending }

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
