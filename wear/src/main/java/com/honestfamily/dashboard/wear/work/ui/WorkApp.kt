package com.honestfamily.dashboard.wear.work.ui

import android.os.SystemClock
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.material3.AppScaffold
import androidx.wear.compose.material3.TimeText
import com.honestfamily.dashboard.wear.R
import com.honestfamily.dashboard.wear.work.Pill
import com.honestfamily.dashboard.wear.work.Step
import com.honestfamily.dashboard.wear.work.WorkDay
import com.honestfamily.dashboard.wear.work.WorkHome
import com.honestfamily.dashboard.wear.work.WorkItem
import com.honestfamily.dashboard.wear.work.WorkRepo
import com.honestfamily.dashboard.wear.work.WorkText
import com.honestfamily.dashboard.wear.workout.ui.AskPage
import com.honestfamily.dashboard.wear.workout.ui.GUARD_MS
import com.honestfamily.dashboard.wear.workout.ui.Ink
import com.honestfamily.dashboard.wear.workout.ui.LimitedFont
import com.honestfamily.dashboard.wear.workout.ui.LoadingPage
import com.honestfamily.dashboard.wear.workout.ui.Mark
import com.honestfamily.dashboard.wear.workout.ui.MessagePage
import com.honestfamily.dashboard.wear.workout.ui.Nav
import com.honestfamily.dashboard.wear.workout.ui.OfflinePage
import com.honestfamily.dashboard.wear.workout.ui.PairPage
import com.honestfamily.dashboard.wear.workout.ui.Say
import com.honestfamily.dashboard.wear.workout.ui.Stage
import com.honestfamily.dashboard.wear.workout.ui.WorkoutTheme
import com.honestfamily.dashboard.wear.workout.ui.u
import com.honestfamily.dashboard.wear.workout.ui.words
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import kotlin.math.ceil
import kotlin.math.pow
import kotlinx.coroutines.delay

sealed interface Spot {
    data object Main : Spot
    data class Item(val id: Long) : Spot
    data class Read(val id: Long, val report: Boolean = false) : Spot
    data class Hand(val id: Long) : Spot
    data class Pick(val id: Long, val text: String?) : Spot
    data object Others : Spot
    data object Late : Spot
    data object Tomorrow : Spot
    data object Finished : Spot
    data object Options : Spot
    data object Ask : Spot
    data object Connect : Spot
}

@Stable
class Desk {
    val nav = Nav<Spot>(Spot.Main)
    var left by mutableStateOf<Long?>(null)
    var lifted by mutableStateOf<Long?>(null)
    var near by mutableStateOf(true)
    var dark by mutableStateOf(false)
    var minute by mutableStateOf(0)
        private set
    var time by mutableStateOf("")
        private set
    private var quietUntil = 0L

    val hushed: Boolean get() = SystemClock.elapsedRealtime() < quietUntil

    fun hush(ms: Long = GUARD_MS) {
        quietUntil = maxOf(quietUntil, SystemClock.elapsedRealtime() + ms)
    }

    val picking: Spot.Pick? get() = nav.places.firstNotNullOfOrNull { it as? Spot.Pick }

    fun home() {
        val pick = picking
        if (pick == null) nav.home() else while (nav.top != pick) nav.back()
    }

    fun tick() {
        val now = LocalTime.now()
        minute = now.minute
        time = now.format(DateTimeFormatter.ofPattern("H:mm"))
    }

    fun spoken(repo: WorkRepo, id: Long, text: String) {
        val item = repo.item(id)
        if (item != null && item.issue == null && item.projectId == null) {
            nav.open(Spot.Pick(id, text))
        } else {
            home()
            repo.order(id, text)
        }
    }
}

class WorkHands(
    val speak: (Long) -> Unit,
    val add: () -> Unit,
    val phone: (Long) -> Unit,
    val buzz: () -> Unit,
    val askNotice: () -> Unit,
    val allowed: () -> Boolean,
)

