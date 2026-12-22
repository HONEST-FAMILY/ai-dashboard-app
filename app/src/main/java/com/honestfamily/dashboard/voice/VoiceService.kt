package com.honestfamily.dashboard.voice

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
import java.util.concurrent.Executors
import java.util.concurrent.Future
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException
import java.util.concurrent.atomic.AtomicBoolean

class VoiceService : Service(), TalkHost {
    private val main = Handler(Looper.getMainLooper())
    private val routing = HandlerThread("voice-route")
    private lateinit var route: Handler
    private val talker = Executors.newSingleThreadExecutor()
    private val models = Any()
    private lateinit var ear: Ear
    private lateinit var earphone: EarphoneMic
    private lateinit var around: Around
    private lateinit var speaker: Speaker
    private lateinit var notices: VoiceNotices
    private lateinit var wake: PowerManager.WakeLock
    private val busy = AtomicBoolean(false)
    private val settleNow = Runnable { settle() }
    private val timerChanged: () -> Unit = { settleSoon() }
    private val stateChanged: () -> Unit = { main.post { shown() } }
    private var words: VoiceState? = null
    private var speech: Future<ByteArray?>? = null
    private var trigger = WAKE
    private var lastLoudest = 0.0
    private var lastStart = 0
    private var deafBlocks = 0

