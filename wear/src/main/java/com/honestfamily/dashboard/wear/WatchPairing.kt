package com.honestfamily.dashboard.wear

import android.content.Context
import android.os.Handler
import android.os.Looper
import org.json.JSONObject

class WatchPairing(
    context: Context,
    private val onCode: (String) -> Unit,
    private val onFailed: () -> Unit,
    private val onPaired: () -> Unit,
) {
    private val app = context.applicationContext
    private val handler = Handler(Looper.getMainLooper())
    private val poll = Runnable { ask() }
    private var paused = false

    @Volatile
    var active = false
        private set

    @Volatile
    var code: String? = null
        private set

    val waiting: Boolean get() = active && code != null

    fun start() {
        if (active) return
        active = true
        Thread {
            val res = WatchApi.public("POST", "/auth/watch/code")
            val fresh = data(res)?.optString("code", "")
            handler.post {
                if (!active) return@post
                if (fresh.isNullOrBlank()) {
                    active = false
                    onFailed()
                } else {
                    code = fresh
                    onCode(fresh)
                    next(3000)
                }
            }
        }.start()
    }

    fun resume() {
        paused = false
        if (waiting) next(1000)
    }

    fun pause() {
        paused = true
        handler.removeCallbacks(poll)
    }

    fun stop() {
        active = false
        code = null
        handler.removeCallbacks(poll)
    }

    private fun next(ms: Long) {
        handler.removeCallbacks(poll)
        if (!paused) handler.postDelayed(poll, ms)
    }

    private fun ask() {
        val asked = code ?: return
        Thread {
            val data = data(WatchApi.public("GET", "/auth/watch/claim?code=$asked"))
            val status = data?.optString("status", "") ?: ""
            val token = data?.optString("token", "") ?: ""
            val linked = status == "linked" && token.isNotBlank()
            if (linked) WatchStore.saveToken(app, token)
            handler.post {
                if (code != asked) return@post
                when {
                    linked -> {
                        stop()
                        onPaired()
                    }
                    status == "expired" -> {
                        stop()
                        start()
                    }
                    else -> next(3000)
                }
            }
        }.start()
    }

    private fun data(res: WatchApi.Result): JSONObject? =
        if (res.code == 200 && res.body != null) {
            try {
                JSONObject(res.body).optJSONObject("data")
            } catch (e: Exception) {
                null
            }
        } else null
}