@Composable
fun WorkApp(repo: WorkRepo, desk: Desk, hands: WorkHands) {
    val home by repo.home.collectAsState()
    val link by repo.link.collectAsState()
    val pill by repo.pill.collectAsState()
    val lost by repo.lost.collectAsState()
    val texts by repo.texts.collectAsState()
    val options by repo.prefs.options.collectAsState()
    val nav = desk.nav
    val ready = home as? WorkHome.Ready

    val order = ready?.lineup?.mine?.map { it.id }
    LaunchedEffect(order) { if (order != null) desk.hush() }
    LaunchedEffect(ready != null, options.asked) {
        if (ready != null && !options.asked && !hands.allowed()) nav.open(Spot.Ask)
    }
    BackHandler(enabled = nav.under != null || lost.isNotEmpty()) {
        if (lost.isNotEmpty()) repo.clearLost() else nav.back()
    }

    val finish: (WorkItem) -> Unit = { item ->
        if (!desk.hushed) {
            desk.left = item.id
            if (repo.done(item.id)) {
                desk.hush()
                hands.buzz()
            }
        }
    }
    val open: (WorkItem) -> Unit = { item -> if (!desk.hushed && !item.waiting) nav.open(Spot.Item(item.id)) }
    val read: (Long) -> Unit = { id -> if (!desk.hushed && id > 0) nav.open(Spot.Read(id)) }

    WorkoutTheme {
        AppScaffold(containerColor = Ink.Ground, timeText = { if (!desk.dark) TimeText() }) {
            Stage(nav, forget = true) { spot ->
                if (spot != Spot.Main && spot != Spot.Connect && ready == null) return@Stage
                when (spot) {
                    Spot.Main -> Main(repo, home) { now ->
                        WorkList(
                            ready = now,
                            link = link,
                            left = desk.left,
                            lifted = desk.lifted,
                            near = { desk.near = it },
                            moves = remember(repo, desk, hands) {
                                WorkMoves(
                                    done = finish,
                                    open = open,
                                    read = read,
                                    add = hands.add,
                                    others = { nav.open(Spot.Others) },
                                    late = { nav.open(Spot.Late) },
                                    tomorrow = { nav.open(Spot.Tomorrow) },
                                    finished = { nav.open(Spot.Finished) },
                                    options = { nav.open(Spot.Options) },
                                    connect = {
                                        if (repo.pairCode.value.first == null) repo.retry()
                                        nav.open(Spot.Connect)
                                    },
                                    send = repo::retry,
                                )
                            },
                        )
                    }
                    is Spot.Item -> {
                        val item = ready!!.lineup.item(spot.id)
                        if (item == null) {
                            LaunchedEffect(spot) { nav.close(spot) }
                        } else {
                            val place = { date: String, first: Boolean, word: String ->
                                desk.home()
                                desk.lifted = item.id.takeIf { first }
                                repo.place(item.id, date, first, word)
                                Unit
                            }
                            val today = ready.lineup.today
                            ItemPage(
                                item = item,
                                ready = ready,
                                moves = ItemMoves(
                                    done = {
                                        nav.close(spot)
                                        desk.left = item.id
                                        if (repo.done(item.id)) hands.buzz()
                                    },
                                    speak = { hands.speak(item.id) },
                                    hand = { nav.open(Spot.Hand(item.id)) },
                                    order = {
                                        desk.home()
                                        repo.order(item.id, it)
                                    },
                                    first = { place(today, true, "맨 위로 갔어요") },
                                    last = { place(today, false, "맨 뒤로 갔어요") },
                                    today = { place(today, false, "오늘로 옮겼어요") },
                                    tomorrow = { place(WorkDay.next(today), false, "내일로 미뤘어요") },
                                    phone = hands.phone,
                                    read = { nav.open(Spot.Read(item.id, it)) },
                                ),
                            )
                        }
                    }
                    is Spot.Read -> {
                        val sheet = ready!!.lineup.sheet(spot.id)
                        if (sheet == null) {
                            LaunchedEffect(spot) { nav.close(spot) }
                        } else {
                            val item = ready.lineup.item(spot.id)
                            val full = texts.all[spot.id]
                            ReadPage(
                                sheet = sheet,
                                status = item?.let { WorkText.status(it, ready.now, it.id in ready.lineup.fresh) },
                                reading = Reading(full, sheet.rev == null || full?.rev == sheet.rev, texts.failed, link.offline, ready.now),
                                reportFirst = spot.report,
                                moves = ReadMoves(
                                    load = { repo.read(spot.id) },
                                    steps = item?.let { listOf(if (it.loose) Step.CHECK else Step.DONE, if (it.issue != null) Step.SPEAK else Step.HAND) }.orEmpty(),
                                    act = { step ->
                                        when (step) {
                                            Step.DONE, Step.CHECK -> {
                                                nav.close(spot)
                                                nav.close(Spot.Item(spot.id))
                                                desk.left = spot.id
                                                if (repo.done(spot.id)) hands.buzz()
                                            }
                                            Step.HAND -> nav.open(Spot.Hand(spot.id))
                                            else -> hands.speak(spot.id)
                                        }
                                    },
                                    phone = item?.issue?.let { issue -> { hands.phone(issue) } },
                                    putBack = if (item != null) null else {
                                        {
                                            nav.close(spot)
                                            repo.reopen(spot.id)
                                        }
                                    },
                                ),
                            )
                        }
                    }
                    is Spot.Hand -> {
                        val item = ready!!.lineup.item(spot.id)
                        if (item == null) {
                            LaunchedEffect(spot) { nav.close(spot) }
                        } else {
                            HandPage(
                                item = item,
                                go = {
                                    if (item.projectId == null) {
                                        nav.open(Spot.Pick(item.id, null))
                                    } else {
                                        desk.home()
                                        repo.order(item.id, null)
                                    }
                                },
                                speak = { hands.speak(item.id) },
                            )
                        }
                    }
                    is Spot.Pick -> PickPage(ready!!.projects) { project ->
                        nav.home()
                        repo.order(spot.id, spot.text, project.id)
                    }
                    Spot.Others -> SidePage("AI가 끝낸 다른 일", "동그라미를 누르면 지워져요", ready!!.lineup.others, ready, desk.left, finish, open, read)
                    Spot.Late -> SidePage("밀린 일", "일을 눌러 오늘로 옮기기", ready!!.lineup.late, ready, desk.left, finish, open, read)
                    Spot.Tomorrow -> SidePage("내일 할 일", "일을 눌러 오늘로 옮기기", ready!!.lineup.tomorrow, ready, desk.left, finish, open, read)
                    Spot.Finished -> FinishedPage(
                        done = ready!!.lineup.done,
                        putBack = {
                            if (!desk.hushed) {
                                desk.hush()
                                repo.reopen(it.id)
                            }
                        },
                        read = { read(it.id) },
                    )
                    Spot.Options -> WorkOptionsPage(
                        options = options,
                        allowed = hands.allowed(),
                        set = { on ->
                            repo.prefs.set(options.copy(notice = on))
                            repo.arm()
                            if (on && !hands.allowed()) hands.askNotice()
                        },
                        feel = repo::tryOut,
                    )
                    Spot.Ask -> AskPage(
                        text = "AI에게 맡긴 일이 끝나면 진동으로 알려 드려요",
                        allow = {
                            nav.close(Spot.Ask)
                            hands.askNotice()
                        },
                        later = {
                            repo.prefs.set(options.copy(asked = true))
                            nav.close(Spot.Ask)
                        },
                    )
                    Spot.Connect -> {
                        val code by repo.pairCode.collectAsState()
                        LaunchedEffect(link.signedOut) { if (!link.signedOut) nav.close(Spot.Connect) }
                        PairPage(code.first, code.second) { repo.retry() }
                    }
                }
            }
            Box(Modifier.fillMaxSize().veil())
            val shown = nav.top == Spot.Main && desk.near && ready?.lineup?.mine?.any { it.id == pill?.item } == true
            LaunchedEffect(shown) { if (shown) repo.clearPill() }
            Box(Modifier.fillMaxSize()) {
                PillLayer(pill.takeUnless { shown }, undo = repo::takeBack, close = repo::clearPill) { id ->
                    repo.clearPill()
                    if (repo.item(id) != null) {
                        desk.home()
                        nav.open(Spot.Item(id))
                    }
                }
            }
            if (lost.isNotEmpty()) {
                Box(Modifier.fillMaxSize().background(Ink.Ground)) { LostPage(lost, repo::clearLost) }
            }
            var shield by remember { mutableStateOf(false) }
            LaunchedEffect(desk.dark) {
                if (!desk.dark) delay(WAKE_MS)
                shield = desk.dark
            }
            if (desk.dark || shield) {
                Box(Modifier.fillMaxSize().pointerInput(Unit) {}) { if (desk.dark) WorkDim(home, desk.minute, desk.time) }
            }
        }
    }
}