    @Volatile private var watcher: WakeWatcher? = null
    @Volatile private var detector: SpeechDetector? = null
    @Volatile private var capture: Capture? = null
    @Volatile private var mic = Mic.OFF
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
        ear = Ear { pcm, length -> sound(pcm, length) }
        earphone = EarphoneMic(this) { earphoneLost() }
        around = Around(this, main, earphone) { settleSoon() }
        speaker = Speaker(this)
        notices = VoiceNotices(this)
        wake = (getSystemService(Context.POWER_SERVICE) as PowerManager)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "HonestFamily:voice")
            .apply { setReferenceCounted(false) }
        around.watch()
        TimerCenter.listen(timerChanged)
        VoiceCenter.listen(stateChanged)
        OrderStore.clean(this)
        sendStored()
        route.post { prepare() }
        running = this
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        lastStart = startId
        if (intent?.action == ACTION_OFF) {
            VoicePrefs.setOn(this, false)
            VoiceCenter.stopPractice()
            giveUp()
            leave()
            return START_NOT_STICKY
        }
        if (!foreground()) {
            if (VoicePrefs.on(this)) notices.off()
            leave()
            return START_NOT_STICKY
        }
        notices.clearOff()
        if (intent?.action == ACTION_TALK) talk(intent.getStringExtra(EXTRA_TRIGGER) ?: BUTTON) else settleSoon()
        return if (VoicePrefs.on(this)) START_STICKY else START_NOT_STICKY
    }

    override fun onDestroy() {
        closing = true
        running = null
        speaker.cut()
        TimerCenter.unlisten(timerChanged)
        VoiceCenter.unlisten(stateChanged)
        around.unwatch()
        main.removeCallbacksAndMessages(null)
        talker.shutdown()
        route.removeCallbacksAndMessages(null)
        route.post {
            val still = closeEar()
            speaker.close()
            if (still) closeModels()
            routing.quitSafely()
        }
        VoiceCenter.change { VoiceState() }
        super.onDestroy()
    }

    fun reload() {
        route.post {
            val before = watcher
            watcher = null
            before?.close()
            prepare()
        }
    }

    @Synchronized
    private fun closeEar(): Boolean {
        val still = ear.close()
        earphone.release()
        release()
        return still
    }

    private fun closeModels() = synchronized(models) {
        watcher?.close()
        watcher = null
        detector?.close()
        detector = null
    }

    private fun sendStored() {
        if (OrderStore.waiting(this).isNotEmpty()) OrderWorker.schedule(this)
    }

    private fun earphoneLost() {
        around.earphoneFailedAt = SystemClock.elapsedRealtime()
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

    private fun prepare() {
        synchronized(models) {
            if (closing) return
            try {
                if (detector == null) detector = SpeechDetector(asset("voice/speech.onnx"))
                if (watcher == null && waiting) watcher = WakeModel.load(this)
            } catch (e: Exception) {
                Log.w(TAG, "voice models", e)
            }
        }
    }

    private fun asset(name: String): ByteArray = assets.open(name).use { it.readBytes() }

    private fun sound(pcm: ShortArray, length: Int) {
        val order = capture
        if (order != null) {
            order.take(pcm, length)
            VoiceCenter.loudness = order.level
            return
        }
        if (busy.get()) return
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
    }

    private fun talk(by: String) {
        if (!busy.compareAndSet(false, true)) return
        trigger = by
        talker.execute {
            try {
                converse()
            } catch (e: Exception) {
                Log.w(TAG, "voice talk", e)
            } finally {
                capture = null
                speaker.give()
                around.speaking = false
                busy.set(false)
                watcher?.reset()
                VoiceCenter.change { it.copy(phase = Phase.WAITING, speaking = false) }
                sendStored()
                if (waiting) settleSoon() else main.post { if (!busy.get() && !waiting) leave() }
            }
        }
    }

    private fun converse() {
        interrupted = false
        phoned = false
        quit = AtomicBoolean(false)
        buzz()
        VoiceCenter.change { it.copy(phase = Phase.ANSWERING, order = null, clip = null) }
        if (VoiceCenter.screenOpen) main.post { VoiceTalkActivity.open(this) }
        hold()
        prepare()
        speaker.warm()
        val look = around.look(ear.open)
        if (look.inCall) return
        val wanted = if (trigger == WAKE && mic == Mic.EARPHONE) Mic.EARPHONE else MicRule.forTalking(look, SystemClock.elapsedRealtime())
        around.speaking = true
        use(wanted)
        speaker.take()
        VoiceTalk(this).run(trigger)
    }

    private fun settle() {
        if (closing) return
        val now = SystemClock.elapsedRealtime()
        val look = around.look(ear.open)
        if (busy.get()) {
            if (look.inCall) {
                phoned = true
                interrupted = true
                speaker.cut()
            } else if (mic == Mic.EARPHONE && (earphone.connected() == null || now - around.earphoneFailedAt < JUST_NOW_MS)) {
                use(Mic.PHONE)
            }
            return
        }
        if (!waiting) {
            use(Mic.OFF)
            main.post { if (!busy.get() && !waiting) leave() }
            return
        }
        prepare()
        use(MicRule.forWaiting(look, now))
        VoiceCenter.change { it.copy(phase = if (mic == Mic.OFF) Phase.RESTING else Phase.WAITING) }
        route.removeCallbacks(settleNow)
        val again = if (watcher == null || detector == null) MODEL_RETRY_MS else MicRule.checkAgainIn(around.look(ear.open), now)
        if (again != null) route.postDelayed(settleNow, again + 200)
    }

    @Synchronized
    private fun use(wanted: Mic) {
        if (closing) return
        var now = wanted
        when (wanted) {
            Mic.OFF -> {
                ear.close()
                earphone.release()
                release()
            }
            Mic.PHONE -> {
                hold()
                earphone.release()
                ear.open(null)
            }
            Mic.EARPHONE -> {
                hold()
                if (!ear.open) ear.open(null)
                ear.awaitWorking(EAR_START_MS)
                val from = earphone.take()
                if (from == null) {
                    around.earphoneFailedAt = SystemClock.elapsedRealtime()
                    now = Mic.PHONE
                }
                ear.open(from)
            }
        }
        if (now != mic) watcher?.reset()
        deafBlocks = 0
        mic = now
        speaker.throughEarphoneMic = now == Mic.EARPHONE
        val name = earphone.connected()?.let { EarphoneMic.nameOf(it) }
        VoiceCenter.change { it.copy(mic = now, earphoneName = name) }
    }

    override fun listen(waitMs: Long, pauseMs: Long, keep: Boolean): Recording? {
        val first = hear(waitMs, pauseMs, keep)
        if (first != null || stopped || mic != Mic.EARPHONE || lastLoudest > DEAF) return first
        around.earphoneFailedAt = SystemClock.elapsedRealtime()
        use(Mic.PHONE)
        return hear(waitMs, pauseMs, keep)
    }

    private fun hear(waitMs: Long, pauseMs: Long, keep: Boolean): Recording? {
        val detector = detector ?: return null
        val id = UUID.randomUUID().toString()
        val at = System.currentTimeMillis()
        val taking = Capture(OrderStore.soundFile(this, id), detector, SpeechEnd(waitMs, pauseMs))
        VoiceCenter.change { it.copy(phase = Phase.HEARING) }
        capture = taking
        try {
            taking.await { stopped }
        } finally {
            capture = null
            taking.close()
        }
        lastLoudest = taking.loudest
        if (dropped || taking.nothing || (stopped && taking.spokenMs < WORTH_KEEPING_MS)) {
            OrderStore.remove(this, id)
            return null
        }
        val cut = phoned && !taking.finished
        if (keep) OrderStore.keep(this, id, at, trigger, cut)
        return Recording(id, taking.spokenMs, cut)
    }

    override fun play(clip: String) {
        if (stopped) return
        VoiceCenter.change { it.copy(clip = clip) }
        speaking { speaker.play(clip) }
    }

    override fun playWhile(clip: String, work: () -> Answer): Answer {
        VoiceCenter.change { it.copy(phase = Phase.THINKING) }
        val answer = network.submit(Callable { work() })
        play(clip)
        val until = SystemClock.elapsedRealtime() + ANSWER_MAX_MS
        while (!dropped && SystemClock.elapsedRealtime() < until) {
            try {
                return answer.get(ANSWER_CHECK_MS, TimeUnit.MILLISECONDS)
            } catch (e: TimeoutException) {
                continue
            } catch (e: Exception) {
                break
            }
        }
        return Answer(null, true)
    }

    override fun read(order: VoiceOrder) {
        val say = order.say ?: return
        if (stopped) return
        val bytes = try {
            speech?.get(SPEECH_MAX_MS, TimeUnit.MILLISECONDS)
        } catch (e: Exception) {
            null
        }
        speech = null
        val sound = bytes?.let { Sound.wav(it) }
        speaking { if (sound != null) speaker.play(sound) else speaker.readAloud(say) }
    }

    private fun speaking(block: () -> Unit) {
        VoiceCenter.change { it.copy(speaking = true, phase = if (it.phase == Phase.HEARING) Phase.ANSWERING else it.phase) }
        try {
            block()
        } finally {
            VoiceCenter.change { it.copy(speaking = false) }
        }
    }

    override fun send(recording: Recording, trigger: String): Answer {
        val stored = OrderStore.waiting(this).firstOrNull { it.clientId == recording.clientId } ?: return Answer(null)
        return answer(VoiceApi.send(this, stored))
    }

    override fun follow(order: VoiceOrder, recording: Recording): Answer {
        return answer(VoiceApi.follow(this, order.id, OrderStore.soundFile(this, recording.clientId)))
    }

    private fun answer(reply: VoiceApi.Reply): Answer =
        Answer(reply.order, reply.code == VoiceApi.OFFLINE, reply.code == VoiceApi.UNREADABLE)

    override fun start(order: VoiceOrder): VoiceOrder? {
        val app = applicationContext
        val answer = network.submit(Callable { VoiceApi.start(app, order.id) })
        if (order.status != "need_project") return null
        return try {
            answer.get(ANSWER_MAX_MS, TimeUnit.MILLISECONDS)?.also { prefetch(it) }
        } catch (e: Exception) {
            null
        }
    }

    override fun later(recording: Recording) = OrderWorker.schedule(this)

    override fun drop(recording: Recording) = OrderStore.remove(this, recording.clientId)

    override fun forget(recording: Recording) {
        drop(recording)
        val app = applicationContext
        network.execute {
            for (wait in FORGET_AFTER_MS) {
                SystemClock.sleep(wait)
                if (VoiceApi.forget(app, recording.clientId)) break
            }
        }
    }

    override fun unheard(order: VoiceOrder, cut: Boolean) = notices.late(order, cut)

    override fun show(order: VoiceOrder) {
        prefetch(order)
        VoiceCenter.change { it.copy(order = order, phase = Phase.ANSWERING) }
        notices.result(order)
    }

    private fun prefetch(order: VoiceOrder) {
        val app = applicationContext
        speech = if (order.say == null) null else network.submit(Callable { VoiceApi.speech(app, order.id) })
    }

    private fun shown() {
        val state = VoiceCenter.state
        if (closing || state.phase == Phase.OFF) return
        val seen = state.copy(order = null, speaking = false, earphoneName = null, clip = null)
        if (seen == words) return
        words = seen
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

    private fun hold() = wake.acquire(WAKE_LOCK_MS)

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
        private const val TAG = "HonestVoice"
        private const val SPEECH_MAX_MS = 6_000L
        private const val ANSWER_MAX_MS = 75_000L
        private const val ANSWER_CHECK_MS = 200L
        private const val WORTH_KEEPING_MS = 1_000L
        private const val DEAF = 2.0
        private const val DEAF_BLOCKS = 30 * Ear.RATE / Ear.BLOCK
        private const val JUST_NOW_MS = 1_500L
        private val FORGET_AFTER_MS = longArrayOf(0L, 3_000L, 15_000L)
        private val network = Executors.newCachedThreadPool()
        private const val EAR_START_MS = 1_000L
        private const val MODEL_RETRY_MS = 5_000L
        private const val WAKE_LOCK_MS = 12 * 60 * 60 * 1000L

        @Volatile
        var running: VoiceService? = null
            private set

        fun wakeUp(context: Context): Boolean {
            if (!VoicePrefs.on(context)) return false
            return begin(context, Intent(context, VoiceService::class.java))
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
