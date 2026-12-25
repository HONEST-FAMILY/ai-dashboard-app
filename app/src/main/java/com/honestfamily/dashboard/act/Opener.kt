package com.honestfamily.dashboard.act

import android.app.ActivityManager
import android.app.KeyguardManager
import android.app.SearchManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.Uri
import android.os.SystemClock
import android.provider.MediaStore
import androidx.core.content.ContextCompat
import org.json.JSONObject
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

class Opener(private val context: Context, private val home: HomeApps) {
    class Door(val intent: Intent?, val name: String?, val refused: String? = null)

    private val keyguard = context.getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager
    @Volatile private var waiting: CountDownLatch? = null

    val locked: Boolean get() = keyguard.isKeyguardLocked

    fun free(): Boolean = ActAccess.overlay(context) || inFront()

    fun door(act: Act): Door = when (act.name) {
        OPEN -> address(act.json)
        LAUNCH -> app(act.json)
        else -> search(act.json)
    }

    fun go(door: Door): String = try {
        context.startActivity(door.intent!!)
        Results.OK
    } catch (e: Exception) {
        Results.FAILED
    }

    fun awaitUnlock(untilMs: Long, dropped: () -> Boolean): Boolean {
        val opened = CountDownLatch(1)
        waiting = opened
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) = opened.countDown()
        }
        ContextCompat.registerReceiver(context, receiver, IntentFilter(Intent.ACTION_USER_PRESENT), ContextCompat.RECEIVER_NOT_EXPORTED)
        try {
            while (locked && !dropped() && SystemClock.elapsedRealtime() < untilMs) {
                if (opened.await(LOOK_MS, TimeUnit.MILLISECONDS)) break
            }
            return !dropped() && SystemClock.elapsedRealtime() < untilMs
        } finally {
            waiting = null
            context.unregisterReceiver(receiver)
        }
    }

    fun stir() {
        waiting?.countDown()
    }

    private fun address(json: JSONObject): Door {
        val address = json.text("url").ifEmpty { null }?.let { Uri.parse(it) }
        val action = json.text("action").ifEmpty { Intent.ACTION_VIEW }
        if (action !in ACTIONS || !fits(address, action)) return none(Results.FAILED)
        val extras = json.optJSONObject("extras")
        val intent = Intent(action, address)
        extras?.keys()?.forEach { name ->
            when (val value = extras.opt(name)) {
                is Boolean -> intent.putExtra(name, value)
                is Int -> intent.putExtra(name, value)
                is Long -> intent.putExtra(name, value)
                is String -> intent.putExtra(name, value)
            }
        }
        return ready(intent, json.text("app").ifEmpty { null })
    }

    private fun fits(address: Uri?, action: String): Boolean {
        val scheme = address?.scheme?.lowercase() ?: return address == null && action != Intent.ACTION_VIEW
        return scheme.isNotEmpty() && scheme !in CLOSED
    }

    private fun app(json: JSONObject): Door {
        val names = json.optJSONArray("names")
        val wanted = (0 until (names?.length() ?: 0)).map { names!!.optString(it) }
        val app = json.text("app").ifEmpty { null }?.takeIf { home.has(it) } ?: AppNames.pick(wanted, home.all()) ?: AppNames.pick(wanted, home.read())
        val intent = app?.let { context.packageManager.getLaunchIntentForPackage(it) } ?: return none(Results.NO_APP)
        return Door(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), home.label(app))
    }

    private fun search(json: JSONObject): Door {
        val query = json.text("query").ifEmpty { return none(Results.FAILED) }
        val title = json.text("title").ifEmpty { null }
        val artist = json.text("artist").ifEmpty { null }
        val focus = when {
            title != null -> "vnd.android.cursor.item/audio"
            artist != null -> "vnd.android.cursor.item/artist"
            else -> "vnd.android.cursor.item/*"
        }
        val intent = Intent(MediaStore.INTENT_ACTION_MEDIA_PLAY_FROM_SEARCH)
            .putExtra(SearchManager.QUERY, query)
            .putExtra(MediaStore.EXTRA_MEDIA_FOCUS, focus)
        title?.let { intent.putExtra(MediaStore.EXTRA_MEDIA_TITLE, it) }
        artist?.let { intent.putExtra(MediaStore.EXTRA_MEDIA_ARTIST, it) }
        return ready(intent, json.text("app").ifEmpty { null })
    }

    private fun ready(intent: Intent, app: String?): Door {
        if (app != null && !home.has(app)) return none(Results.NO_APP)
        intent.setPackage(app).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (intent.resolveActivity(context.packageManager) == null) return none(if (app == null) Results.NO_APP else Results.FAILED)
        return Door(intent, home.label(app))
    }

    private fun none(why: String) = Door(null, null, why)

    private fun inFront(): Boolean {
        val me = ActivityManager.RunningAppProcessInfo()
        ActivityManager.getMyMemoryState(me)
        return me.importance == ActivityManager.RunningAppProcessInfo.IMPORTANCE_FOREGROUND
    }

    companion object {
        const val OPEN = "open"
        const val LAUNCH = "launch"
        const val SEARCH = "play_search"
        private const val LOOK_MS = 500L
        private val CLOSED = setOf("intent", "android-app", "file", "content", "javascript", "data", "tel", "sms", "smsto", "mms", "mmsto", "mailto", "package")
        private val ACTIONS = setOf(
            Intent.ACTION_VIEW,
            Intent.ACTION_SEARCH,
            Intent.ACTION_WEB_SEARCH,
            MediaStore.INTENT_ACTION_MEDIA_PLAY_FROM_SEARCH,
        )
    }
}