private const val WAKE_MS = 450L

private fun Modifier.veil(): Modifier = drawWithCache {
    val rows = ceil(size.height * 0.125f).toInt()
    val shades = List(rows) { y ->
        val at = (y + 0.5f) / rows
        Ink.Ground.copy(alpha = (1f - at * at * at).pow(1.5f))
    }
    onDrawBehind { shades.forEachIndexed { y, shade -> drawRect(shade, Offset(0f, y.toFloat()), Size(size.width, 1f)) } }
}

@Composable
private fun Main(repo: WorkRepo, home: WorkHome, list: @Composable (WorkHome.Ready) -> Unit) {
    when (home) {
        WorkHome.Loading -> {
            var late by remember { mutableStateOf(false) }
            LaunchedEffect(Unit) {
                delay(700)
                late = true
            }
            LoadingPage(late, "업무를 불러오는 중")
        }
        is WorkHome.Pair -> PairPage(home.code, home.failed) { repo.retry() }
        is WorkHome.Trouble -> if (home.offline) {
            val link by repo.link.collectAsState()
            OfflinePage(link.apart, home.busy) { repo.retry() }
        } else {
            MessagePage("업무를\n못 불러왔어요", "잠시 뒤에 다시 눌러 주세요", "다시 시도", home.busy) { repo.retry() }
        }
        is WorkHome.Ready -> list(home)
    }
}

