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
import com.honestfamily.dashboard.timer.TimerCenter
import java.util.UUID
import java.util.concurrent.Callable
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.Future
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException
import java.util.concurrent.atomic.AtomicBoolean

class VoiceService : Service(), TalkHost {
    private class Saying(val stored: StoredOrder, val sound: VoicedSound, val reply: Boolean)

    private class Heard(val by: Mic, val at: Long) {
        @Volatile var both = false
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
    private val models = Any()
    private val driving = Any()
    private lateinit var mics: Mics
    private lateinit var around: Around
    private lateinit var speaker: Speaker
    private lateinit var notices: VoiceNotices
    private lateinit var power: PowerManager
    private lateinit var wake: PowerManager.WakeLock
    private val compare = MicCompare()
    private val match = VoiceMatch(measurer) { voicePrint() }
    private val busy = AtomicBoolean(false)
    private val settleNow = Runnable { settle() }
    private val aliveNow = Runnable { alive() }
    private val timerChanged: () -> Unit = { settleSoon() }
    private val stateChanged: () -> Unit = { main.post { shown() } }
    private val sayings = ConcurrentHashMap<String, Saying>()
    private val jobs = ConcurrentHashMap<String, Future<VoiceApi.Reply>>()
    private val followed = ConcurrentHashMap.newKeySet<String>()
    private var words: String? = null
    private var feedAt = 0L
    private var trigger = WAKE
    private var talkId = ""
    private var lastStart = 0
    private var logged = ""
    private var wakeHeldAt = 0L
    private var bornAt = 0L
    private var countedAt = 0L
    private var countedPhone = 0L
    private var countedEarphone = 0L
    private var countedHollow = 0L
    private var countedSleep = 0L
    private var deafSaidAt = 0L
    private var checkedAt = 0L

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
    @Volatile private var bringing = false
    @Volatile private var interrupted = false
    @Volatile private var phoned = false
    @Volatile private var quit = AtomicBoolean(false)
    @Volatile private var closing = false

    override val stopped: Boolean get() = interrupted || closing

    override val dropped: Boolean get() = quit.get()

    override val called: Boolean get() = phoned

    private val waiting: Boolean get() = VoicePrefs.on(this) || VoiceCenter.practising

