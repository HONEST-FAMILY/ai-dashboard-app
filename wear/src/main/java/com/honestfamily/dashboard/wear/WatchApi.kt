package com.honestfamily.dashboard.wear

import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

object WatchApi {
    const val BASE_API = BuildConfig.API_BASE

    class Result(val code: Int, val body: String?)

    class Reply(val code: Int, val data: JSONObject?, val message: String?) {
        val ok: Boolean get() = code in 200..299 && data != null
        val offline: Boolean get() = code == -1
    }

    fun request(path: String, token: String): Result {
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL(BASE_API + path).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 10000
                readTimeout = 10000
                setRequestProperty("Authorization", "Bearer $token")
                setRequestProperty("Accept", "application/json")
            }
            val code = conn.responseCode
            val body = if (code == 200) conn.inputStream.bufferedReader().use { it.readText() } else null
            Result(code, body)
        } catch (e: Exception) {
            Result(-1, null)
        } finally {
            conn?.disconnect()
        }
    }

    fun public(method: String, path: String): Result {
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL(BASE_API + path).openConnection() as HttpURLConnection).apply {
                requestMethod = method
                connectTimeout = 10000
                readTimeout = 10000
                setRequestProperty("Accept", "application/json")
                if (method == "POST") {
                    doOutput = true
                    setRequestProperty("Content-Type", "application/json")
                }
            }
            if (method == "POST") conn.outputStream.use { it.write("{}".toByteArray(Charsets.UTF_8)) }
            val code = conn.responseCode
            val body = if (code == 200) conn.inputStream.bufferedReader().use { it.readText() } else null
            Result(code, body)
        } catch (e: Exception) {
            Result(-1, null)
        } finally {
            conn?.disconnect()
        }
    }

    fun get(path: String, token: String, quick: Boolean = false): Reply = call("GET", path, token, null, quick)

    fun post(path: String, token: String, body: JSONObject): Reply = call("POST", path, token, body)

    private fun call(method: String, path: String, token: String, body: JSONObject?, quick: Boolean = false): Reply {
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL(BASE_API + path).openConnection() as HttpURLConnection).apply {
                requestMethod = method
                connectTimeout = if (quick) 2500 else 8000
                readTimeout = if (quick) 5000 else 15000
                setRequestProperty("Authorization", "Bearer $token")
                setRequestProperty("Accept", "application/json")
                if (body != null) {
                    doOutput = true
                    setRequestProperty("Content-Type", "application/json; charset=utf-8")
                }
            }
            if (body != null) conn.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val text = stream?.bufferedReader()?.use { it.readText() }
            val json = try {
                if (text.isNullOrBlank()) null else JSONObject(text)
            } catch (e: Exception) {
                null
            }
            Reply(code, json?.optJSONObject("data"), json?.optString("message")?.ifBlank { null })
        } catch (e: Exception) {
            Reply(-1, null, null)
        } finally {
            conn?.disconnect()
        }
    }
}
