package com.honestfamily.dashboard.voice

import android.app.KeyguardManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import android.util.Log
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.honestfamily.dashboard.R
import com.honestfamily.dashboard.ReminderScheduler
import com.honestfamily.dashboard.ReminderWorker
import com.honestfamily.dashboard.timer.TimerCenter
import java.util.UUID
import java.util.concurrent.Callable
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.Future
import java.util.concurrent.RejectedExecutionException
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.roundToInt

class VoiceService : Service(), TalkHost {
    private class Saying(val stored: StoredOrder, val sound: VoicedSound, val by: Mic, val reply: Boolean, val now: VoiceApi.Attention)

    private class Heard(
        val by: Mic,
        val at: Long,
        val calm: Boolean,
        val playing: Playing,
        val during: Capture?,
        val practice: Boolean,
        private val phone: Double,
        private val earphone: Double,
    ) {
        val time = System.currentTimeMillis()
        @Volatile var both = false
        @Volatile var score = 0f
        @Volatile var sound = ShortArray(0)
        @Volatile var verdict = WakeVerdict()

        val sure: Boolean get() = verdict.sure ?: (score >= SURE)

        val loud: Int get() = (if (by == Mic.EARPHONE) earphone else phone).roundToInt()

        fun loudness(mic: Mic): Double = if (playing.aloud) 0.0 else if (mic == Mic.EARPHONE) earphone else phone
    }

    private class Sending(val job: Future<VoiceApi.Reply>, val at: Long)

    private class Trace(val net: String? = null, val idle: Boolean = false, val lit: Boolean = true) {
        @Volatile var heardMs = 0L
        @Volatile var end: String? = null
        @Volatile var answerMs: Long? = null
        @Volatile var match: Likeness? = null
        @Volatile var still = false
        @Volatile var met = false
        @Volatile var unseen = false
        @Volatile var voice: Float? = null
    }

    private class Tally {
        val spokenMs = ConcurrentHashMap<Mic, Long>()

        fun add(mic: Mic, ms: Long) {
            spokenMs.merge(mic, ms) { a, b -> a + b }
        }
    }

    private val main = Handler(Looper.getMainLooper())
    private val routing = HandlerThread("voice-route")
    private lateinit var route: Handler
    private val talker = Executors.newSingleThreadExecutor()
    private val measurer = Executors.newSingleThreadExecutor()
    private val judges = Executors.newSingleThreadExecutor()
    private val models = Any()
    private val driving = Any()
    private lateinit var mics: Mics
    private lateinit var around: Around
    private lateinit var speaker: Speaker
    private lateinit var notices: VoiceNotices
    private lateinit var power: PowerManager
    private lateinit var wake: PowerManager.WakeLock
    private val compare = MicCompare()
    private val match = VoiceMatch(measurer, { VoiceProfile.of(this)?.voice }) { voicePrint() }
    private val guard by lazy { WakeModel.guard(this) }
    private val jury = WakeJury(judges, ::judge, ::passed, ::dropped)
    private val calm = CalmDown()
    private val busy = AtomicBoolean(false)
    private val settleNow = Runnable { settle() }
    private val aliveNow = Runnable { alive() }
    private val timerChanged: () -> Unit = { settleSoon() }
    private val stateChanged: () -> Unit = { main.post { shown() } }
    private val sayings = ConcurrentHashMap<String, Saying>()
    private val jobs = ConcurrentHashMap<String, Sending>()
    private val followed = ConcurrentHashMap.newKeySet<String>()
    private var words: String? = null
    private var feedAt = 0L
    private var feedOverheard = false
    private var trigger = WAKE
    private var talkId = ""
    @Volatile private var leftOut = 0L
    private var lastStart = 0
    private var logged = ""
    private var wakeHeldAt = 0L
    private var bornAt = 0L
    private var countedAt = 0L
    private var countedPhone = 0L
    private var countedEarphone = 0L
    private var countedHollow = 0L
    private var countedRevived = 0L
    private var countedSleep = 0L
    @Volatile private var turnedDown = 0
    private var deafSaidAt = -DEAF_AGAIN_MS
    private var brokenSaidAt = -DEAF_AGAIN_MS
    private var checkedAt = 0L
    private var silencedAt = NEVER

    @Volatile private var first: WakeWatcher? = null
    @Volatile private var second: WakeWatcher? = null
    @Volatile private var detector: SpeechDetector? = null
    @Volatile private var phoneSpeech: SpeechDetector? = null
    @Volatile private var earphoneSpeech: SpeechDetector? = null
    @Volatile private var capture: Capture? = null
    @Volatile private var feed: SpeechFeed? = null
    @Volatile private var tally: Tally? = null
    @Volatile private var talkBy = Mic.PHONE
    @Volatile private var woken: Heard? = null
    @Volatile private var recalled: Heard? = null
    @Volatile private var trace = Trace()
    @Volatile private var bringing = false
    @Volatile private var interrupted = false
    @Volatile private var phoned = false
    @Volatile private var quit = AtomicBoolean(false)
    @Volatile private var closing = false
    @Volatile private var press: Press? = null
    private var pressable = false
    private val pressing = Any()

    override val stopped: Boolean get() = interrupted || closing || recalled != null || pressed

    override val pressed: Boolean get() = press != null

    override val dropped: Boolean get() = quit.get()

    override val called: Boolean get() = phoned

    private val waiting: Boolean get() = VoicePrefs.on(this) || VoiceCenter.practising || learning

    private val learning: Boolean get() = VoiceCenter.learning?.going == true

    override val doubtful: Boolean get() = !trace.met && woken?.sure == false

