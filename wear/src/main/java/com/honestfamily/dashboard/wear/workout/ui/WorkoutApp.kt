package com.honestfamily.dashboard.wear.workout.ui

import android.os.SystemClock
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.activity.compose.BackHandler
import androidx.wear.compose.material3.AppScaffold
import androidx.wear.compose.material3.TimeText
import com.honestfamily.dashboard.wear.workout.Cue
import com.honestfamily.dashboard.wear.workout.Day
import com.honestfamily.dashboard.wear.workout.Home
import com.honestfamily.dashboard.wear.workout.WorkoutRepo
import com.honestfamily.dashboard.wear.workout.WorkoutRow
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

const val SWIM_SLOT = "weekend_swim"

@Stable
class Face {
    val nav = Nav<Place>(Place.Main)
    var ambient by mutableStateOf(false)
    var minute by mutableIntStateOf(0)
    var time by mutableStateOf("")
    var adding by mutableStateOf(false)
    var note by mutableStateOf<String?>(null)
    var checkedKey by mutableStateOf<String?>(null)
    var quietUntil = 0L

    fun hush(ms: Long) {
        quietUntil = SystemClock.elapsedRealtime() + ms
    }

    val hushed: Boolean get() = SystemClock.elapsedRealtime() < quietUntil
}

@Composable
fun WorkoutApp(repo: WorkoutRepo, face: Face, askText: () -> Unit, askNotice: () -> Unit, needNotice: () -> Boolean) {
    val home by repo.home.collectAsState()
    val timer by repo.timer.collectAsState()
    val link by repo.link.collectAsState()
    val cue by repo.cue.collectAsState()
    val options by repo.prefs.options.collectAsState()
    val nav = face.nav
    val scope = rememberCoroutineScope()
    val doc = (home as? Home.Work)?.doc

    LaunchedEffect(Unit) {
        repo.awaitReady()
        if (repo.timer.value != null) nav.open(Place.Timer)
    }
    LaunchedEffect(timer == null) {
        if (timer == null) nav.close(Place.Timer)
    }
    LaunchedEffect(doc?.slot, doc?.date, doc == null) {
        if (doc == null) nav.home()
    }
    LaunchedEffect(doc != null, options.noticeAsked) {
        if (doc != null && !options.noticeAsked && needNotice()) nav.open(Place.Ask)
    }
    if (options.screenOn && timer?.rest == true && !face.ambient) KeepOn()
    BackHandler(enabled = nav.under != null || face.note != null) {
        if (face.note != null) face.note = null else nav.back()
    }

    val check: (WorkoutRow) -> Unit = check@{ row ->
        if (face.hushed) return@check
        face.checkedKey = row.key
        if (repo.check(row.key)) {
            face.hush(GUARD_MS)
            scope.launch {
                delay(LEAVE_MS - 20)
                if (repo.timer.value?.key == row.key) nav.open(Place.Timer)
            }
        }
    }
    val tap: (WorkoutRow) -> Unit = tap@{ row ->
        if (face.hushed) return@tap
        val running = repo.timer.value
        if (row.timed && running != null && !running.rest && running.key == row.key) {
            nav.open(Place.Timer)
        } else if (row.timed) {
            if (repo.work(row.key)) {
                face.hush(GUARD_MS)
                nav.open(Place.Timer)
            }
        } else {
            check(row)
        }
    }

    WorkoutTheme {
        AppScaffold(containerColor = Ink.Ground, timeText = { if (!face.ambient && nav.top != Place.Timer && cue == null) TimeText() }) {
            if (!face.ambient) Stage(nav) { place ->
                when (place) {
                    Place.Main -> Main(repo, face, home, tap, askText)
                    Place.Timer -> {
                        val running = timer
                        if (running != null && doc != null) {
                            TimerScreen(
                                timer = running,
                                row = doc.board.row(running.key),
                                next = doc.board.next,
                                muted = { options.sound && repo.signals.muted() },
                                shift = repo::shift,
                                go = {
                                    if (running.rest) {
                                        repo.skip()
                                        face.hush(GUARD_MS)
                                    } else {
                                        face.checkedKey = null
                                        repo.skip()
                                    }
                                },
                                undo = {
                                    face.checkedKey = null
                                    repo.undo()
                                    face.hush(GUARD_MS)
                                },
                            )
                        }
                    }
                    is Place.Detail -> {
                        val row = doc?.board?.row(place.key)
                        if (row != null) {
                            DetailPage(
                                row = row,
                                weigh = { repo.weigh(row.block, it) },
                                check = {
                                    nav.close(place)
                                    check(row)
                                },
                                start = {
                                    nav.close(place)
                                    tap(row)
                                },
                                remove = {
                                    nav.close(place)
                                    repo.remove(row.block)
                                },
                            )
                        }
                    }
                    Place.Checked -> if (doc != null) CheckedPage(doc.board) { row -> repo.putBack(row.key) }
                    Place.Options -> OptionsPage(options, repo.signals::muted, repo.prefs::set) { repo.tryOut() }
                    Place.Finish -> if (doc != null) {
                        var sure by remember { mutableStateOf(doc.board.finished) }
                        if (sure) {
                            FeelPage(doc.board, { repo.finish(it) }, { nav.open(Place.Checked) })
                        } else {
                            StopPage(doc.board.left.size, doc.started) { sure = true }
                        }
                    }
                    Place.Ask -> AskPage(
                        allow = {
                            nav.close(Place.Ask)
                            askNotice()
                        },
                        later = {
                            repo.prefs.set(options.copy(noticeAsked = true))
                            nav.close(Place.Ask)
                        },
                    )
                    Place.Connect -> PairPlace(repo, link.signedOut) { nav.close(Place.Connect) }
                }
            }
            face.note?.let { note -> if (!face.ambient) NoteLayer(note) { face.note = null } }
            if (face.ambient) AmbientScreen(doc, timer, face.minute, face.time)
            CueLayer(cue, face, repo)
        }
    }
}

