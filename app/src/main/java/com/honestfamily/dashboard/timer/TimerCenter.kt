package com.honestfamily.dashboard.timer

import android.content.Context
import android.content.Intent
import android.os.SystemClock
import androidx.core.content.ContextCompat
import com.honestfamily.dashboard.Api
import com.honestfamily.dashboard.AppConfig
import com.honestfamily.dashboard.watch.WatchCall
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.CopyOnWriteArraySet
import java.util.concurrent.Executors

object TimerCenter {
    private const val PREFS = "workout_timer"
    private const val KEY_TIMER = "timer"
    private const val KEY_LAST = "last"
    private const val KEY_CHECKS = "checks"
    private const val KEEP_CHECKS = 80
    private const val LONGEST_MS = 3 * 60 * 60 * 1000L
    private val TRY_AGAIN = setOf(401, 408, 419, 425, 429)

    private val listeners = CopyOnWriteArraySet<() -> Unit>()
    private val network = Executors.newSingleThreadExecutor()

    @Volatile
    private var checkedAt = -Turn.AGAIN_MS

    fun sinceCheck(): Long = SystemClock.elapsedRealtime() - checkedAt

    fun listen(listener: () -> Unit) {
        listeners.add(listener)
    }

    fun unlisten(listener: () -> Unit) {
        listeners.remove(listener)
    }

    fun start(context: Context, json: String?) {
        val timer = WorkoutTimer.parse(json) ?: return
        if (timer.endsAt - System.currentTimeMillis() > LONGEST_MS) return
        val intent = Intent(context, TimerService::class.java)
            .setAction(TimerService.ACTION_START)
            .putExtra(TimerService.EXTRA_TIMER, timer.json().toString())
        try {
            ContextCompat.startForegroundService(context, intent)
        } catch (e: Exception) {
        }
    }

    fun current(context: Context): WorkoutTimer? =
        WorkoutTimer.parse(prefs(context).getString(KEY_TIMER, null))

    fun put(context: Context, timer: WorkoutTimer) {
        prefs(context).edit().putString(KEY_TIMER, timer.json().toString()).apply()
        changed()
    }

    fun close(context: Context, timer: WorkoutTimer, ended: Boolean) {
        val last = JSONObject()
            .put("id", timer.id)
            .put("at", System.currentTimeMillis())
            .put("ended", ended)
            .put("date", timer.date ?: JSONObject.NULL)
            .put("slot", timer.slot ?: JSONObject.NULL)
            .put("queue", WorkoutTimer.queueJson(timer.queue))
        prefs(context).edit().remove(KEY_TIMER).putString(KEY_LAST, last.toString()).apply()
        changed()
    }

    fun turn(context: Context): Turn? {
        val last = json(prefs(context).getString(KEY_LAST, null)) ?: return null
        val rows = last.optJSONArray("queue") ?: return null
        val queue = (0 until rows.length()).mapNotNull { rows.optJSONObject(it) }
            .map { QueueRow(it.optString("key"), it.optString("text"), it.optInt("rest_sec")) }
        return Turn(last.word("date"), last.word("slot"), queue)
    }

    fun moveTurn(context: Context, turn: Turn) {
        val last = json(prefs(context).getString(KEY_LAST, null)) ?: JSONObject()
        last.put("queue", WorkoutTimer.queueJson(turn.queue))
        prefs(context).edit().putString(KEY_LAST, last.toString()).apply()
    }

    fun check(context: Context, turn: Turn, key: String, at: Long) {
        checkedAt = SystemClock.elapsedRealtime()
        keep(context, turn, key, at)
        changed()
        send(context)
    }

    @Synchronized
    private fun keep(context: Context, turn: Turn, key: String, at: Long) {
        val list = checks(context)
        list.put(
            JSONObject().put("date", turn.date ?: JSONObject.NULL).put("slot", turn.slot ?: JSONObject.NULL)
                .put("key", key).put("at", at).put("sent", false)
        )
        val kept = JSONArray()
        for (i in maxOf(0, list.length() - KEEP_CHECKS) until list.length()) kept.put(list.get(i))
        prefs(context).edit().putString(KEY_CHECKS, kept.toString()).commit()
    }

    fun send(context: Context) {
        val app = context.applicationContext
        network.execute {
            if (!sendNow(app)) TimerSyncWorker.schedule(app)
        }
    }

    fun sendNow(context: Context): Boolean {
        val token = AppConfig.widgetToken(context) ?: return true
        val open = rows(checks(context)).filter { !it.optBoolean("sent") }
        var ok = true
        open.groupBy { it.word("date") to it.word("slot") }.forEach { (day, items) ->
            val (date, slot) = day
            if (date == null || slot == null) return@forEach
            val marks = JSONObject()
            items.forEach { marks.put(it.getString("key"), JSONObject().put("on", true).put("at", it.getLong("at"))) }
            val body = JSONObject().put("date", date).put("slot", slot).put("device", "phone")
                .put("state", JSONObject().put("checks", marks))
            val code = Api.post("/fitness/live", token, body.toString())
            if (code in 200..299) WatchCall.changed(context)
            if (code in 200..299 || (code in 400..499 && code !in TRY_AGAIN)) markSent(context, items) else ok = false
        }
        return ok
    }

    @Synchronized
    private fun markSent(context: Context, items: List<JSONObject>) {
        val sent = items.map { it.getString("key") to it.getLong("at") }.toSet()
        val list = checks(context)
        rows(list).forEach { if ((it.getString("key") to it.getLong("at")) in sent) it.put("sent", true) }
        prefs(context).edit().putString(KEY_CHECKS, list.toString()).commit()
    }

    fun state(context: Context): JSONObject {
        val timer = current(context)
        val last = json(prefs(context).getString(KEY_LAST, null))
        return JSONObject()
            .put("timer", timer?.json() ?: JSONObject.NULL)
            .put("last", last?.let { JSONObject().put("id", it.optString("id")).put("at", it.optLong("at")).put("ended", it.optBoolean("ended")) } ?: JSONObject.NULL)
            .put("checks", checks(context))
    }

    private fun changed() = listeners.forEach { it() }

    private fun checks(context: Context): JSONArray = try {
        JSONArray(prefs(context).getString(KEY_CHECKS, "[]"))
    } catch (e: Exception) {
        JSONArray()
    }

    private fun rows(list: JSONArray): List<JSONObject> = (0 until list.length()).mapNotNull { list.optJSONObject(it) }

    private fun json(text: String?): JSONObject? = try {
        text?.let { JSONObject(it) }
    } catch (e: Exception) {
        null
    }

    private fun JSONObject.word(name: String): String? = if (isNull(name)) null else optString(name).ifEmpty { null }

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
}
