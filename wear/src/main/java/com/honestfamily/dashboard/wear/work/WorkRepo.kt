package com.honestfamily.dashboard.wear.work

import android.annotation.SuppressLint
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.SharedPreferences
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import com.honestfamily.dashboard.wear.TokenListenerService
import com.honestfamily.dashboard.wear.WatchApi
import com.honestfamily.dashboard.wear.WatchPairing
import com.honestfamily.dashboard.wear.WatchStore
import com.honestfamily.dashboard.wear.workout.TileFace
import com.honestfamily.dashboard.wear.workout.text
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.util.UUID

class WorkRepo private constructor(private val app: Context) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val disk = WorkDisk(app)
    private val wire = Mutex()
    private val ready = CompletableDeferred<Unit>()
    val prefs = WorkPrefs(app)

    private var saved = WorkSaved()
    private var loaded = false
    private var token: String? = null
    private var signedOut = false
    private var pairFailed = false
    private var trouble: Trouble? = null
    private var fetching = false
    private var job: Job? = null
    private var again = false
    private var wantFetch = false
    private var retry: Job? = null
    private var looking: Job? = null
    private var pillJob: Job? = null
    private var before: WorkSaved? = null
    private var held: String? = null
    private var waitingNews: Pill? = null
    private var tileFace: TileFace? = null
    private var tileJob: Job? = null
    private var reading: Job? = null
    private val wanted = mutableSetOf<Long>()

    private val homeState = MutableStateFlow<WorkHome>(WorkHome.Loading)
    private val linkState = MutableStateFlow(WorkLink())
    private val pillState = MutableStateFlow<Pill?>(null)
    private val lostState = MutableStateFlow<List<Lost>>(emptyList())
    private val pairState = MutableStateFlow<Pair<String?, Boolean>>(null to false)
    private val textState = MutableStateFlow(WorkTexts())

    val home: StateFlow<WorkHome> get() = homeState
    val link: StateFlow<WorkLink> get() = linkState
    val pill: StateFlow<Pill?> get() = pillState
    val lost: StateFlow<List<Lost>> get() = lostState
    val pairCode: StateFlow<Pair<String?, Boolean>> get() = pairState
    val texts: StateFlow<WorkTexts> get() = textState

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
        WatchStore.prefs(app).registerOnSharedPreferenceChangeListener(onToken)
        scope.launch {
            saved = withContext(Dispatchers.IO) { disk.load() }
            textState.value = withContext(Dispatchers.IO) { disk.texts() }
            loaded = true
            publish()
            watchNetwork()
            ready.complete(Unit)
        }
    }

    suspend fun awaitReady() = ready.await()

    fun show(seen: Boolean = true) {
        visible = true
        if (seen) WorkNotices.clear(app)
        looking?.cancel()
        looking = scope.launch {
            ready.await()
            publish()
            pairing.resume()
            if (signedOut) pairing.start()
            if (old(OPEN_MS) || homeState.value !is WorkHome.Ready) kick(true) else if (!saved.box.empty) kick(false)
            while (isActive) {
                delay(LOOK_MS)
                WorkNotices.clear(app)
                publish()
                if (old(if (moving) BUSY_MS else CALM_MS)) kick(true)
            }
        }
    }

    fun hide() {
        visible = false
        looking?.cancel()
        pairing.pause()
        clearPill()
        if (!saved.box.empty) {
            kick(false)
            WorkSend.send(app)
        }
        arm()
    }

    fun look() {
        if (!visible && old(OPEN_MS)) kick(true)
    }

    fun item(id: Long): WorkItem? = (homeState.value as? WorkHome.Ready)?.lineup?.item(id)

    fun read(id: Long) {
        wanted += id
        fill()
    }

    fun done(id: Long): Boolean = act(WorkOp.DONE, id, "완료했어요") { saved, op -> saved.done(op) }

    fun place(id: Long, date: String, first: Boolean, word: String): Boolean =
        act(WorkOp.PLACE, id, word, date = date, first = first) { saved, op -> saved.placed(op, WorkDay.of(op.at)) }

    fun order(id: Long, text: String?, project: Long? = null): Boolean {
        val ok = act(WorkOp.ORDER, id, if (text == null) "AI에게 맡겼어요" else "AI에게: $text", text = text, project = project) { saved, op -> saved.ordered(op) }
        if (!ok) complain(id, name(id), GONE)
        return ok
    }

    fun add(text: String) {
        val now = System.currentTimeMillis()
        put(WorkOp(newKey(), now, WorkOp.ADD, -now, WorkDay.of(now), text = text), "추가: $text") { saved, op -> saved.added(op) }
    }

    fun reopen(id: Long) {
        if (saved.view?.done?.none { it.id == id } != false) return
        val now = System.currentTimeMillis()
        clearPill()
        update(saved.undone(WorkOp(newKey(), now, WorkOp.UNDO, id, WorkDay.of(now))))
        kick(false)
    }

    fun takeBack(key: String) {
        if (key != held) return
        before?.let { old -> saved.takenBack(key, old)?.let { update(it) } }
        clearPill()
    }

    fun clearPill() {
        pillJob?.cancel()
        pillState.value = null
        letGo()
    }

    private fun letGo() {
        val sends = held != null
        held = null
        before = null
        val news = waitingNews
        waitingNews = null
        if (news != null && visible) tell(news)
        if (sends) kick(false)
    }

    fun tellUser(text: String) {
        if (visible) news(Pill(text))
    }

    fun clearLost() {
        lostState.value = emptyList()
        WorkNotices.clearLost(app)
    }

    fun retry() {
        pairFailed = false
        if (signedOut) pairing.start()
        kick(true)
        publish()
    }

    suspend fun sync(fetch: Boolean): Boolean {
        ready.await()
        return withContext(Dispatchers.Main) { wire.withLock { pass(fetch) } || signedOut }
    }

    fun arm() {
        if (saved.board == null) return
        val now = System.currentTimeMillis()
        val notices = prefs.options.value.notice && WorkNotices.allowed(app) && !signedOut
        WorkAlarm.set(app, WorkBeat.next(saved.view, now, cellular(), saved.lastAct, notices, bucket()))
    }

    private val moving: Boolean get() = saved.view?.items?.any { it.ai?.moving == true } == true

    private fun old(limit: Long): Boolean = System.currentTimeMillis() - saved.fetchedAt !in 0 until limit

    private fun act(
        type: String,
        id: Long,
        word: String,
        date: String? = null,
        first: Boolean = false,
        text: String? = null,
        project: Long? = null,
        keep: (WorkSaved, WorkOp) -> WorkSaved,
    ): Boolean {
        val item = saved.view?.items?.find { it.id == id }
        if (item == null || item.waiting) return false
        put(WorkOp(newKey(), System.currentTimeMillis(), type, id, date, first, text, project), word, keep)
        return true
    }

    private fun put(op: WorkOp, word: String, keep: (WorkSaved, WorkOp) -> WorkSaved) {
        val old = saved
        val news = waitingNews
        waitingNews = null
        clearPill()
        if (visible) {
            before = old
            held = op.key
            waitingNews = news
            tell(Pill(word, key = op.key))
        }
        update(keep(saved, op))
        kick(false)
    }

    private fun tell(next: Pill) {
        pillJob?.cancel()
        pillState.value = next.copy(until = System.currentTimeMillis() + PILL_MS)
        pillJob = scope.launch {
            delay(PILL_MS)
            pillState.value = null
            delay(LEAVE_MS)
            letGo()
        }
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

    private fun update(next: WorkSaved) {
        saved = next
        disk.save(next)
        publish()
    }

    private fun publish() {
        homeState.value = view()
        pairState.value = pairing.code to pairFailed
        linkState.value = WorkLink(
            waiting = !saved.box.empty,
            offline = trouble == Trouble.OFFLINE,
            signedOut = signedOut,
            busy = fetching,
            fetchedAt = saved.fetchedAt,
        )
        retile()
    }

    private fun retile() {
        if (!loaded) return
        val face = WorkFace.of(homeState.value)
        if (face == tileFace) return
        tileFace = face
        tileJob?.cancel()
        tileJob = scope.launch {
            delay(TILE_MS)
            withContext(Dispatchers.Default) { WorkTile.refresh(app) }
        }
    }

    fun settle() = publish()

    private fun view(): WorkHome {
        if (!loaded) return WorkHome.Loading
        val now = System.currentTimeMillis()
        val board = saved.view
        if (board != null) return WorkHome.Ready(Lineup.of(board, saved.pins, saved.later, now), board.projects, now)
        if (signedOut) return WorkHome.Pair(pairing.code, pairFailed)
        return when (trouble) {
            null -> WorkHome.Loading
            else -> WorkHome.Trouble(trouble == Trouble.OFFLINE, fetching)
        }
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
                if (!ok) break
            } while (again)
        }
    }

    private suspend fun pass(fetch: Boolean): Boolean {
        val ok = travel(fetch)
        publish()
        if (ok) fill()
        if (!ok && !signedOut) {
            if (!saved.box.empty) WorkSend.send(app)
            later()
        }
        arm()
        return ok
    }

    private suspend fun travel(fetch: Boolean): Boolean {
        repeat(2) {
            val key = signIn() ?: return false
            if (flush(key) && (!fetch || load(key))) return true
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
            val op = saved.box.head ?: return true
            if (op.key == held) return true
            if (!op.tried) {
                saved = saved.copy(box = saved.box.tried(op.key))
                disk.save(saved)
            }
            if (!send(op, key)) return false
        }
    }

    private suspend fun send(op: WorkOp, key: String): Boolean {
        val at = System.currentTimeMillis()
        val reply = withContext(Dispatchers.IO) { WatchApi.post(PATH, key, op.toJson()) }
        if (reply.ok) {
            trouble = null
            saved = saved.copy(box = saved.box.sent(op.key))
            keep(reply.data!!, at)
            reply.data.text("said")?.let { if (visible && !it.startsWith(STARTED)) news(Pill(it)) }
            return true
        }
        if (refused(reply.code)) {
            val title = op.text.takeIf { op.type == WorkOp.ADD } ?: name(op.id)
            update(saved.copy(box = saved.box.sent(op.key)))
            complain(op.id, title, reply.message ?: "서버가 받지 않았어요. 폰에서 해 주세요.")
            return load(key)
        }
        return failed(reply.code, key)
    }

    private fun fill() {
        if (reading?.isActive == true) return
        reading = scope.launch {
            ready.await()
            val asked = mutableSetOf<Long>()
            while (true) {
                val board = saved.board ?: break
                val ids = textState.value.missing(board, wanted).filter { it !in asked }.take(WorkTexts.MOST)
                val key = token ?: WatchStore.token(app)
                if (ids.isEmpty() || key == null || signedOut) break
                asked += ids
                val reply = withContext(Dispatchers.IO) { WatchApi.get(TEXTS + ids.joinToString("&") { "ids[]=$it" }, key) }
                if (!reply.ok) {
                    textState.value = textState.value.copy(failed = true)
                    break
                }
                textState.value = textState.value.with(WorkTexts.list(reply.data), saved.board ?: board)
                disk.texts(textState.value)
            }
        }
    }

    private fun name(id: Long): String =
        saved.board?.items?.find { it.id == id }?.let { WorkText.named(it.project, it.title) }
            ?: saved.view?.done?.find { it.id == id }?.let { WorkText.named(it.project, it.title) }
            ?: "업무"

    private fun complain(id: Long, title: String, why: String) {
        lostState.value = lostState.value.filter { it.title != title } + Lost(title, why)
        if (!visible) WorkNotices.lost(app, id, title, why, WorkNews.quiet(System.currentTimeMillis(), saved.lastAct))
    }

    private fun refused(code: Int): Boolean = code == 400 || code == 403 || code == 404 || code == 409 || code == 413 || code == 422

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

    private suspend fun load(key: String): Boolean {
        fetching = true
        publish()
        val at = System.currentTimeMillis()
        val reply = try {
            withContext(Dispatchers.IO) { WatchApi.get(PATH, key) }
        } finally {
            fetching = false
        }
        if (!reply.ok) return failed(reply.code, key)
        if (!keep(reply.data!!, at)) {
            trouble = Trouble.SERVER
            return false
        }
        trouble = null
        return true
    }

    private fun keep(data: JSONObject, at: Long): Boolean {
        val fresh = WorkBoard.of(data) ?: return false
        disk.board(fresh, at)
        val ended = WorkNews.of(fresh, saved.heard, at)
        update(saved.received(fresh, at).copy(heard = WorkNews.heard(fresh, saved.heard)))
        WorkNotices.keep(app, fresh.items.filter { WorkNews.mark(it) != null }.map { it.id }.toSet())
        val news = ended.filter { item -> saved.view?.items?.any { it.id == item.id && it.ai?.busy != true } == true }
        if (news.isEmpty() || !prefs.options.value.notice) return true
        if (visible) {
            if (news.any { it.ai?.told != true }) WorkBuzz.news(app)
            val first = news.first()
            news(Pill("${WorkText.ended(first.ai!!).text}\n${WorkText.named(first.project, first.title)}", item = first.id))
        } else {
            WorkNotices.ended(app, news, WorkNews.quiet(at, saved.lastAct))
        }
        return true
    }

    private fun news(next: Pill) {
        if (held != null) waitingNews = next else tell(next)
    }

    private fun later() {
        retry?.cancel()
        retry = scope.launch {
            delay(RETRY_MS)
            if (visible && (trouble != null || !saved.box.empty)) kick(true)
        }
    }

    private fun watchNetwork() {
        try {
            app.getSystemService(ConnectivityManager::class.java)
                .registerDefaultNetworkCallback(object : ConnectivityManager.NetworkCallback() {
                    override fun onAvailable(network: Network) {
                        scope.launch(Dispatchers.Main) {
                            delay(400)
                            if (!saved.box.empty || (visible && trouble != null)) kick(visible)
                        }
                    }
                })
        } catch (e: Exception) {
        }
    }

    private fun cellular(): Boolean = try {
        val manager = app.getSystemService(ConnectivityManager::class.java)
        manager.getNetworkCapabilities(manager.activeNetwork)?.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) == true
    } catch (e: Exception) {
        false
    }

    private fun bucket(): Int = try {
        app.getSystemService(UsageStatsManager::class.java).appStandbyBucket
    } catch (e: Exception) {
        WorkBeat.OFTEN
    }

    private fun newKey(): String = UUID.randomUUID().toString()

    companion object {
        private const val PATH = "/work/today"
        private const val TEXTS = "$PATH/texts?"
        private const val STARTED = "AI가 시작"
        private const val GONE = "지워졌거나 이미 끝낸 일이에요."
        private const val OPEN_MS = 12_000L
        private const val BUSY_MS = 20_000L
        private const val CALM_MS = 60_000L
        private const val LOOK_MS = 10_000L
        private const val RETRY_MS = 25_000L
        private const val TILE_MS = 1_500L
        const val PILL_MS = 4_500L
        private const val LEAVE_MS = 400L

        @SuppressLint("StaticFieldLeak")
        @Volatile
        private var one: WorkRepo? = null

        fun get(context: Context): WorkRepo = one ?: synchronized(this) {
            one ?: WorkRepo(context.applicationContext).also { one = it }
        }
    }
}
