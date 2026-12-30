package com.honestfamily.dashboard

import com.honestfamily.dashboard.watch.WatchErrand
import java.net.HttpURLConnection
import java.net.URL

object Api {
    class Result(val code: Int, val body: String?)

    fun request(path: String, token: String): Result {
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL(AppConfig.BASE_API + path).openConnection() as HttpURLConnection).apply {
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

    fun get(path: String, token: String): String? = request(path, token).body

    fun put(path: String, token: String, json: String): Boolean = send("PUT", path, token, json) in 200..299

    fun post(path: String, token: String, json: String): Int = send("POST", path, token, json)

    fun run(errand: WatchErrand): Result {
        var conn: HttpURLConnection? = null
        var sent = false
        return try {
            conn = (URL(AppConfig.BASE_API + errand.path).openConnection() as HttpURLConnection).apply {
                requestMethod = errand.method
                connectTimeout = if (errand.quick) 2500 else 6000
                readTimeout = if (errand.quick) 4500 else 13000
                setRequestProperty("Authorization", "Bearer ${errand.token}")
                setRequestProperty("Accept", "application/json")
                if (errand.agent.isNotBlank()) setRequestProperty("User-Agent", "${errand.agent} via-phone/${BuildConfig.VERSION_NAME}")
                if (errand.body != null) {
                    doOutput = true
                    setRequestProperty("Content-Type", "application/json; charset=utf-8")
                }
            }
            if (errand.body != null) {
                conn.outputStream.use { it.write(errand.body.toByteArray(Charsets.UTF_8)) }
                sent = true
            }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            Result(code, stream?.bufferedReader()?.use { it.readText() })
        } catch (e: Exception) {
            Result(if (sent) WatchErrand.LOST else WatchErrand.NOWHERE, null)
        } finally {
            conn?.disconnect()
        }
    }

    private fun send(method: String, path: String, token: String, json: String): Int {
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL(AppConfig.BASE_API + path).openConnection() as HttpURLConnection).apply {
                requestMethod = method
                doOutput = true
                connectTimeout = 10000
                readTimeout = 10000
                setRequestProperty("Authorization", "Bearer $token")
                setRequestProperty("Accept", "application/json")
                setRequestProperty("Content-Type", "application/json")
            }
            conn.outputStream.use { it.write(json.toByteArray(Charsets.UTF_8)) }
            conn.responseCode
        } catch (e: Exception) {
            -1
        } finally {
            conn?.disconnect()
        }
    }
}