@Composable
private fun BoxScope.PillLayer(pill: Pill?, undo: (String) -> Unit, close: () -> Unit, open: (Long) -> Unit) {
    var last by remember { mutableStateOf<Pill?>(null) }
    if (pill != null) last = pill
    AnimatedVisibility(pill != null, Modifier.align(Alignment.BottomCenter), fadeIn(tween(120)), fadeOut(tween(160))) {
        Box(Modifier.fillMaxWidth().height(u(92)).background(Brush.verticalGradient(0f to Ink.Ground.copy(alpha = 0f), 0.42f to Ink.Ground.copy(alpha = 0.92f), 1f to Ink.Ground)))
    }
    AnimatedVisibility(
        visible = pill != null,
        modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = u(15)),
        enter = fadeIn(tween(120)) + slideInVertically(tween(180)) { it / 2 },
        exit = fadeOut(tween(160)) + slideOutVertically(tween(160)) { it / 2 },
    ) {
        LimitedFont(1.1f) { last?.let { PillCard(it, undo, close, open) } }
    }
}

@Composable
private fun PillCard(now: Pill, undo: (String) -> Unit, close: () -> Unit, open: (Long) -> Unit) {
    val shape = RoundedCornerShape(22.dp)
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .clip(shape)
            .background(Ink.Track)
            .border(1.dp, Ink.Faint.copy(alpha = 0.45f), shape)
            .clickable(role = Role.Button) {
                when {
                    now.key != null -> undo(now.key)
                    now.item != null -> open(now.item)
                    else -> close()
                }
            }
            .widthIn(min = u(84), max = u(120))
            .heightIn(min = 44.dp)
            .padding(horizontal = 11.dp, vertical = 6.dp),
    ) {
        if (now.key != null) {
            Say(now.text, words(12.sp, FontWeight.Medium, Ink.Sub), lines = 2)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Mark(R.drawable.ic_undo, Ink.BlueText, 16.dp)
                Spacer(Modifier.width(4.dp))
                Say("되돌리기", words(14.5.sp, FontWeight.Bold, Ink.BlueText), lines = 1)
            }
        } else {
            val rows = now.text.split("\n")
            if (now.item != null) Say(rows.first(), words(12.sp, FontWeight.Bold, Ink.GreenText), lines = 1)
            Say(rows.last(), words(13.5.sp, FontWeight.Bold, Ink.White), lines = 2)
        }
    }
}