    override fun onCreate() {
        super.onCreate()
        routing.start()
        route = Handler(routing.looper)
        mics = Mics(this, ::sound, ::missed) { settleSoon() }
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
        if (intent?.action == ACTION_TALK) talk(intent.getStringExtra(EXTRA_TRIGGER) ?: BUTTON) else settleSoon()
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
        VoiceCenter.change { VoiceState() }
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

    private fun by(intent: Intent?): String = when {
        intent == null -> "sticky"
        intent.action == ACTION_TALK -> "talk"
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
                if (first == null && waiting) first = WakeModel.load(this)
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

    private fun voicePrint(): VoicePrint? = try {
        VoicePrint(asset(PRINT_MODEL))
    } catch (e: Exception) {
        null
    }

    private fun sound(from: Mic, pcm: ShortArray, length: Int) {
        val taking = capture
        if (taking != null) {
            if (from != talkBy) return
            taking.take(pcm, length)
            VoiceCenter.loudness = taking.level
            return
        }
        val counting = tally
        if (counting != null) {
            counting.add(from, spokenMs(from, pcm, length))
            VoiceCenter.loudness = WakeWatcher.loudnessOf(pcm, length)
            return
        }
        val now = SystemClock.elapsedRealtime()
        val watcher = if (from == Mic.EARPHONE) second else first
        if (busy.get()) {
            val call = woken ?: return
            if (now - call.at > BOTH_HEAR_MS) return
            if (from != call.by && watcher?.accept(pcm, length) == true) {
                call.both = true
                if (from == Mic.EARPHONE) compare.earphoneHeardCall(now)
            }
            weigh(from, pcm, length, now)
            return
        }
        if (mics.silenced != VoiceCenter.state.silenced) settleSoon()
        if (watcher == null) return
        val heard = watcher.accept(pcm, length)
        if (from == Mic.PHONE || mics.switch.step == MicSwitch.Step.ALONE) {
            VoiceCenter.score = watcher.score
            VoiceCenter.loudness = watcher.loudness
        }
        weigh(from, pcm, length, now)
        if (heard) woke(from, now, watcher.score)
    }

    private fun woke(from: Mic, now: Long, score: Float) {
        if (VoiceCenter.practising) {
            if (now - (woken?.at ?: 0) < PRACTICE_GAP_MS) return
            woken = Heard(from, now)
            buzz()
            VoiceCenter.heard()
            return
        }
        if (busy.get()) return
<<<<<<< HEAD
        val watcher = watcher ?: return
        val heard = watcher.accept(pcm, length)
        trace(watcher, pcm, length, heard)
        VoiceCenter.score = watcher.score
        VoiceCenter.loudness = watcher.loudness
        if (mic == Mic.EARPHONE && watcher.loudness == 0.0) deafBlocks++ else deafBlocks = 0
        if (deafBlocks == DEAF_BLOCKS) earphoneLost()
        if (ear.silenced != VoiceCenter.state.silenced) VoiceCenter.change { it.copy(silenced = ear.silenced) }
        if (!heard) return
        if (VoiceCenter.practising) {
            buzz()
            VoiceCenter.heard()
        } else {
            talk(WAKE)
        }
    }

    private var traceBlocks = 0
    private var tracePeak = 0f
    private var traceLoud = 0.0

    private val traceSound = ShortArray(16_000 * 5)
    private var traceAt = 0L
    private var traceLoudAt = -1L

    private fun trace(watcher: WakeWatcher, pcm: ShortArray, length: Int, heard: Boolean) {
        for (i in 0 until length) traceSound[((traceAt + i) % traceSound.size).toInt()] = pcm[i]
        traceAt += length
        if (watcher.loudness > 500) traceLoudAt = traceAt
        if (heard) {
            traceLoudAt = -1
            Log.d("HonestTrace", "heard")
        }
        if (traceLoudAt > 0 && traceAt - traceLoudAt > 16_000 * 3 / 2) {
            traceLoudAt = -1
            val bytes = ByteArray(traceSound.size * 2)
            for (i in traceSound.indices) {
                val v = traceSound[((traceAt + i) % traceSound.size).toInt()].toInt()
                bytes[i * 2] = v.toByte()
                bytes[i * 2 + 1] = (v shr 8).toByte()
            }
            val file = java.io.File(getExternalFilesDir("missed"), "${System.currentTimeMillis()}.pcm")
            file.writeBytes(bytes)
            Log.d("HonestTrace", "missed ${file.name}")
        }
        tracePeak = maxOf(tracePeak, watcher.score)
        traceLoud = maxOf(traceLoud, watcher.loudness)
        if (++traceBlocks % 12 != 0) return
        Log.d("HonestTrace", "mic=$mic silenced=${ear.silenced} loud=${traceLoud.toInt()} score=${(tracePeak * 100).toInt()}")
        tracePeak = 0f
        traceLoud = 0.0
=======
        woken = Heard(from, now)
        if (from == Mic.EARPHONE) compare.earphoneHeardCall(now) else if (mics.switch.step == MicSwitch.Step.BOTH) compare.phoneHeardCall(now)
        ListenLog.add(
            this,
            "wake",
            "mic" to from.key,
            "both" to (mics.switch.step == MicSwitch.Step.BOTH),
            "score" to (score * 100).toInt(),
            "lit" to power.isInteractive,
            "locked" to locked(),
        )
        talk(WAKE)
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
            it.copy(mic = switch.mic, both = both, why = why, retryAt = switch.retryAt, silenced = mics.silenced)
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
        val silent = VoiceCenter.state.silenced
        val next = drive { it.turn(MicRule.forWaiting(seen, now), now, bad) }
        VoiceCenter.change { it.copy(phase = if (it.mic == Mic.OFF) Phase.RESTING else Phase.WAITING) }
        if (VoiceCenter.state.silenced != silent) ListenLog.add(this, "silenced", "on" to !silent)
        check(now)
        again(
            listOfNotNull(
                next,
                MicRule.checkAgainIn(seen, now)?.plus(200),
                if (first == null || detector == null) MODEL_RETRY_MS else null,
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
            "lit" to power.isInteractive,
            "free" to Battery.free(this),
            "saver" to power.isPowerSaveMode,
            "phone" to 100 * Ear.BLOCK_MS * (phone - countedPhone) / span,
            "earphone" to 100 * Ear.BLOCK_MS * (earphone - countedEarphone) / span,
            "hollow" to 100 * (mics.hollow - countedHollow) / blocks,
            "slept" to (now - SystemClock.uptimeMillis() - countedSleep) / 1_000,
            "up_min" to (now - bornAt) / 60_000,
            "silenced" to state.silenced,
        )
        countSounds()
        route.postDelayed(aliveNow, ALIVE_MS)
    }

    private fun countSounds() {
        countedAt = SystemClock.elapsedRealtime()
        countedPhone = mics.phoneBlocks
        countedEarphone = mics.earphoneBlocks
        countedHollow = mics.hollow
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
        while (!closing && SystemClock.elapsedRealtime() < until) SystemClock.sleep(50)
        tally = null
>>>>>>> work2919
    }

    private fun talk(by: String) {
        if (!busy.compareAndSet(false, true)) return
        trigger = by
        if (by != WAKE) woken = null
        talker.execute {
            try {
                converse()
            } catch (e: Exception) {
                Log.w(TAG, "voice talk", e)
                ListenLog.add(this, "error", "what" to "talk", "note" to e.javaClass.simpleName)
            } finally {
                capture = null
                feed = null
                speaker.give()
                around.speaking = false
                notices.hideTalking()
                match.forget()
                sayings.keys.filter { it !in followed }.forEach { OrderStore.end(it) }
                sayings.clear()
                followed.clear()
                jobs.clear()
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
        quit = AtomicBoolean(false)
        talkId = UUID.randomUUID().toString()
        buzz()
        VoiceCenter.change { it.copy(phase = Phase.ANSWERING, turn = null, clip = null, note = null, asking = false) }
        drive { it.hold(began) }
        if (trigger == WAKE) appear(lit)
        hold(began)
        prepare()
        speaker.warm()
        val look = around.look(mics.own)
        if (look.inCall) return
        around.speaking = true
        if (trigger != WAKE && MicRule.forTalking(look).mic == Mic.EARPHONE && mics.switch.retryAt <= began) bring(BRING_MS)
        speaker.take()
        val talk = VoiceTalk(this)
        val outlet = speaker.outlet()
        try {
            talk.run()
        } finally {
            ListenLog.add(
                this,
                "talk",
                "result" to if (phoned) "phone_call" else talk.result,
                "by" to trigger,
                "mic" to talkBy.key,
                "out" to outlet,
                "volume" to speaker.volume(),
                "focus" to speaker.focused,
                "lit" to lit,
                "locked" to locked,
                "card" to VoiceCenter.cardOpen,
                "seconds" to (SystemClock.elapsedRealtime() - began) / 1_000,
            )
        }
    }

    private fun appear(lit: Boolean) {
        if (VoiceCenter.cardOpen) return
        if (VoiceCenter.screenOpen) {
            main.post { VoiceTalkActivity.open(this, true) }
            return
        }
        if (!lit && mics.switch.ready) return
        val lightUp = !lit || locked()
        if (!Assistant.chosen(this)) {
            notices.talking(lightUp)
            return
        }
        main.post { VoiceTalkActivity.open(this, true) }
        main.postDelayed({ if (busy.get() && !VoiceCenter.cardOpen) notices.talking(lightUp) }, CARD_MS)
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
        return hear(how, waitMs).first
    }

    private fun hear(how: Listening, waitMs: Long): Pair<Recording?, Double> {
        val detector = detector ?: return null to 0.0
        val id = UUID.randomUUID().toString()
        val at = System.currentTimeMillis()
        val sound = OrderStore.soundFile(this, id)
        val taking = Capture(sound, detector, SpeechEnd(how, waitMs))
        talkBy = chosen()
        VoiceCenter.change { it.copy(phase = Phase.HEARING, asking = how == Listening.REPLY) }
        capture = taking
        try {
            taking.await({ stopped }) { settleSoon() }
        } finally {
            capture = null
            taking.close()
        }
        if (dropped || taking.nothing || (stopped && taking.spokenMs < WORTH_KEEPING_MS)) {
            OrderStore.remove(this, id)
            return null to taking.loudest
        }
        val cut = phoned && !taking.finished
        val stored = StoredOrder(id, talkId, sound, OrderStore.time(at), trigger, cut)
        val reply = how == Listening.REPLY
        sayings[id] = Saying(stored, taking.voiced, reply)
        if (how == Listening.FIRST) OrderStore.keep(this, stored)
        if (!reply) match.learn(taking.voiced, talkBy)
        return Recording(id, taking.spokenMs, cut) to taking.loudest
    }

    override fun play(clip: String) {
        if (stopped) return
        VoiceCenter.change { it.copy(clip = clip) }
        speaking { speaker.play(clip) }
    }

    override fun send(recording: Recording): Answer {
        val stored = sayings[recording.clientId]?.stored ?: return Answer(null)
        val app = applicationContext
        return think(recording, SOON_MS) { VoiceApi.settled(app, VoiceApi.send(app, stored), SETTLED_MS) }
    }

    override fun reply(change: VoiceChange, recording: Recording): Answer {
        val saying = sayings[recording.clientId] ?: return Answer(null)
        val mic = talkBy
        val app = applicationContext
        return think(recording, REPLY_MS) {
            val voice = match.measure(saying.sound, mic)
            VoiceApi.settled(app, VoiceApi.reply(app, change.id, saying.stored, voice, mic), SETTLED_MS)
        }
    }

    private fun think(recording: Recording, limitMs: Long, work: () -> VoiceApi.Reply): Answer {
        VoiceCenter.change { it.copy(phase = Phase.THINKING, asking = false) }
        OrderStore.begin(recording.clientId)
        val job = network.submit(Callable { work() })
        jobs[recording.clientId] = job
        val began = SystemClock.elapsedRealtime()
        if (!stopped) speaker.cue()
        var filled = false
        while (!dropped) {
            try {
                val reply = job.get(ANSWER_CHECK_MS, TimeUnit.MILLISECONDS)
                if (reply.limit != null) OrderWorker.limit(this) else if (reply.turn != null) VoicePrefs.setLimitedUntil(this, 0)
                return Answer(reply.turn, reply.offline, reply.unreadable, limit = reply.limit)
            } catch (e: TimeoutException) {
                val passed = SystemClock.elapsedRealtime() - began
                if (passed >= limitMs) return Answer(null, late = true)
                if (!filled && passed >= FILL_MS) {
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

    override fun show(turn: VoiceTurn) {
        VoiceCenter.remember(turn)
        if (turn.question != null) match.prepare()
        prefetch(turn)
        VoiceCenter.change { it.copy(turn = turn, clip = null, note = null, phase = Phase.ANSWERING, asking = false) }
        notices.turn(turn, true)
    }

    private fun prefetch(turn: VoiceTurn) {
        feed = null
        if (turn.say == null || stopped || (turn.private && !speaker.onlyMine())) return
        val app = applicationContext
        val into = SpeechFeed()
        feed = into
        feedAt = SystemClock.elapsedRealtime()
        network.execute { VoiceApi.speech(app, turn.id, into) { stopped || feed !== into } }
    }

    override fun speak(turn: VoiceTurn): Boolean {
        turn.clip?.let { play(it) }
        val say = turn.say ?: return !stopped
        if (stopped) return false
        if (turn.private && !speaker.onlyMine()) {
            play(VoiceTalk.PRIVATE_SCREEN)
            return false
        }
        var heard = Speaker.Heard.NONE
        speaking {
            feed?.let { heard = speaker.play(it, feedAt + FIRST_SOUND_MS - SystemClock.elapsedRealtime(), turn.private) }
            if (heard == Speaker.Heard.NONE || heard == Speaker.Heard.PART) heard = speaker.readAloud(say, turn.private)
        }
        feed = null
        if (heard == Speaker.Heard.LEAKED) play(VoiceTalk.PRIVATE_SCREEN)
        return heard == Speaker.Heard.ALL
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
        val app = applicationContext
        val answer = network.submit(Callable { VoiceApi.start(app, order.id) })
        if (order.status != "need_project") return null
        return try {
            answer.get(ANSWER_MAX_MS, TimeUnit.MILLISECONDS)
        } catch (e: Exception) {
            null
        }
    }

    override fun tell(order: VoiceOrder) {
        VoiceCenter.change { it.copy(turn = it.turn?.copy(order = order), clip = null, phase = Phase.ANSWERING) }
        VoiceCenter.state.turn?.let { notices.turn(it, true) }
        val say = order.say ?: return
        if (stopped) return
        val sound = VoiceApi.spoken(applicationContext, order.id)?.let { Sound.wav(it) }
        speaking { if (sound != null) speaker.play(sound) else speaker.readAloud(say) }
    }

    override fun leave(order: VoiceOrder, cut: Boolean) = notices.leave(order, cut)

    override fun unsent(change: VoiceChange) {
        val app = applicationContext
        notices.hideQuestion()
        network.execute {
            for (wait in TRY_AGAIN_MS) {
                SystemClock.sleep(wait)
                val reply = VoiceApi.decline(app, change.id)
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

    override fun refuse(why: String, kept: Boolean) {
        VoiceCenter.change { it.copy(turn = it.turn?.takeIf { turn -> turn.question != null }, note = why, clip = if (kept) VoiceTalk.SAVED else null) }
        if (stopped) return
        var heard = Speaker.Heard.NONE
        speaking { heard = speaker.readAloud(why) }
        if (heard == Speaker.Heard.NONE) speaking { speaker.play(VoiceTalk.SAVED) }
    }

    override fun keep(recording: Recording) {
        val saying = sayings[recording.clientId] ?: return
        OrderStore.keep(this, saying.stored)
        OrderStore.end(recording.clientId)
        OrderWorker.schedule(this)
    }

    override fun follow(recording: Recording) {
        val saying = sayings[recording.clientId] ?: return
        val job = jobs[recording.clientId] ?: return
        val app = applicationContext
        followed.add(recording.clientId)
        if (!saying.reply) OrderStore.keep(this, saying.stored)
        network.execute {
            val reply = try {
                job.get()
            } catch (e: Exception) {
                null
            }
            val turn = reply?.turn?.takeIf { !it.thinking }
            if (turn != null) {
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
                if (VoiceApi.forget(app, recording.clientId)) break
            }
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
        const val ACTION_OFF = "com.honestfamily.dashboard.voice.OFF"
        const val EXTRA_TRIGGER = "trigger"
        private const val EXTRA_BY = "by"
        private const val TAG = "HonestVoice"
        private const val SPEECH_MODEL = "voice/speech.onnx"
        private const val PRINT_MODEL = "voice/print/voiceprint.onnx"
        private const val SPEECH = 0.5f
        private const val SOON_MS = 7_000L
        private const val REPLY_MS = 12_000L
        private const val FILL_MS = 3_500L
        private const val FIRST_SOUND_MS = 4_000L
        private const val SETTLED_MS = 3 * 60_000L
        private const val ANSWER_MAX_MS = 30_000L
        private const val ANSWER_CHECK_MS = 60L
        private const val WORTH_KEEPING_MS = 1_000L
        private const val DEAF = 2.0
        private const val BOTH_HEAR_MS = 1_200L
        private const val CARD_MS = 800L
        private const val PRACTICE_GAP_MS = 1_500L
        private const val BRING_MS = 6_500L
        private const val TEST_LINK_MS = 9_000L
        private const val MODEL_RETRY_MS = 5_000L
        private const val LOOK_AGAIN_MS = 60_000L
        private const val ALIVE_MS = 60 * 60_000L
        private const val DEAF_LINE_MS = 10_000L
        private const val DEAF_AGAIN_MS = 10 * 60_000L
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
