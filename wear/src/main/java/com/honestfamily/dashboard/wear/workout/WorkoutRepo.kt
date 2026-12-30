package com.honestfamily.dashboard.wear.workout

import android.annotation.SuppressLint
import android.content.Context
import android.content.SharedPreferences
import android.net.ConnectivityManager
import android.net.Network
import android.os.SystemClock
import android.util.Log
import com.honestfamily.dashboard.wear.BuildConfig
import com.honestfamily.dashboard.wear.Gap
import com.honestfamily.dashboard.wear.PhoneLine
import com.honestfamily.dashboard.wear.TokenListenerService
import com.honestfamily.dashboard.wear.WatchApi
import com.honestfamily.dashboard.wear.WatchPairing
import com.honestfamily.dashboard.wear.WatchStore
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.util.UUID
import kotlin.math.abs

class WorkoutRepo private constructor(private val app: Context) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val disk = Disk(app)
    private val wire = Mutex()
    private val ready = CompletableDeferred<Unit>()
    val prefs = Prefs(app)
    val signals = Signals(app, prefs)
    private val ticker = Ticker(app, signals) { id -> scope.launch(Dispatchers.Main) { over(id) } }

    private var saved = Saved()
    private var loaded = false
    private var token: String? = null
    private var signedOut = false
    private var pairFailed = false
    private var trouble: Trouble? = null
    private var gap = Gap.INTERNET
    private var fetching = false
    private var fetchedAt = 0L
    private var job: Job? = null
    private var again = false
    private var wantFetch = false
    private var owed = false
    private var followed: String? = null
    private var retry: Job? = null
    private var tileFace: TileFace? = null
    private var tileJob: Job? = null

    private val homeState = MutableStateFlow<Home>(Home.Loading)
    private val linkState = MutableStateFlow(Link())
    private val timerState = MutableStateFlow<WorkoutTimer?>(null)
    private val cueState = MutableStateFlow<Cue?>(null)
    private val pairState = MutableStateFlow<Pair<String?, Boolean>>(null to false)

    val home: StateFlow<Home> get() = homeState
    val link: StateFlow<Link> get() = linkState
    val timer: StateFlow<WorkoutTimer?> get() = timerState
    val cue: StateFlow<Cue?> get() = cueState
    val pairCode: StateFlow<Pair<String?, Boolean>> get() = pairState

    var visible = false
        private set

    private enum class Trouble { OFFLINE, SERVER }

    private val pairing = WatchPairing(
        app,
        onCode = { publish() },
        onFailed = {
            pairFailed = true
            publish()
        },
        onPaired = { signedIn() },
    )

    private val onToken = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        if (key == WatchStore.KEY_TOKEN) scope.launch(Dispatchers.Main) { signedIn() }
    }

    init {
        PhoneLine.open(app)
        WatchStore.prefs(app).registerOnSharedPreferenceChangeListener(onToken)
        scope.launch {
            val start = withContext(Dispatchers.IO) { disk.load() }
            val now = Now.moment(app)
            val step = Flow.catchUp(start.saved.settled(now.wall, start.timer != null), start.timer, now)
            loaded = true
            put(step, now)
            if (step.timer == null && start.timer != null) disk.timer(null)
            fetchedAt = start.saved.payload?.at ?: 0
            watchNetwork()
            ready.complete(Unit)
            if (!saved.outbox.empty) kick(false)
        }
    }

    suspend fun awaitReady() = ready.await()

    fun show() {
        visible = true
        Notices.clearGo(app)
        if ((cueState.value?.until ?: 0) < SystemClock.elapsedRealtime()) clearCue()
        scope.launch {
            ready.await()
            settle()
            pairing.resume()
            if (signedOut) pairing.start()
            val old = abs(System.currentTimeMillis() - fetchedAt) > FRESH_MS
            if (old || owed || homeState.value !is Home.Work) kick(true) else if (!saved.outbox.empty) kick(false)
        }
    }

    fun hide() {
        visible = false
        pairing.pause()
        if (!saved.outbox.empty) WorkoutWork.send(app)
    }

    fun check(key: String): Boolean {
        val now = Now.moment(app)
        val step = Flow.check(saved, timerState.value, key, now) ?: return false
        ticker.touch()
        clearCue()
        put(step, now)
        WorkoutService.start(app)
        kick(false)
        if (BuildConfig.DEBUG) Log.d(TAG, "check key=$key up=${SystemClock.uptimeMillis()} took=${Now.moment(app).up - now.up}ms")
        return true
    }

    fun work(key: String): Boolean {
        val next = Flow.work(saved, key, Now.moment(app)) ?: return false
        ticker.touch()
        clearCue()
        setTimer(next)
        return true
    }

    fun putBack(key: String) {
        val doc = saved.doc ?: return
        if (doc.closed || !doc.live.isOn(key)) return
        ticker.touch()
        if (timerState.value?.let { it.rest && it.key == key } == true) setTimer(null)
        update(saved.checked(key, false, System.currentTimeMillis()))
        kick(false)
    }

    fun undo() {
        val running = timerState.value ?: return
        if (running.rest) return putBack(running.key)
        setTimer(null)
        settle()
    }

    fun skip() {
        val running = timerState.value ?: return
        if (running.rest) {
            ticker.touch()
            setTimer(null)
        } else {
            check(running.key)
        }
    }

    fun shift(seconds: Int) {
        val running = timerState.value ?: return
        setTimer(running.shifted(seconds * 1000L, Now.moment(app)))
    }

    fun weigh(block: String, value: Double) {
        if (saved.doc?.closed != false) return
        update(saved.weighed(block, value, System.currentTimeMillis()))
        kick(false)
    }

    fun remove(block: String) {
        update(saved.removed(block, System.currentTimeMillis()))
        kick(false)
    }

    fun finish(rating: String?) {
        setTimer(null)
        clearCue()
        update(saved.finished(rating, UUID.randomUUID().toString(), System.currentTimeMillis()))
        kick(false)
    }

    fun finishLate() {
        update(saved.lateFinished(UUID.randomUUID().toString()))
        kick(false)
    }

    fun dropLate() {
        update(saved.copy(late = null))
    }

    fun pull() {
        if (saved.payload?.preview == null) return
        clearCue()
        update(saved.pulled(Day.of(System.currentTimeMillis())))
        kick(false)
    }

    suspend fun add(text: String): String? {
        val doc = saved.doc ?: return null
        val hint = "무엇을 할지 말해 주세요. 예) 자유형 25m 빠르게 3세트 30초 휴식"
        val answer = wire.withLock { addOnline(doc, text) }
        if (answer != null) {
            if (answer.ok) {
                val live = ServerLive.of(answer.data)
                if (live != null) update(saved.received(live))
                return null
            }
            if (answer.code == 422 || answer.code == 400) return answer.message ?: hint
        }
        val now = System.currentTimeMillis()
        val extra = ExtraText.parse(text, now) ?: return hint
        update(saved.added(newId(), extra, now))
        kick(false)
        return null
    }

    private suspend fun addOnline(doc: Doc, text: String): WatchApi.Reply? {
        if (signedOut || trouble == Trouble.OFFLINE) return null
        val key = token ?: WatchStore.token(app) ?: return null
        if (!flush(key)) return null
        val body = JSONObject().put("date", doc.date).put("slot", doc.slot).put("text", text)
        return withContext(Dispatchers.IO) { WatchApi.post("/fitness/live/extra", key, body) }
    }

    fun retry() {
        pairFailed = false
        if (signedOut) pairing.start()
        kick(true)
        publish()
    }

    fun tryOut() = ticker.tryOut()

    fun clearCue() {
        cueState.value = null
    }

    suspend fun sync(fetch: Boolean): Boolean {
        ready.await()
        return withContext(Dispatchers.Main) { wire.withLock { pass(fetch) } || signedOut }
    }

    suspend fun follow(mark: String) {
        ready.await()
        withContext(Dispatchers.Main) {
            wire.withLock {
                if (mark != saved.payload?.mark && mark != followed) {
                    if (pass(true, quick = !visible)) followed = mark
                } else if (!saved.outbox.empty) {
                    pass(false)
                }
            }
        }
    }

    suspend fun catchUp(all: Boolean) {
        ready.await()
        if (all || owed || !saved.outbox.empty) sync(all || owed)
    }

    fun settle() {
        val next = saved.settled(System.currentTimeMillis(), timerState.value != null)
        if (next !== saved) update(next) else publish()
    }

    private fun signedIn() {
        val fresh = WatchStore.token(app) ?: return
        if (fresh == token && !signedOut) return
        token = fresh
        signedOut = false
        pairFailed = false
        pairing.stop()
        publish()
        kick(true)
    }

    private fun put(step: Step, now: Moment) {
        if (step.saved !== saved) update(step.saved)
        setTimer(step.timer)
        if (step.stopped) {
            val row = step.saved.doc?.board?.next
            cueState.value = Cue(now.wall, row, now.up + CUE_MS)
            if (!visible) {
                scope.launch {
                    delay(NOTICE_MS)
                    if (!visible) Notices.go(app, row)
                }
            }
        }
    }

    private fun over(id: Long) {
        val running = timerState.value ?: return
        if (running.id != id) return
        val now = Now.moment(app)
        if (running.left(now) > EARLY_MS) return
        put(Flow.over(saved, running, now), now)
        kick(false)
    }

    private fun setTimer(next: WorkoutTimer?) {
        if (next == null && timerState.value == null) return
        timerState.value = next
        disk.timer(next)
        ticker.set(next)
        if (next != null) WorkoutService.start(app)
    }

    private fun update(next: Saved) {
        saved = next
        disk.save(next)
        timerState.value?.let { if (!Flow.stands(next, it)) setTimer(null) }
        publish()
    }

    private fun publish() {
        homeState.value = view()
        pairState.value = pairing.code to pairFailed
        linkState.value = Link(
            waiting = saved.outbox.waiting,
            offline = trouble == Trouble.OFFLINE,
            gap = gap,
            signedOut = signedOut,
            busy = fetching,
        )
        retile()
    }

    private fun retile() {
        if (!loaded) return
        val face = TileFace.of(homeState.value, Day.of(System.currentTimeMillis()))
        if (face == tileFace) return
        tileFace = face
        tileJob?.cancel()
        tileJob = scope.launch {
            delay(TILE_MS)
            withContext(Dispatchers.Default) { WorkoutTile.refresh(app) }
        }
    }

    private fun view(): Home {
        if (!loaded) return Home.Loading
        val doc = saved.doc
        val fresh = saved.payload
        val today = Day.of(System.currentTimeMillis())
        saved.late?.let { return Home.Late(it) }
        if (doc != null && !doc.closed) return Home.Work(doc)
        val canPull = fresh?.preview != null && fresh.date == today
        if (doc != null) {
            val outcome = saved.outcome ?: Outcome(doc.date, doc.slot, doc.title)
            return Home.Done(outcome, outcome.next ?: fresh?.after(doc.date), canPull && outcome.sent)
        }
        if (signedOut) return Home.Pair(pairing.code, pairFailed)
        if (fresh == null || (fresh.date != today && !fresh.setupNeeded)) {
            return when (trouble) {
                null -> Home.Loading
                else -> Home.Trouble(trouble == Trouble.OFFLINE, fetching)
            }
        }
        if (fresh.setupNeeded) return Home.NotStarted
        if (fresh.mode == Payload.WORKOUT) return Home.Trouble(false, fetching)
        val last = fresh.done.lastOrNull()
        if (fresh.mode == Payload.DONE && last != null) {
            return Home.Done(Outcome(today, last.slot, last.title, last.lines, fresh.next, true), fresh.next, canPull)
        }
        return Home.Rest(fresh.next, canPull)
    }

    private fun kick(fetch: Boolean) {
        wantFetch = wantFetch || fetch
        if (job?.isActive == true) {
            again = true
            return
        }
        job = scope.launch {
            ready.await()
            do {
                again = false
                val ask = wantFetch
                wantFetch = false
                val ok = wire.withLock { pass(ask) }
                if (!ok && !again) break
            } while (again)
        }
    }

    private suspend fun pass(fetch: Boolean, quick: Boolean = false): Boolean {
        if (fetch) owed = true
        val ok = travel(fetch, quick)
        if (visible && trouble == Trouble.OFFLINE) gap = withContext(Dispatchers.IO) { PhoneLine.gap() }
        publish()
        if (!ok && !signedOut) {
            if (!saved.outbox.empty) WorkoutWork.send(app)
            later()
        }
        return ok
    }

    private suspend fun travel(fetch: Boolean, quick: Boolean): Boolean {
        repeat(2) {
            val key = signIn() ?: return false
            if (flush(key) && (!fetch || load(key, quick))) return true
            if (!signedOut) return false
        }
        return false
    }

    private suspend fun signIn(): String? {
        val current = token ?: WatchStore.token(app)
        if (current != null && !withContext(Dispatchers.IO) { WatchStore.refused(app, current) }) {
            token = current
            return current
        }
        withContext(Dispatchers.IO) { TokenListenerService.readSyncedToken(app) }
        val synced = WatchStore.token(app)
        if (synced != null && !WatchStore.refused(app, synced)) {
            token = synced
            signedOut = false
            return synced
        }
        token = null
        signedOut = true
        if (visible) pairing.start()
        return null
    }

    private suspend fun flush(key: String): Boolean {
        while (true) {
            val op = saved.outbox.head ?: return true
            saved = saved.copy(outbox = saved.outbox.start(op.id))
            val ok = send(op, key)
            saved = saved.copy(outbox = saved.outbox.rest())
            if (!ok) return false
        }
    }

    private suspend fun send(op: Op, key: String): Boolean = when (op) {
        is LiveOp -> {
            val body = JSONObject().put("date", op.date).put("slot", op.slot).put("device", "watch").put("state", op.state.toJson())
            val reply = withContext(Dispatchers.IO) { WatchApi.post("/fitness/live", key, body) }
            settleSent(op, reply, key) { ServerLive.of(it)?.let { live -> saved.received(live) } }
        }
        is FinishOp -> sendFinish(op, key)
        is PullOp -> {
            val at = System.currentTimeMillis()
            val reply = withContext(Dispatchers.IO) { WatchApi.post("/fitness/next", key, JSONObject()) }
            settleSent(op, reply, key) { keep(it, at) }
        }
    }

    private suspend fun sendFinish(op: FinishOp, key: String): Boolean {
        val look = withContext(Dispatchers.IO) { WatchApi.get("/fitness/live?date=${op.date}&slot=${op.slot}", key) }
        if (look.ok && ServerLive.of(look.data)?.finished == true) {
            update(saved.answered(op))
            return load(key)
        }
        if (!look.ok && !refused(look.code)) return failed(look.code, key)
        val body = JSONObject().put("date", op.date).put("slot", op.slot).put("from_live", true).put("client_id", op.clientId)
        if (op.rating != null) body.put("rating", op.rating)
        val at = System.currentTimeMillis()
        val reply = withContext(Dispatchers.IO) { WatchApi.post("/fitness/complete", key, body) }
        if (refused(reply.code)) {
            update(saved.answered(op, reply.message ?: "서버가 이 기록을 받지 않았어요."))
            return load(key)
        }
        return settleSent(op, reply, key) { keep(it, at) }
    }

    private fun settleSent(op: Op, reply: WatchApi.Reply, key: String, take: (JSONObject) -> Saved?): Boolean {
        if (reply.ok) {
            trouble = null
            saved = saved.copy(outbox = saved.outbox.sent(op.id))
            update(take(reply.data!!) ?: saved)
            return true
        }
        if (refused(reply.code)) {
            update(saved.copy(outbox = saved.outbox.sent(op.id)))
            return true
        }
        return failed(reply.code, key)
    }

    private fun refused(code: Int): Boolean = code == 400 || code == 409 || code == 413 || code == 422

    private fun failed(code: Int, key: String): Boolean {
        if (code == 401) {
            WatchStore.refuse(app, key)
            token = null
            signedOut = true
        } else {
            trouble = if (code == -1) Trouble.OFFLINE else Trouble.SERVER
        }
        return false
    }

    private suspend fun load(key: String, quick: Boolean = false): Boolean {
        owed = true
        fetching = true
        publish()
        val at = System.currentTimeMillis()
        val reply = try {
            withContext(Dispatchers.IO) { WatchApi.get("/fitness", key, quick) }
        } finally {
            fetching = false
        }
        if (!reply.ok) return failed(reply.code, key)
        trouble = null
        val next = keep(reply.data!!, at)
        if (next == null) {
            trouble = Trouble.SERVER
            return false
        }
        update(next)
        return true
    }

    private fun keep(data: JSONObject, at: Long): Saved? {
        val fresh = Payload.of(data, at) ?: return null
        disk.payload(data, at)
        fetchedAt = at
        owed = false
        return saved.received(fresh, System.currentTimeMillis(), timerState.value != null)
    }

    private fun later() {
        retry?.cancel()
        retry = scope.launch {
            delay(RETRY_MS)
            if ((visible || timerState.value != null) && (owed || trouble != null || !saved.outbox.empty)) kick(owed || homeState.value is Home.Trouble)
        }
    }

    private fun watchNetwork() {
        try {
            app.getSystemService(ConnectivityManager::class.java)
                .registerDefaultNetworkCallback(object : ConnectivityManager.NetworkCallback() {
                    override fun onAvailable(network: Network) {
                        scope.launch(Dispatchers.Main) {
                            delay(400)
                            wire.withLock { }
                            if (owed || trouble != null || !saved.outbox.empty) kick(owed || homeState.value is Home.Trouble)
                        }
                    }
                })
        } catch (e: Exception) {
        }
    }

    private fun newId(): String {
        val letters = "abcdefghijklmnopqrstuvwxyz0123456789"
        return "x_" + (1..8).map { letters.random() }.joinToString("")
    }

    companion object {
        private const val TAG = "WorkoutRepo"
        private const val FRESH_MS = 45_000L
        private const val RETRY_MS = 25_000L
        private const val CUE_MS = 3_200L
        private const val EARLY_MS = 60L
        private const val NOTICE_MS = 900L
        private const val TILE_MS = 1_500L

        @SuppressLint("StaticFieldLeak")
        @Volatile
        private var one: WorkoutRepo? = null

        val live: WorkoutRepo? get() = one

        fun get(context: Context): WorkoutRepo = one ?: synchronized(this) {
            one ?: WorkoutRepo(context.applicationContext).also { one = it }
        }
    }
}
