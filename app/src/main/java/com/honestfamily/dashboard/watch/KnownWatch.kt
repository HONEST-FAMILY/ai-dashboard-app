package com.honestfamily.dashboard.watch

import android.content.Context
import org.json.JSONObject
import java.io.File

data class KnownWatch(
    val service: String,
    val name: String,
    val address: String,
    val port: Int,
    val version: Long = 0,
    val at: Long = 0
) {
    fun json(): String = JSONObject()
        .put("service", service)
        .put("name", name)
        .put("address", address)
        .put("port", port)
        .put("version", version)
        .put("at", at)
        .toString()

    companion object {
        private const val FILE = "watch.json"

        fun folder(context: Context): File = File(context.noBackupFilesDir, "watch").apply { mkdirs() }

        fun read(context: Context): KnownWatch? = parse(
            try {
                File(folder(context), FILE).readText()
            } catch (e: Exception) {
                null
            }
        )

        fun save(context: Context, watch: KnownWatch) {
            try {
                val file = File(folder(context), FILE)
                val fresh = File(folder(context), "$FILE.new")
                fresh.writeText(watch.json())
                if (!fresh.renameTo(file)) file.writeText(watch.json())
            } catch (e: Exception) {
            }
        }

        fun clear(context: Context) {
            File(folder(context), FILE).delete()
        }

        fun parse(text: String?): KnownWatch? = try {
            val json = JSONObject(text!!)
            KnownWatch(
                json.getString("service"),
                json.optString("name"),
                json.optString("address"),
                json.optInt("port"),
                json.optLong("version"),
                json.optLong("at")
            )
        } catch (e: Exception) {
            null
        }
    }
}