    override fun onCreate() {
        super.onCreate()
        routing.start()
        route = Handler(routing.looper)
        mics = Mics(this, ::sound, ::missed, ::broken) { settleSoon() }
        around = Around(this, main, mics.finder) { settleSoon() }
        speaker = Speaker(this)
        notices = VoiceNotices(this)
        power = getSystemService(Context.POWER_SERVICE) as PowerManager
        wake = power.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "HonestFamily:voice").apply { setReferenceCounted(false) }
        bornAt = SystemClock.elapsedRealtime()
        around.watch()
        TimerCenter.listen(timerChanged)
        VoiceCenter.listen(stateChanged)
        OrderStore.clean(this)
        LastExit.look(this)
        ReminderWorker.keep(this)
        sendStored()
        countSounds()
        route.post { prepare() }
        route.postDelayed(aliveNow, ALIVE_MS)
        running = this
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val again = lastStart > 0
        lastStart = startId
        if (intent?.action == ACTION_OFF) {
            VoicePrefs.setOn(this, false)
            VoiceCenter.stopPractice()
            ListenLog.add(this, "stop", "why" to "notice")
            giveUp()
            leave()
            return START_NOT_STICKY
        }
        if (!foreground()) {
            if (VoicePrefs.on(this)) {
                ListenLog.add(this, "error", "what" to "not_allowed", "by" to by(intent))
                notices.off(LastExit.why)
            }
            leave()
            return START_NOT_STICKY
        }
        notices.clearOff()
        if (!again && VoicePrefs.on(this)) {
            ListenLog.add(this, "start", "by" to by(intent), "free" to Battery.free(this), "assistant" to Assistant.chosen(this))
            VoiceWatch.keep(this)
        }
        when (intent?.action) {
            ACTION_TALK -> talk(intent.getStringExtra(EXTRA_TRIGGER) ?: BUTTON)
            ACTION_LEARN -> learn()
            else -> settleSoon()
        }
        return if (VoicePrefs.on(this)) START_STICKY else START_NOT_STICKY
    }

    override fun onDestroy() {
        closing = true
        running = null
        if (VoicePrefs.on(this)) ListenLog.add(this, "stop", "why" to "destroyed")
        speaker.cut()
        TimerCenter.unlisten(timerChanged)
        VoiceCenter.unlisten(stateChanged)
        around.unwatch()
        main.removeCallbacksAndMessages(null)
        talker.shutdown()
        jury.clear()
        judges.execute { guard.close() }
        judges.shutdown()
        route.removeCallbacksAndMessages(null)
        route.post {
            val still = synchronized(driving) { mics.close() }
            release()
            speaker.close()
            match.forget()
            measurer.shutdown()
            if (still) closeModels()
            routing.quitSafely()
        }
        VoiceCenter.test(null)
        if (learning) VoiceCenter.learn(null)
        VoiceCenter.change { it.over() }
        super.onDestroy()
    }

    fun reload() {
        route.post {
            val before = listOf(first, second)
            first = null
            second = null
            before.forEach { it?.close() }
            prepare()
            if (mics.switch.linked) prepareSecond()
        }
    }

    fun forgiveEarphone() {
        synchronized(driving) { mics.switch.forgive() }
        settleSoon()
    }

    fun hush() {
        interrupted = true
        speaker.cut()
    }

    fun giveUp() {
        quit.set(true)
        hush()
    }

    fun leaveOut(order: Long) {
        leftOut = order
    }

    fun answer(order: VoiceOrder) {
        hush()
        later { tell(order) }
    }

    fun confirm(clip: String) {
        hush()
        later { speaking { speaker.play(clip) } }
    }

    fun press(next: Press): Boolean = synchronized(pressing) {
        if (!pressable || interrupted || closing) return false
        VoiceCenter.change { it.copy(pressing = true, note = null, limit = null) }
        press = next
        speaker.cut()
        true
    }

    fun settleSoon() {
        route.removeCallbacks(settleNow)
        route.postDelayed(settleNow, 60)
    }

    fun testEarphone() {
        if (!busy.compareAndSet(false, true)) return
        talker.execute {
            val result = try {
                examine()
            } catch (e: Exception) {
                Log.w(TAG, "voice mic test", e)
                MicTest.NO_LINK
            } finally {
                tally = null
                bringing = false
                busy.set(false)
                settleSoon()
            }
            VoiceCenter.test(result)
        }
    }

    private fun learn() {
        hush()
        VoiceCenter.learn(Learning(Learning.Step.OPENING))
        talker.execute {
            if (!busy.compareAndSet(false, true)) {
                VoiceCenter.learnMore(Learning(Learning.Step.STOPPED))
                return@execute
            }
            val lesson = Lesson(VoiceProfile.parts(this)) { match.later(it) }
            val began = SystemClock.elapsedRealtime()
            val voices = try {
                read(lesson)
                lesson.voices?.takeIf { learning && !stopped }?.also { VoiceProfile.save(this, it) }
            } catch (e: Exception) {
                Log.w(TAG, "voice learn", e)
                null
            } finally {
                capture = null
                match.forget()
                speaker.give()
                first?.reset()
                second?.reset()
                busy.set(false)
            }
            ListenLog.add(
                this,
                "learn",
                "result" to if (voices == null) "stopped" else "done",
                "tries" to lesson.tries,
                "seconds" to (SystemClock.elapsedRealtime() - began) / 1_000,
            )
            VoiceCenter.learnMore(Learning(if (voices == null) Learning.Step.STOPPED else Learning.Step.DONE, note = lesson.note))
            settleSoon()
        }
    }

    private fun read(lesson: Lesson) {
        interrupted = false
        recalled = null
        woken = null
        prepare()
        val detector = detector ?: return
        if (locked() || around.look(mics.own).inCall) return
        drive { it.turn(MicWish(Mic.PHONE), SystemClock.elapsedRealtime()) }
        talkBy = Mic.PHONE
        speaker.take()
        val left = { stopped || !learning }
        while (!left() && lesson.voices == null && !lesson.hopeless) {
            val line = lesson.line
            if (line == null) {
                VoiceCenter.learnMore(Learning(Learning.Step.MEASURING))
                lesson.check()
                continue
            }
            VoiceCenter.learnMore(Learning(Learning.Step.READING, line, lesson.note))
            val began = SystemClock.elapsedRealtime()
            val end = SpeechEnd(Listening.READ, READ_WAIT_MS) { SystemClock.elapsedRealtime() - began }
            val taking = Capture(null, detector, end)
            capture = taking
            try {
                taking.await(left) { settleSoon() }
            } finally {
                capture = null
                taking.close()
            }
            if (!left()) lesson.hear(taking.voiced.takeIf { taking.finished }, !end.capped)
        }
    }

    private fun by(intent: Intent?): String = when {
        intent == null -> "sticky"
        intent.action == ACTION_TALK -> "talk"
        intent.action == ACTION_LEARN -> "learn"
        else -> intent.getStringExtra(EXTRA_BY) ?: "app"
    }

    private fun closeModels() = synchronized(models) {
        listOf(first, second).forEach { it?.close() }
        listOf(detector, phoneSpeech, earphoneSpeech).forEach { it?.close() }
        first = null
        second = null
        detector = null
        phoneSpeech = null
        earphoneSpeech = null
    }

    private fun sendStored() {
        if (OrderStore.waiting(this).isNotEmpty()) OrderWorker.schedule(this)
    }

    private fun prepare() {
        synchronized(models) {
            if (closing) return
            try {
                if (detector == null) detector = SpeechDetector(asset(SPEECH_MODEL))
                if (first == null && waiting) {
                    if (!guard.ready()) ListenLog.add(this, "error", "what" to "wake_check")
                    first = WakeModel.load(this)
                }
            } catch (e: Exception) {
                Log.w(TAG, "voice models", e)
                ListenLog.add(this, "error", "what" to "models", "note" to e.javaClass.simpleName)
            }
        }
    }

    private fun prepareSecond() {
        synchronized(models) {
            if (closing) return
            try {
                if (phoneSpeech == null) phoneSpeech = SpeechDetector(asset(SPEECH_MODEL))
                if (earphoneSpeech == null) earphoneSpeech = SpeechDetector(asset(SPEECH_MODEL))
                if (second == null && waiting) second = WakeModel.load(this)
            } catch (e: Exception) {
                Log.w(TAG, "voice models", e)
            }
        }
    }

    private fun asset(name: String): ByteArray = assets.open(name).use { it.readBytes() }

    private fun callOnly(pcm: ShortArray): VoicedSound {
        val from = maxOf(0, pcm.size - CALL_SAMPLES)
        val detector = SpeechDetector(asset(SPEECH_MODEL))
        try {
            VoicedSound().add(pcm.copyOf(from), from, detector) { _, _ -> }
            return VoicedSound().apply { add(pcm.copyOfRange(from, pcm.size), pcm.size - from, detector) { _, _ -> } }
        } finally {
            detector.close()
        }
    }

    private fun voicePrint(): VoicePrint? = try {
        VoicePrint(asset(PRINT_MODEL))
    } catch (e: Exception) {
        null
    }

    private fun sound(from: Mic, pcm: ShortArray, length: Int) {
        val now = SystemClock.elapsedRealtime()
        val watcher = if (from == Mic.EARPHONE) second else first
        val taking = capture
        if (taking != null) {
            if (from == talkBy) {
                taking.take(pcm, length)
                VoiceCenter.loudness = taking.level
            }
            if (!learning && recalled == null && watcher != null) heed(from, now, watcher, watcher.accept(pcm, length))
            return
        }
        val counting = tally
        if (counting != null) {
            counting.add(from, spokenMs(from, pcm, length))
            VoiceCenter.loudness = WakeWatcher.loudnessOf(pcm, length)
            return
        }
        if (busy.get()) {
            val call = woken ?: return
            if (now - call.at > BOTH_HEAR_MS) return
            watcher?.accept(pcm, length)
            val level = watcher?.level ?: 0f
            if (from == call.by) call.score = maxOf(call.score, level)
            if (from != call.by && level >= HEARD) {
                call.both = true
                if (from == Mic.EARPHONE) compare.earphoneHeardCall(now)
            }
            weigh(from, pcm, length, now)
            return
        }
        if (mics.silenced != VoiceCenter.state.silenced || mics.mute(now) != VoiceCenter.state.mute) settleSoon()
        if (watcher == null) return
        val heard = watcher.accept(pcm, length)
        if (from == Mic.PHONE || mics.switch.step == MicSwitch.Step.ALONE) {
            VoiceCenter.score = watcher.score
            VoiceCenter.loudness = watcher.loudness
        }
        weigh(from, pcm, length, now)
        heed(from, now, watcher, heard)
    }

    private fun heed(from: Mic, now: Long, watcher: WakeWatcher, heard: Boolean) {
        if (heard) {
            woke(from, now, watcher)
            return
        }
        val call = jury.of(from) ?: return
        call.score = maxOf(call.score, watcher.level)
        jury.hear(from, watcher::lately)
    }

    private fun woke(from: Mic, now: Long, watcher: WakeWatcher) {
        val taking = capture
        val practice = VoiceCenter.practising
        if (if (practice) now - (woken?.at ?: 0) < PRACTICE_GAP_MS else busy.get() && taking == null) return
        val call = Heard(
            from,
            now,
            !practice && calm.on(now),
            around.playing(VoiceCenter.state.speaking),
            taking,
            practice,
            first?.loudestSecond() ?: 0.0,
            second?.loudestSecond() ?: 0.0,
        )
        call.score = watcher.level
        jury.open(from, call, watcher.lately(), guard.again)
    }

    private fun judge(call: Heard, sound: ShortArray): WakeVerdict {
        call.sound = sound
        return try {
            guard.judge(WakeCall(call.by, sound, call.score, call.calm, call.playing, VoiceProfile.of(this)) { match.print(it) })
        } catch (e: Exception) {
            Log.w(TAG, "voice guard", e)
            WakeVerdict()
        }
    }

    private fun passed(call: Heard, verdict: WakeVerdict, others: List<Heard>) {
        call.verdict = verdict
        val hearers = others.filter { it.score >= HEARD } + call
        call.both = hearers.size > 1
        if (call.practice) {
            if (!VoiceCenter.practising) return
            woken = call
            buzz()
            VoiceCenter.heard()
            return
        }
        val both = mics.switch.step == MicSwitch.Step.BOTH
        if (both) hearers.firstOrNull { it.by == Mic.PHONE }?.let { compare.phoneHeardCall(it.at) }
        hearers.firstOrNull { it.by == Mic.EARPHONE }?.let { compare.earphoneHeardCall(it.at) }
        if (call.during == null) {
            if (busy.get()) return
            woken = call
            talk(WAKE)
        } else {
            if (capture !== call.during) return
            recalled = call
        }
        val lit = power.isInteractive
        val locked = locked()
        route.postDelayed({ note(call, both, lit, locked, call.during != null) }, NOTE_MS)
    }

    private fun dropped(call: Heard, verdict: WakeVerdict) {
        if (call.practice) return
        if (call.score >= HEARD || (verdict.check ?: 0f) >= NEARLY) skipped(call, verdict) else turnedDown++
    }

    private fun note(call: Heard, both: Boolean, lit: Boolean, locked: Boolean, again: Boolean) = ListenLog.put(
        this,
        UUID.randomUUID().toString(),
        call.time,
        "wake",
        mapOf(
            "mic" to call.by.key,
            "both" to both,
            "score" to percent(call.score),
            "loud" to call.loud,
            "rule" to rule(call.calm),
            "lit" to lit,
            "locked" to locked,
            "again" to again.takeIf { it },
            "voice" to percent(call.verdict.voice),
            "check" to percent(call.verdict.check),
        ) + about(call.playing),
    )

    private fun skipped(call: Heard, verdict: WakeVerdict) = ListenLog.put(
        this,
        UUID.randomUUID().toString(),
        call.time,
        "wake_skip",
        mapOf(
            "why" to verdict.why?.key,
            "mic" to call.by.key,
            "score" to percent(call.score),
            "loud" to call.loud,
            "rule" to rule(call.calm),
            "voice" to percent(verdict.voice),
            "check" to percent(verdict.check),
        ) + about(call.playing),
    )

    private fun rule(calm: Boolean): String = if (calm) "strict" else "normal"

    private fun about(playing: Playing): Map<String, Any?> = mapOf(
        "playing" to (playing.kind ?: "none"),
        "out" to playing.outlet.key,
        "music" to playing.volume,
    )

    private fun calledAgain(): Boolean {
        val call = recalled ?: return false
        recalled = null
        if (stopped) return false
        woken = call
        trigger = WAKE
        return true
    }

    private fun weigh(from: Mic, pcm: ShortArray, length: Int, now: Long) {
        when (mics.switch.step) {
            MicSwitch.Step.ALONE -> compare.alone(now, WakeWatcher.loudnessOf(pcm, length))
            MicSwitch.Step.BOTH -> {
                val lively = first?.awake == true || second?.awake == true
                val spoken = lively && spokenMs(from, pcm, length) > 0
                if (from == Mic.EARPHONE) compare.earphone(now, spoken) else compare.phone(now, spoken)
            }
            else -> Unit
        }
    }

    private fun spokenMs(from: Mic, pcm: ShortArray, length: Int): Long {
        val detector = (if (from == Mic.EARPHONE) earphoneSpeech else phoneSpeech) ?: return 0
        var ms = 0L
        detector.accept(pcm, length) { if (it >= SPEECH) ms += SpeechDetector.FRAME_MS }
        return ms
    }

    private fun missed(fail: MicFail) {
        compare.reset()
        ListenLog.add(
            this,
            "mic_fail",
            "why" to fail.why.key,
            "step" to fail.step.name.lowercase(),
            "ms" to fail.tookMs,
            "times" to fail.count,
            "wait_min" to fail.waitMs / 60_000,
            "route" to mics.earphone.route.name.lowercase(),
            "sounds" to mics.earphone.sounds,
        )
    }

    private fun broken(fault: LineFault) {
        val now = SystemClock.elapsedRealtime()
        if (now - brokenSaidAt < DEAF_AGAIN_MS) return
        brokenSaidAt = now
        ListenLog.add(this, "error", "what" to "line", "kind" to fault.key, "times" to mics.revived)
    }

    private fun <T> drive(move: (MicSwitch) -> T): T {
        val result = synchronized(driving) {
            val before = mics.switch.step
            val done = move(mics.switch)
            if (mics.switch.step != before) turned(before)
            done
        }
        place()
        return result
    }

    private fun turned(before: MicSwitch.Step) {
        val step = mics.switch.step
        speaker.throughEarphoneMic = mics.switch.ready
        if (busy.get() && step == MicSwitch.Step.PHONE) talkBy = Mic.PHONE
        if (step == MicSwitch.Step.ASKING) {
            compare.reset()
            prepareSecond()
        }
        if (before == MicSwitch.Step.OFF || before == MicSwitch.Step.ALONE) first?.reset()
        if (step == MicSwitch.Step.PROVING) second?.reset()
    }

    private fun place() {
        val switch = mics.switch
        val both = switch.step == MicSwitch.Step.BOTH
        val why = switch.why
        VoiceCenter.change {
            it.copy(
                mic = switch.mic,
                both = both,
                why = why,
                retryAt = switch.retryAt,
                silenced = mics.silenced,
                mute = mics.mute(SystemClock.elapsedRealtime()),
            )
        }
        if (switch.step == MicSwitch.Step.ASKING || switch.step == MicSwitch.Step.PROVING) return
        val now = "${if (both) "both" else switch.mic.key}/${why?.key}"
        if (now == logged) return
        logged = now
        ListenLog.add(
            this,
            "mic",
            "to" to now.substringBefore('/'),
            "why" to why?.key,
            "earphone" to (VoiceCenter.state.earphoneName != null),
        )
    }

    private fun settle() {
        if (closing || bringing) return
        val now = SystemClock.elapsedRealtime()
        val look = around.look(mics.own)
        if (busy.get()) {
            if (look.inCall) {
                phoned = true
                interrupted = true
                speaker.cut()
            } else {
                again(drive { it.hold(now) })
            }
            return
        }
        if (!waiting) {
            drive { it.turn(MicWish(Mic.OFF), now) }
            release()
            main.post { if (!busy.get() && !waiting) leave() }
            return
        }
        prepare()
        hold(now)
        synchronized(driving) { mics.meet(look.earphone, now) }
        VoiceCenter.change { it.copy(earphoneName = look.earphoneName) }
        val ours = look.inCall && mics.switch.linked && !mics.switch.ready
        val seen = if (ours) look.copy(inCall = false) else look
        val bad = when {
            ours -> MicWhy.MODE
            mics.switch.ready && compare.weak -> MicWhy.WEAK_SOUND
            else -> null
        }
        val before = VoiceCenter.state
        val next = drive { it.turn(MicRule.forWaiting(seen, now), now, bad) }
        if (!VoiceCenter.state.silenced) silencedAt = NEVER else if (silencedAt == NEVER) silencedAt = now
        val blocked = silencedAt != NEVER && look.alone && now - silencedAt >= BLOCKED_MS
        VoiceCenter.change { it.copy(phase = if (it.mic == Mic.OFF) Phase.RESTING else Phase.WAITING, blocked = blocked) }
        val silent = VoiceCenter.state.silenced
        if (silent != before.silenced || blocked != before.blocked) {
            ListenLog.add(this, "silenced", "on" to silent, "alone" to blocked.takeIf { it })
        }
        check(now)
        again(
            listOfNotNull(
                next,
                MicRule.checkAgainIn(seen, now)?.plus(200),
                if (first == null || detector == null) MODEL_RETRY_MS else null,
                if (silent && look.alone && !blocked) BLOCKED_MS else null,
                LOOK_AGAIN_MS,
            ).minOrNull()
        )
    }

    private fun again(ms: Long?) {
        route.removeCallbacks(settleNow)
        if (ms != null) route.postDelayed(settleNow, ms)
    }

    private fun check(now: Long) {
        if (now - checkedAt < LOOK_AGAIN_MS - 1_000) return
        checkedAt = now
        main.post { shown() }
        Battery.note(this)
        val line = if (mics.switch.step == MicSwitch.Step.ALONE) mics.earphone else mics.phone
        val quiet = now - maxOf(line.blockAt, bornAt)
        if (mics.switch.step == MicSwitch.Step.OFF || quiet < DEAF_LINE_MS || now - deafSaidAt < DEAF_AGAIN_MS) return
        deafSaidAt = now
        ListenLog.add(this, "error", "what" to "no_blocks", "seconds" to quiet / 1_000, "refused" to line.refused)
    }

    private fun alive() {
        val now = SystemClock.elapsedRealtime()
        val span = maxOf(1L, now - countedAt)
        val phone = mics.phoneBlocks
        val earphone = mics.earphoneBlocks
        val blocks = maxOf(1L, phone - countedPhone + earphone - countedEarphone)
        val state = VoiceCenter.state
        ListenLog.add(
            this,
            "alive",
            "mic" to if (state.both) "both" else state.mic.key,
            "why" to state.why?.key,
            "net" to Net.kind(this),
            "idle" to Net.idle(this).takeIf { it },
            "lit" to power.isInteractive,
            "free" to Battery.free(this),
            "saver" to power.isPowerSaveMode.takeIf { it },
            "phone" to 100 * Ear.BLOCK_MS * (phone - countedPhone) / span,
            "earphone" to 100 * Ear.BLOCK_MS * (earphone - countedEarphone) / span,
            "hollow" to 100 * (mics.hollow - countedHollow) / blocks,
            "room" to first?.room?.roundToInt(),
            "revived" to (mics.revived - countedRevived).takeIf { it > 0 },
            "turned_down" to turnedDown,
            "rings" to ReminderScheduler.rings(this),
            "slept" to (now - SystemClock.uptimeMillis() - countedSleep) / 1_000,
            "silenced" to state.silenced.takeIf { it },
            "up_min" to (now - bornAt) / 60_000,
        )
        countSounds()
        ReminderScheduler.sync(this)
        route.postDelayed(aliveNow, ALIVE_MS)
    }

    private fun countSounds() {
        countedAt = SystemClock.elapsedRealtime()
        countedPhone = mics.phoneBlocks
        countedEarphone = mics.earphoneBlocks
        countedHollow = mics.hollow
        countedRevived = mics.revived
        turnedDown = 0
        countedSleep = countedAt - SystemClock.uptimeMillis()
    }

    private fun bring(limitMs: Long): MicWhy? {
        val until = SystemClock.elapsedRealtime() + limitMs
        bringing = true
        try {
            while (!stopped && SystemClock.elapsedRealtime() < until) {
                val now = SystemClock.elapsedRealtime()
                drive { it.turn(MicWish(Mic.EARPHONE), now) }
                if (mics.switch.ready) return null
                if (mics.switch.retryAt > now) return mics.switch.why
                SystemClock.sleep(100)
            }
            return MicWhy.NO_LINK
        } finally {
            bringing = false
        }
    }

    private fun examine(): MicTest {
        VoiceCenter.test(MicTest.LINKING)
        interrupted = false
        prepare()
        prepareSecond()
        synchronized(driving) { mics.switch.forgive() }
        val why = bring(TEST_LINK_MS)
        bringing = true
        val heard = Tally()
        val result = if (!mics.switch.ready) {
            MicTest.failed(why)
        } else {
            val both = mics.switch.step == MicSwitch.Step.BOTH
            count(heard, MicTest.SPEAK)
            if (!both && mics.switch.ready) {
                drive { it.turn(MicWish(Mic.PHONE), SystemClock.elapsedRealtime()) }
                count(heard, MicTest.SPEAK_PHONE)
            }
            MicTest.of(heard.spokenMs[Mic.EARPHONE] ?: 0, heard.spokenMs[Mic.PHONE] ?: 0)
        }
        ListenLog.add(
            this,
            "mic_test",
            "result" to result.key,
            "why" to why?.key,
            "earphone_ms" to (heard.spokenMs[Mic.EARPHONE] ?: 0),
            "phone_ms" to (heard.spokenMs[Mic.PHONE] ?: 0),
        )
        return result
    }

    private fun count(into: Tally, show: MicTest) {
        phoneSpeech?.reset()
        earphoneSpeech?.reset()
        VoiceCenter.test(show)
        tally = into
        val until = SystemClock.elapsedRealtime() + MicTest.SPEAK_MS
        while (!stopped && SystemClock.elapsedRealtime() < until) SystemClock.sleep(50)
        tally = null
    }

    private fun talk(by: String) {
        if (!busy.compareAndSet(false, true)) {
            if (by == WAKE || VoiceCenter.talking) return
            interrupted = true
            route.postDelayed({ talk(by) }, MAKE_WAY_MS)
            return
        }
        trigger = by
        if (by != WAKE) woken = null
        talker.execute {
            try {
                do converse() while (calledAgain())
            } catch (e: Exception) {
                Log.w(TAG, "voice talk", e)
                ListenLog.add(this, "error", "what" to "talk", "note" to e.javaClass.simpleName)
            } finally {
                capture = null
                feed = null
                speaker.give()
                around.speaking = false
                notices.hideTalking()
                sayings.keys.filter { it !in followed }.forEach { OrderStore.end(it) }
                sayings.clear()
                followed.clear()
                jobs.clear()
                recalled = null
                busy.set(false)
                first?.reset()
                second?.reset()
                VoiceCenter.change { it.copy(phase = Phase.WAITING, speaking = false, asking = false) }
                sendStored()
                if (waiting) settleSoon() else main.post { if (!busy.get() && !waiting) leave() }
            }
        }
    }

    private fun converse() {
        val began = SystemClock.elapsedRealtime()
        val lit = power.isInteractive
        val locked = locked()
        interrupted = false
        phoned = false
        recalled = null
        quit = AtomicBoolean(false)
        synchronized(pressing) {
            press = null
            pressable = true
        }
        talkId = UUID.randomUUID().toString()
        trace = Trace(Net.kind(this), Net.idle(this), lit)
        buzz()
        VoiceCenter.change { it.copy(phase = Phase.ANSWERING, turn = null, clip = null, note = null, limit = null, asking = false, gone = false) }
        drive { it.hold(began) }
        if (trigger == WAKE) appear(lit)
        woken?.let { call -> match.heard(call.by) { callOnly(call.sound) } }
        hold(began)
        prepare()
        speaker.warm()
        val look = around.look(mics.own)
        if (look.inCall) return
        around.speaking = true
        if (trigger != WAKE && MicRule.forTalking(look).mic == Mic.EARPHONE && mics.switch.retryAt <= began) bring(BRING_MS)
        speaker.take()
        val talk = VoiceTalk(this, trigger == WAKE)
        val outlet = speaker.outlet()
        try {
            talk.run()
        } finally {
            leftPress()?.let { left -> network.execute { carry(left, false) } }
            match.forget()
            if (trigger == WAKE && (talk.quiet || (dropped && talk.result == "nothing"))) {
                if (woken?.sure != true) calm.missed(SystemClock.elapsedRealtime())
            } else if (trace.met) {
                calm.answered()
            }
            ListenLog.add(
                this,
                "talk",
                "result" to if (phoned) "phone_call" else talk.result,
                "quiet" to talk.quiet.takeIf { it },
                "still" to trace.still.takeIf { it },
                "end" to trace.end,
                "heard_s" to trace.heardMs / 100 / 10.0,
                "answer_ms" to trace.answerMs,
                "net" to trace.net,
                "idle" to trace.idle.takeIf { it },
                "by" to trigger,
                "mic" to talkBy.key,
                "out" to outlet,
                "volume" to speaker.volume(),
                "focus" to speaker.focused,
                "lit" to lit,
                "locked" to locked,
                "card" to VoiceCenter.cardOpen,
                "learned" to VoiceProfile.learned(this),
                "voice" to percent(trace.voice),
                "match" to percent(trace.match?.match),
                "match_ms" to trace.match?.ms,
                "own" to percent(trace.match?.own),
                "asker" to percent(trace.match?.asker),
                "asker_ms" to trace.match?.askerMs,
                "seconds" to (SystemClock.elapsedRealtime() - began) / 1_000,
            )
        }
    }

    private fun percent(match: Float?): Int? = match?.let { (it * 100).roundToInt() }

    private fun appear(lit: Boolean) {
        if (VoiceCenter.cardOpen) return
        if (VoiceCenter.screenOpen) {
            main.post { VoiceTalkActivity.open(this, true) }
            return
        }
        if (!lit && mics.switch.ready) return
        val lightUp = !lit || locked()
        if (lightUp && doubtful) {
            val now = trace
            now.unseen = true
            main.postDelayed({ if (trace === now && busy.get() && !doubtful) seen(now) }, SURE_MS)
            return
        }
        if (!Assistant.chosen(this)) {
            notices.talking(lightUp)
            return
        }
        main.post { VoiceTalkActivity.open(this, true) }
        main.postDelayed({ if (busy.get() && !VoiceCenter.cardOpen) notices.talking(lightUp) }, CARD_MS)
    }

    private fun seen(now: Trace) {
        if (!now.unseen) return
        now.unseen = false
        appear(false)
    }

    private fun locked(): Boolean = (getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager).isKeyguardLocked

    private fun chosen(): Mic = when (mics.switch.step) {
        MicSwitch.Step.ALONE -> Mic.EARPHONE
        MicSwitch.Step.BOTH -> {
            val call = woken
            if (call == null || call.both || call.by == Mic.EARPHONE) Mic.EARPHONE else Mic.PHONE
        }
        else -> Mic.PHONE
    }

    override fun listen(how: Listening, waitMs: Long): Recording? {
        val (recording, loudest) = hear(how, waitMs)
        if (recording != null || stopped || talkBy != Mic.EARPHONE || loudest > DEAF) return recording
        val now = SystemClock.elapsedRealtime()
        drive { it.turn(MicWish(Mic.EARPHONE), now, MicWhy.NO_SOUND) }
        trace.end = null
        return hear(how, waitMs).first
    }

    private fun hear(how: Listening, waitMs: Long): Pair<Recording?, Double> {
        val detector = detector ?: return null to 0.0
        val id = UUID.randomUUID().toString()
        val at = System.currentTimeMillis()
        val locked = locked()
        val watching = power.isInteractive && !locked
        val sound = OrderStore.soundFile(this, id)
        talkBy = chosen()
        val began = SystemClock.elapsedRealtime()
        lateinit var taking: Capture
        val stray = if (how == Listening.CALLED) stray { taking.voiced } else null
        val call = woken?.loudness(talkBy) ?: 0.0
        val end = SpeechEnd(how, waitMs, call, stray = stray) { SystemClock.elapsedRealtime() - began }
        taking = Capture(sound, detector, end, SpeechDetector.louder(call))
        first?.reset()
        second?.reset()
        VoiceCenter.change { it.copy(phase = Phase.HEARING, asking = how == Listening.REPLY) }
        capture = taking
        try {
            taking.await({ stopped }) { settleSoon() }
        } finally {
            capture = null
            taking.close()
        }
        if (trace.end == null) {
            trace.still = around.sounding()
            trace.heardMs = SystemClock.elapsedRealtime() - began
            trace.end = if (recalled != null) "called_again" else taking.ending
        }
        if (dropped || pressed || recalled != null || taking.nothing || (stopped && taking.spokenMs < WORTH_KEEPING_MS)) {
            OrderStore.remove(this, id)
            return null to taking.loudest
        }
        val cut = phoned && !taking.finished
        val stored = StoredOrder(id, talkId, sound, OrderStore.time(at), trigger, cut, locked = locked)
        val reply = how == Listening.REPLY
        sayings[id] = Saying(stored, taking.voiced, talkBy, reply, VoiceApi.Attention(watching, speaker.onlyMine()))
        if (how.opening) OrderStore.keep(this, stored)
        return Recording(id, taking.spokenMs, cut) to taking.loudest
    }

    private fun stray(said: () -> VoicedSound): () -> Boolean? {
        val trace = trace
        val mine = VoiceProfile.of(this)?.voice
        var print: Future<FloatArray?>? = null
        return look@{
            val same = if (mine == null) {
                null
            } else {
                val measured = print ?: match.later(said()).also { print = it }
                if (!measured.isDone) return@look null
                try {
                    measured.get()?.let { VoicePrint.alike(it, mine) }
                } catch (e: Exception) {
                    null
                }
            }
            trace.voice = same
            when {
                same == null -> doubtful || around.sounding()
                same >= MINE -> false
                else -> same < NOT_MINE || doubtful || around.sounding()
            }
        }
    }

    override fun play(clip: String) {
        if (stopped) return
        VoiceCenter.change { it.copy(clip = clip) }
        speaking { speaker.play(clip) }
    }

    override fun vanish() {
        notices.hideTalking()
        VoiceCenter.change { it.copy(gone = true) }
    }

    override fun send(recording: Recording): Answer {
        val saying = sayings[recording.clientId] ?: return Answer(null)
        val app = applicationContext
        val trace = trace
        val voice = match.heard(saying.by) { saying.sound }
        val answer = think(recording, SOON_MS) { quitting, looked ->
            val own = try {
                voice?.get(OWN_MS, TimeUnit.MILLISECONDS)
            } catch (e: Exception) {
                null
            }
            if (!trace.met && own != null) trace.voice = own.match
            OrderStore.measured(app, saying.stored, own)
            VoiceApi.settled(app, VoiceApi.send(app, saying.stored, saying.now), SETTLED_MS, quitting, looked)
        }
        answer.turn?.question?.let { match.asked(it.id) }
        return answer
    }

    override fun reply(change: VoiceChange, recording: Recording): Answer {
        val saying = sayings[recording.clientId] ?: return Answer(null)
        val app = applicationContext
        val trace = trace
        val answer = think(recording, REPLY_MS) { quitting, looked ->
            val voice = match.measure(saying.sound, saying.by)
            trace.match = voice
            VoiceApi.settled(app, VoiceApi.reply(app, change.id, saying.stored, voice, saying.by, saying.now), SETTLED_MS, quitting, looked)
        }
        answer.turn?.question?.let { match.asked(it.id) }
        return answer
    }

    private fun think(recording: Recording, limitMs: Long, work: (() -> Boolean, () -> Unit) -> VoiceApi.Reply): Answer {
        VoiceCenter.change { it.copy(phase = Phase.THINKING, asking = false) }
        OrderStore.begin(recording.clientId)
        val began = SystemClock.elapsedRealtime()
        val patience = Patience(limitMs)
        val quit = quit
        val job = network.submit(Callable { work(quit::get) { patience.looked(SystemClock.elapsedRealtime() - began) } })
        jobs[recording.clientId] = Sending(job, began)
        if (!stopped && !doubtful) speaker.cue()
        var filled = false
        while (!dropped) {
            try {
                val reply = job.get(ANSWER_CHECK_MS, TimeUnit.MILLISECONDS)
                if (trace.answerMs == null) trace.answerMs = SystemClock.elapsedRealtime() - began
                if (reply.limit != null) OrderWorker.limit(this) else if (reply.turn != null) OrderWorker.answered(this)
                val limit = reply.limit ?: if (reply.signedOut) Limit(getString(R.string.voice_signed_out)) else null
                return Answer(reply.turn, reply.offline, reply.unreadable, limit = limit)
            } catch (e: TimeoutException) {
                val passed = SystemClock.elapsedRealtime() - began
                if (pressed || dropped) return Answer(null)
                if (patience.over(passed)) {
                    this.quit = AtomicBoolean(false)
                    return Answer(null, late = true)
                }
                if (!filled && !doubtful && passed >= FILL_MS) {
                    filled = true
                    play(VoiceTalk.MOMENT)
                    VoiceCenter.change { it.copy(phase = Phase.THINKING) }
                }
            } catch (e: Exception) {
                return Answer(null)
            }
        }
        return Answer(null)
    }

    override fun push(): VoiceTurn? {
        val now = synchronized(pressing) {
            if (!interrupted) speaker.take()
            press.also { press = null }
        } ?: return null
        VoiceCenter.change { it.copy(phase = Phase.THINKING, asking = false) }
        val job = network.submit(Callable { carry(now, true) })
        while (!stopped) {
            try {
                return job.get(ANSWER_CHECK_MS, TimeUnit.MILLISECONDS)
            } catch (e: TimeoutException) {
                continue
            } catch (e: Exception) {
                return null
            }
        }
        return null
    }

    private fun leftPress(): Press? = synchronized(pressing) {
        pressable = false
        press.also { press = null }
    }

    private fun carry(press: Press, listen: Boolean): VoiceTurn? {
        if (press.act == Press.Act.CANCEL) return withdraw(press.id, listen)
        val reply = VoiceApi.press(applicationContext, press, listen)
        val turn = reply.turn
        if (turn == null) {
            VoiceCenter.change { it.copy(note = reply.why ?: getString(R.string.voice_not_done), pressing = false) }
            return null
        }
        VoiceCenter.remember(turn)
        VoiceNotices(applicationContext).turn(turn, true)
        VoiceCenter.change { it.copy(turn = turn, note = null, pressing = false) }
        return turn
    }

    private fun withdraw(order: Long, listen: Boolean): VoiceTurn? {
        val after = VoiceApi.cancel(applicationContext, order)
        if (after != null) OrderReceiver.placed(applicationContext, after)
        VoiceCenter.change { it.copy(note = if (after == null) getString(R.string.voice_not_cancelled) else null, pressing = false) }
        val turn = VoiceCenter.state.turn?.takeIf { it.order?.id == order } ?: return null
        return after?.let { turn.withdrawn(it, if (listen) WITHDRAWN_MS else 0) }
    }

    override fun show(turn: VoiceTurn) {
        VoiceCenter.remember(turn)
        trace.met = true
        seen(trace)
        prefetch(turn)
        VoiceCenter.change { it.copy(turn = turn, clip = null, note = null, limit = null, phase = Phase.ANSWERING, asking = false) }
        notices.turn(turn, true)
    }

    private fun overheard(turn: VoiceTurn): Boolean = turn.private && !speaker.onlyMine()

    private fun prefetch(turn: VoiceTurn, overheard: Boolean = overheard(turn)): SpeechFeed? {
        feed = null
        if ((if (overheard) turn.aloud else turn.say) == null || turn.ofOrder || stopped) return null
        val app = applicationContext
        val into = SpeechFeed()
        feed = into
        feedOverheard = overheard
        feedAt = SystemClock.elapsedRealtime()
        network.execute { VoiceApi.speech(app, turn.id, into, if (overheard) ALOUD else null) { stopped || feed !== into } }
        return into
    }

    override fun speak(turn: VoiceTurn): Boolean {
        turn.clip?.let { play(it) }
        val say = turn.voiced ?: return !stopped
        if (stopped) return false
        if (turn.ofOrder && turn.order != null) {
            aloud(turn.order.id, say)
            return !stopped
        }
        if (overheard(turn)) {
            turn.aloud?.let { read(turn, it, true) }
            if (!stopped) keepSecret()
            return false
        }
        val heard = read(turn, say, false)
        if (heard == Speaker.Heard.LEAKED) keepSecret()
        return heard == Speaker.Heard.ALL
    }

    private fun read(turn: VoiceTurn, words: String, overheard: Boolean): Speaker.Heard {
        val secret = turn.private && !overheard
        var heard = Speaker.Heard.NONE
        speaking {
            val ready = feed?.takeIf { feedOverheard == overheard } ?: prefetch(turn, overheard)
            ready?.let { heard = speaker.play(it, feedAt + FIRST_SOUND_MS - SystemClock.elapsedRealtime(), secret) }
            if (heard == Speaker.Heard.NONE || heard == Speaker.Heard.PART) heard = speaker.readAloud(words, secret)
        }
        feed = null
        return heard
    }

    private fun keepSecret() {
        if (power.isInteractive && !locked()) {
            play(VoiceTalk.PRIVATE_SCREEN)
            return
        }
        speaking {
            if (!speaker.play(VoiceTalk.WITH_EARPHONES) && speaker.readAloud(getString(R.string.voice_with_earphones)) == Speaker.Heard.NONE) {
                speaker.play(VoiceTalk.PRIVATE_SCREEN)
            }
        }
    }

    private fun speaking(block: () -> Unit) {
        VoiceCenter.change { it.copy(speaking = true, phase = if (it.phase == Phase.HEARING) Phase.ANSWERING else it.phase) }
        try {
            block()
        } finally {
            VoiceCenter.change { it.copy(speaking = false) }
        }
    }

    override fun start(order: VoiceOrder): VoiceOrder? {
        if (order.id == leftOut) return null
        val app = applicationContext
        val waits = order.status == "need_project" && !stopped
        val answer = network.submit(Callable { VoiceApi.start(app, order.id)?.also { if (!waits && it.say != null) OrderReceiver.placed(app, it) } })
        if (!waits) return null
        return try {
            answer.get(ANSWER_MAX_MS, TimeUnit.MILLISECONDS)
        } catch (e: Exception) {
            null
        }
    }

    override fun tell(order: VoiceOrder) {
        VoiceCenter.change { it.copy(turn = it.turn?.after(order), clip = null, phase = Phase.ANSWERING) }
        VoiceCenter.state.turn?.let { notices.turn(it, true) }
        val say = order.say ?: return
        if (!stopped) aloud(order.id, say)
    }

    private fun aloud(order: Long, say: String) {
        val sound = VoiceApi.spoken(applicationContext, order)?.let { Sound.wav(it) }
        speaking { if (sound != null) speaker.play(sound) else speaker.readAloud(say) }
    }

    override fun leave(order: VoiceOrder, cut: Boolean) {
        if (order.id != leftOut) notices.leave(order, cut)
    }

    override fun unsent(change: VoiceChange) {
        val app = applicationContext
        notices.hideQuestion()
        network.execute {
            for (wait in TRY_AGAIN_MS) {
                SystemClock.sleep(wait)
                val reply = VoiceApi.press(app, Press(Press.Act.NO, change.id), false)
                if (reply.offline) continue
                val done = reply.turn ?: VoiceApi.turns(app)?.firstOrNull { it.change?.id == change.id }
                if (done?.change?.status == "done") {
                    VoiceCenter.remember(done)
                    VoiceNotices(app).turn(done, false)
                }
                break
            }
        }
    }

    override fun refuse(why: Limit, kept: Boolean) {
        val clip = if (kept) VoiceTalk.SAVED else null
        VoiceCenter.change { it.copy(turn = it.turn?.takeIf { turn -> turn.question != null }, note = why.words, limit = why, clip = clip) }
        if (!trace.lit || !power.isInteractive || locked() || !VoiceCenter.cardOpen) notices.limit(why, true)
        if (stopped) return
        speaking {
            val played = why.clip?.let { speaker.play(it) } == true
            if (!played && speaker.readAloud(why.words) == Speaker.Heard.NONE) speaker.play(VoiceTalk.SAVED)
        }
    }

    override fun keep(recording: Recording) {
        val saying = sayings[recording.clientId] ?: return
        OrderStore.keep(this, saying.stored)
        OrderStore.end(recording.clientId)
        OrderWorker.schedule(this)
    }

    override fun follow(recording: Recording) {
        val saying = sayings[recording.clientId] ?: return
        val sending = jobs[recording.clientId] ?: return
        val app = applicationContext
        followed.add(recording.clientId)
        if (!saying.reply) OrderStore.keep(this, saying.stored)
        if (!waiting) OrderWorker.schedule(this, 0)
        network.execute {
            val reply = try {
                sending.job.get()
            } catch (e: Exception) {
                null
            }
            val turn = reply?.turn?.takeIf { !it.pending }
            ListenLog.late(app, "late", reply, SystemClock.elapsedRealtime() - sending.at)
            if (reply?.limit != null) {
                OrderWorker.limit(app)
                VoiceNotices(app).limit(reply.limit, false)
            } else if (turn != null) {
                OrderWorker.answered(app)
            }
            if (turn != null && turn.misheard && saying.stored.trigger == WAKE) {
                calm.missed(SystemClock.elapsedRealtime())
            } else if (turn != null) {
                VoiceCenter.remember(turn)
                VoiceNotices(app).late(turn, recording.cut)
            }
            if (turn != null || reply?.unreadable == true || saying.reply) OrderStore.remove(app, recording.clientId)
            OrderStore.end(recording.clientId)
            if (OrderStore.waiting(app).isNotEmpty()) OrderWorker.schedule(app)
        }
    }

    override fun drop(recording: Recording) {
        OrderStore.remove(this, recording.clientId)
        OrderStore.end(recording.clientId)
    }

    override fun forget(recording: Recording) {
        drop(recording)
        val app = applicationContext
        network.execute {
            for (wait in TRY_AGAIN_MS) {
                SystemClock.sleep(wait)
                val reply = VoiceApi.forget(app, recording.clientId)
                if (reply.code !in 200..299) continue
                reply.turn?.takeIf { it.say != null }?.let { announce(it) }
                break
            }
        }
    }

    private fun announce(turn: VoiceTurn) {
        VoiceCenter.remember(turn)
        VoiceNotices(applicationContext).turn(turn, true)
        later {
            prefetch(turn)
            speak(turn)
        }
    }

    private fun later(words: () -> Unit) {
        try {
            talker.execute { tell(words) }
        } catch (e: RejectedExecutionException) {
            return
        }
    }

    private fun tell(words: () -> Unit) {
        if (!busy.compareAndSet(false, true)) return
        try {
            interrupted = false
            quit = AtomicBoolean(false)
            around.speaking = true
            speaker.take()
            words()
        } catch (e: Exception) {
            Log.w(TAG, "voice tell", e)
        } finally {
            speaker.give()
            around.speaking = false
            busy.set(false)
            settleSoon()
        }
    }

    private fun shown() {
        val state = VoiceCenter.state
        if (closing || state.phase == Phase.OFF) return
        val now = MicWords.of(state, SystemClock.elapsedRealtime())
        if (now == words) return
        words = now
        notices.update(state)
    }

    private fun buzz() {
        val vibrator = getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
        val attributes = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ASSISTANT).build()
        vibrator.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 60, 80, 60), -1), attributes)
    }

    private fun foreground(): Boolean {
        val type = if (Build.VERSION.SDK_INT >= 30) ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE else 0
        return try {
            if (!VoiceCenter.micAllowed(this)) return false
            ServiceCompat.startForeground(this, VoiceNotices.LISTENING_ID, notices.listening(VoiceCenter.state), type)
            true
        } catch (e: Exception) {
            Log.w(TAG, "voice foreground", e)
            false
        }
    }

    private fun leave() {
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf(lastStart)
    }

    private fun hold(now: Long) {
        if (wake.isHeld && now - wakeHeldAt < WAKE_LOCK_MS / 4) return
        wakeHeldAt = now
        wake.acquire(WAKE_LOCK_MS)
    }

    private fun release() {
        if (wake.isHeld) wake.release()
    }

    companion object {
        const val WAKE = "wake"
        const val BUTTON = "button"
        const val ASSIST = "assist"
        const val ACTION_TALK = "com.honestfamily.dashboard.voice.TALK"
        const val ACTION_LEARN = "com.honestfamily.dashboard.voice.LEARN"
        const val ACTION_OFF = "com.honestfamily.dashboard.voice.OFF"
        const val EXTRA_TRIGGER = "trigger"
        private const val EXTRA_BY = "by"
        private const val TAG = "HonestVoice"
        private const val SPEECH_MODEL = "voice/speech.onnx"
        private const val PRINT_MODEL = "voice/print/voiceprint.onnx"
        private const val SPEECH = 0.5f
        private const val SOON_MS = 7_000L
        private const val OWN_MS = 1_500L
        private const val REPLY_MS = 12_000L
        private const val FILL_MS = 3_500L
        private const val FIRST_SOUND_MS = 4_000L
        private const val SETTLED_MS = 3 * 60_000L
        private const val ANSWER_MAX_MS = 30_000L
        private const val WITHDRAWN_MS = 5_000L
        private const val ALOUD = "aloud"
        private const val HEARD = 0.36f
        private const val SURE = 0.7f
        private const val NEARLY = 0.1f
        private const val ANSWER_CHECK_MS = 60L
        private const val WORTH_KEEPING_MS = 1_000L
        private const val DEAF = 2.0
        private const val BOTH_HEAR_MS = 1_200L
        private const val CARD_MS = 800L
        private const val SURE_MS = 400L
        private const val CALL_SAMPLES = 16_000 * 16 / 10
        private const val MINE = 0.5f
        private const val NOT_MINE = 0.3f
        private const val PRACTICE_GAP_MS = 1_500L
        private const val BRING_MS = 6_500L
        private const val TEST_LINK_MS = 9_000L
        private const val READ_WAIT_MS = 15_000L
        private const val MAKE_WAY_MS = 200L
        private const val NOTE_MS = 1_300L
        private const val MODEL_RETRY_MS = 5_000L
        private const val LOOK_AGAIN_MS = 60_000L
        private const val ALIVE_MS = 60 * 60_000L
        private const val DEAF_LINE_MS = 10_000L
        private const val DEAF_AGAIN_MS = 10 * 60_000L
        private const val BLOCKED_MS = 2_000L
        private const val NEVER = -1L
        private const val WAKE_LOCK_MS = 12 * 60 * 60 * 1000L
        private val TRY_AGAIN_MS = longArrayOf(0L, 3_000L, 15_000L, 40_000L)
        private val network = Executors.newCachedThreadPool()

        @Volatile
        var running: VoiceService? = null
            private set

        fun wakeUp(context: Context, by: String = "app"): Boolean {
            if (!VoicePrefs.on(context)) return false
            return begin(context, Intent(context, VoiceService::class.java).putExtra(EXTRA_BY, by))
        }

        fun practise(context: Context): Boolean = begin(context, Intent(context, VoiceService::class.java))

        fun learn(context: Context): Boolean = begin(context, Intent(context, VoiceService::class.java).setAction(ACTION_LEARN))

        fun talk(context: Context, trigger: String): Boolean = begin(
            context,
            Intent(context, VoiceService::class.java).setAction(ACTION_TALK).putExtra(EXTRA_TRIGGER, trigger)
        )

        private fun begin(context: Context, intent: Intent): Boolean = try {
            if (VoiceCenter.micAllowed(context)) {
                ContextCompat.startForegroundService(context, intent)
                true
            } else {
                false
            }
        } catch (e: Exception) {
            Log.w(TAG, "voice start", e)
            false
        }
    }
}
