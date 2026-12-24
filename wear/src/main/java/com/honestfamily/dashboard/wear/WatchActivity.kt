package com.honestfamily.dashboard.wear

import android.app.Activity
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class WatchActivity : Activity() {

    private lateinit var view: FocusView
    private val handler = Handler(Looper.getMainLooper())
    private var loadedOnce = false
    private lateinit var pairing: WatchPairing

    private val ticker = object : Runnable {
        override fun run() {
            view.tick()
            handler.postDelayed(this, 1000)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        view = FocusView(this)
        view.onRefresh = { refresh(false) }
        view.isFocusable = true
        view.requestFocus()
        setContentView(view)
        pairing = WatchPairing(
            this,
            onCode = { view.setPairing(it) },
            onFailed = { if (!loadedOnce) view.setStatus(FocusView.Status.ERROR) },
            onPaired = { refresh(true) },
        )
        Thread { WatchVersion.tell(applicationContext) }.start()
    }

    override fun onResume() {
        super.onResume()
        handler.removeCallbacks(ticker)
        handler.post(ticker)
        pairing.resume()
        if (!pairing.waiting) refresh(!loadedOnce)
    }

    override fun onPause() {
        super.onPause()
        handler.removeCallbacks(ticker)
        pairing.pause()
    }

    private fun refresh(showLoading: Boolean) {
        if (showLoading && !pairing.active) view.setStatus(FocusView.Status.LOADING)
        Thread {
            TokenListenerService.readSyncedToken(applicationContext)
            val token = WatchStore.token(applicationContext)
            if (token == null) {
                runOnUiThread { pairing.start() }
                return@Thread
            }
            val today = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
            val res = WatchApi.request("/schedules?from=$today&to=$today&mine=1&is_done=0", token)
            when {
                res.code == 200 && res.body != null -> {
                    val parsed = parse(res.body)
                    loadedOnce = true
                    runOnUiThread {
                        pairing.stop()
                        view.setData(parsed.first, parsed.second)
                    }
                }
                res.code == 401 -> {
                    WatchStore.refuse(applicationContext, token)
                    runOnUiThread { pairing.start() }
                }
                else -> runOnUiThread {
                    if (!loadedOnce) view.setStatus(FocusView.Status.ERROR)
                }
            }
        }.start()
    }

    private fun parse(body: String): Pair<List<FocusView.Item>, List<String>> {
        return try {
            val arr = JSONObject(body).optJSONArray("data")
                ?: return Pair(emptyList(), emptyList())
            val timed = ArrayList<FocusView.Item>()
            val allDay = ArrayList<String>()
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                if (o.optBoolean("is_done", false)) continue
                val title = o.optString("title", "(제목 없음)")
                val color = o.optInt("color", 1)
                val start = if (o.isNull("start_minute")) null else o.optInt("start_minute")
                val end = if (o.isNull("end_minute")) null else o.optInt("end_minute")
                val projectRaw = o.optString("project_name", "")
                val project = if (projectRaw.isBlank()) null else projectRaw
                if (start != null) {
                    timed.add(FocusView.Item(title, color, start, end, project))
                } else {
                    allDay.add(title)
                }
            }
            timed.sortBy { it.start }
            Pair(timed, allDay)
        } catch (e: Exception) {
            Pair(emptyList(), emptyList())
        }
    }
}
