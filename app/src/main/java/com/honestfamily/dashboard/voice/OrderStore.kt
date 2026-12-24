package com.honestfamily.dashboard.voice

import android.content.Context
import android.os.SystemClock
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
    @Volatile var voice: OwnVoice? = null,
    val locked: Boolean? = null,
)

object OrderStore {
    private const val FOLDER = "voice-orders"
    private const val CHECK_MS = 200L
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
            .put("locked", stored.locked)
        stored.voice?.let { note.put("own_match", it.match.toDouble()).put("match_ms", it.ms).put("mic", it.mic.key) }
        noteFile(context, stored.clientId).writeText(note.toString())
    }

    fun measured(context: Context, stored: StoredOrder, voice: OwnVoice?) {
        stored.voice = voice ?: return
        if (noteFile(context, stored.clientId).exists()) keep(context, stored)
    }

    fun begin(clientId: String): Boolean = sending.add(clientId)

    fun end(clientId: String) = sending.remove(clientId)

    fun settle(limitMs: Long, stopped: () -> Boolean) {
        val until = SystemClock.elapsedRealtime() + limitMs
        while (sending.isNotEmpty() && !stopped() && SystemClock.elapsedRealtime() < until) SystemClock.sleep(CHECK_MS)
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
                    StoredOrder(
                        id,
                        note.optString("talk_id").ifEmpty { id },
                        sound,
                        note.getString("spoken_at"),
                        note.getString("trigger"),
                        note.optBoolean("cut"),
                        voiceOf(note),
                        if (note.has("locked")) note.optBoolean("locked") else null,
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

    private fun voiceOf(note: JSONObject): OwnVoice? {
        val mic = Mic.entries.firstOrNull { it.key == note.optString("mic") } ?: return null
        return OwnVoice(note.getDouble("own_match").toFloat(), note.getLong("match_ms"), mic)
    }

    private fun noteFile(context: Context, clientId: String): File = File(folder(context), "$clientId.json")

    private fun folder(context: Context): File = File(context.noBackupFilesDir, FOLDER).apply { mkdirs() }
}
