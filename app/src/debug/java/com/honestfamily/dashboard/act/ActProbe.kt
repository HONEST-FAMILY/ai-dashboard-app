package com.honestfamily.dashboard.act

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.os.CancellationSignal
import android.os.SystemClock
import android.util.Base64
import android.util.Log
import com.honestfamily.dashboard.ChatNotificationListener
import com.honestfamily.dashboard.ConversationCollector
import com.honestfamily.dashboard.ConversationQueue
import com.honestfamily.dashboard.look.Notices
import com.honestfamily.dashboard.look.People
import com.honestfamily.dashboard.look.Reader
import com.honestfamily.dashboard.voice.Phase
import com.honestfamily.dashboard.voice.Speaker
import com.honestfamily.dashboard.voice.VoiceCenter
import com.honestfamily.dashboard.voice.VoiceService
import com.honestfamily.dashboard.voice.VoiceTalk
import org.json.JSONObject
import java.util.concurrent.atomic.AtomicBoolean

class ActProbe : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext
        val key = intent.getStringExtra("key").orEmpty()
        val todo = intent.getStringExtra("do")
        if (todo == "clocks") return say(key, Clock.write(Clocks.all(app)) + " ringing " + Clocks.ringing(app).map { it.id })
        val acts = acts(app)
        when (todo) {
            "run" -> run(key, acts, JSONObject(String(Base64.decode(intent.getStringExtra("json"), Base64.DEFAULT))), if (intent.getStringExtra("hold") == "yes") goAsync() else null)
            "able" -> later {
                val began = SystemClock.elapsedRealtimeNanos()
                val able = acts.able()
                say(key, JSONObject(able).put("took_us", (SystemClock.elapsedRealtimeNanos() - began) / 1000).toString())
            }
            "sizes" -> later {
                val clocks = acts.able()["clocks"].orEmpty()
                say(key, "${Clocks.all(app).size} ${clocks.length} ${org.json.JSONArray(clocks.ifEmpty { "[]" }).length()}")
            }
            "moves" -> later { say(key, "${acts.moves().map { it.id }} music ${acts.musicOn}") }
            "talk" -> talk(app, key, intent.getStringExtra("on") == "yes")
            "phase" -> later {
                val to = Phase.valueOf(intent.getStringExtra("to").orEmpty())
                val before = VoiceCenter.state.phase
                busy(to != Phase.WAITING)
                VoiceCenter.change { it.copy(phase = to) }
                say(key, "phase $before -> $to")
            }
            "titles" -> {
                NoticeUse.forTitles(app)
                say(key, "marked")
            }
            "collect" -> {
                ConversationCollector.setNotificationsEnabled(app, intent.getStringExtra("on") == "yes")
                say(key, "collect ${ConversationCollector.isNotificationsEnabled(app)}")
            }
            "read" -> later {
                val people = People(Reader(app, CancellationSignal(), SystemClock.elapsedRealtime() + 3_000), false)
                say(key, "listener ${ChatNotificationListener.running != null} kept ${ConversationQueue.size(app)} seen ${Notices.letters(app, people).size}")
            }
            "volume" -> say(key, "${(app.getSystemService(Context.AUDIO_SERVICE) as AudioManager).getStreamVolume(AudioManager.STREAM_MUSIC)}")
            "wake" -> say(key, "ready")
        }
    }

    private fun run(key: String, acts: Acts, json: JSONObject, wait: PendingResult?) {
        val doing = Doing.parse(json)
        if (doing == null) {
            wait?.finish()
            return say(key, "unread")
        }
        val began = SystemClock.elapsedRealtime()
        say("$key.go", "@$began")
        acts.run(null, doing, { say("$key.said", it) }) { did ->
            say(key, "[" + did.joinToString(",") { """{"try":${it.tried},"result":"${it.result}","ms":${it.ms}}""" } + "] took ${SystemClock.elapsedRealtime() - began}")
            wait?.finish()
        }
    }

    private fun talk(app: Context, key: String, on: Boolean) = later {
        val speaker = speaker ?: Speaker(app).also { speaker = it }
        if (on) {
            busy(true)
            VoiceCenter.change { it.copy(phase = Phase.ANSWERING) }
            speaker.take()
            speaker.play(VoiceTalk.READY)
        } else {
            speaker.give()
            VoiceCenter.change { it.copy(phase = Phase.WAITING) }
            busy(false)
        }
        say(key, "talk $on focus ${speaker.focused} @${SystemClock.elapsedRealtime()}")
    }

    private fun busy(on: Boolean) {
        val service = VoiceService.running ?: return
        val field = VoiceService::class.java.getDeclaredField("busy").apply { isAccessible = true }
        (field.get(service) as AtomicBoolean).set(on)
    }

    private fun later(task: () -> Unit) {
        val wait = goAsync()
        Thread {
            try {
                task()
            } catch (e: Exception) {
                say("error", "$e")
            }
            wait.finish()
        }.start()
    }

    companion object {
        private var speaker: Speaker? = null

        private fun acts(app: Context): Acts = Acts.of(app)

        private fun say(key: String, what: String) {
            Log.i("QaAct", "$key $what")
        }
    }
}