@Composable
private fun Main(repo: WorkoutRepo, face: Face, home: Home, tap: (WorkoutRow) -> Unit, askText: () -> Unit) {
    val link by repo.link.collectAsState()
    val timer by repo.timer.collectAsState()
    val nav = face.nav
    val today = Day.of(System.currentTimeMillis())
    val connect = {
        if (repo.pairCode.value.first == null) repo.retry()
        nav.open(Place.Connect)
    }
    when (home) {
        Home.Loading -> {
            var late by remember { mutableStateOf(false) }
            LaunchedEffect(Unit) {
                delay(700)
                late = true
            }
            LoadingPage(late)
        }
        is Home.Pair -> PairPage(home.code, home.failed) { repo.retry() }
        is Home.Trouble -> if (home.offline) {
            MessagePage("인터넷이 안 돼요", "폰 블루투스나 와이파이를 켜\u00A0주세요", "다시 시도", home.busy) { repo.retry() }
        } else {
            MessagePage("운동을 못 불러왔어요", "잠시 뒤에 다시 눌러 주세요", "다시 시도", home.busy) { repo.retry() }
        }
        Home.NotStarted -> MessagePage(
            "아직 시작 전이에요",
            "폰에서 체력훈련을 먼저 시작해 주세요",
            "다시 확인",
            link.busy,
        ) { repo.retry() }
        is Home.Late -> LatePage(home.doc, today, repo::finishLate, repo::dropLate)
        is Home.Rest -> RestPage(home.next, today, home.canPull, link, repo::retry, repo::pull)
        is Home.Done -> DonePage(
            outcome = home.outcome,
            next = home.more,
            today = today,
            canPull = home.canPull,
            link = link,
            connect = connect,
            again = repo::retry,
            pull = repo::pull,
        )
        is Home.Work -> if (home.doc.board.finished) {
            FeelPage(home.doc.board, { repo.finish(it) }, { nav.open(Place.Checked) })
        } else {
            ListScreen(
                doc = home.doc,
                timer = timer,
                link = link,
                swim = home.doc.slot == SWIM_SLOT,
                adding = face.adding,
                checkedKey = face.checkedKey,
                actions = remember(repo, face) {
                    ListActions(
                        tap = tap,
                        hold = { nav.open(Place.Detail(it.key)) },
                        timer = { nav.open(Place.Timer) },
                        add = askText,
                        checked = { nav.open(Place.Checked) },
                        finish = { nav.open(Place.Finish) },
                        options = { nav.open(Place.Options) },
                        connect = connect,
                        send = { repo.retry() },
                    )
                },
            )
        }
    }
}

@Composable
private fun PairPlace(repo: WorkoutRepo, signedOut: Boolean, done: () -> Unit) {
    val code by repo.pairCode.collectAsState()
    LaunchedEffect(signedOut) { if (!signedOut) done() }
    PairPage(code.first, code.second) { repo.retry() }
}

@Composable
private fun CueLayer(cue: Cue?, face: Face, repo: WorkoutRepo) {
    var last by remember { mutableStateOf<Cue?>(null) }
    if (cue != null) last = cue
    LaunchedEffect(cue?.id) {
        if (cue != null) {
            face.nav.home()
            delay((cue.until - SystemClock.elapsedRealtime()).coerceAtLeast(0))
            face.hush(CUE_GUARD_MS)
            repo.clearCue()
        }
    }
    AnimatedVisibility(visible = cue != null && !face.ambient, enter = EnterTransition.None, exit = fadeOut(tween(260))) {
        CueScreen(last?.row) {
            face.hush(CUE_GUARD_MS)
            repo.clearCue()
        }
    }
}

@Composable
private fun NoteLayer(text: String, close: () -> Unit) {
    Box(Modifier.fillMaxSize()) {
        MessagePage("다시 말해 주세요", text, "알겠어요", onAction = close)
    }
}

@Composable
private fun KeepOn() {
    val view = LocalView.current
    DisposableEffect(view) {
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = false }
    }
}

const val GUARD_MS = 480L
const val CUE_GUARD_MS = 350L
