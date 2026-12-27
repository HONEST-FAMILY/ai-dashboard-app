package com.honestfamily.dashboard.wear.stretch.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import com.honestfamily.dashboard.wear.R
import com.honestfamily.dashboard.wear.stretch.Course
import com.honestfamily.dashboard.wear.stretch.Scene
import com.honestfamily.dashboard.wear.stretch.StretchRepo
import com.honestfamily.dashboard.wear.stretch.StretchRun
import com.honestfamily.dashboard.wear.workout.Countdown
import com.honestfamily.dashboard.wear.workout.Now
import com.honestfamily.dashboard.wear.workout.RowText
import com.honestfamily.dashboard.wear.workout.ui.Dim
import com.honestfamily.dashboard.wear.workout.ui.Dimmed
import com.honestfamily.dashboard.wear.workout.ui.Dimmer
import com.honestfamily.dashboard.wear.workout.ui.Ink
import com.honestfamily.dashboard.wear.workout.ui.Knob
import com.honestfamily.dashboard.wear.workout.ui.LimitedFont
import com.honestfamily.dashboard.wear.workout.ui.Mark
import com.honestfamily.dashboard.wear.workout.ui.Say
import com.honestfamily.dashboard.wear.workout.ui.WhileSeen
import com.honestfamily.dashboard.wear.workout.ui.clock
import com.honestfamily.dashboard.wear.workout.ui.digits
import com.honestfamily.dashboard.wear.workout.ui.fits
import com.honestfamily.dashboard.wear.workout.ui.fixed
import com.honestfamily.dashboard.wear.workout.ui.u
import com.honestfamily.dashboard.wear.workout.ui.words
import kotlinx.coroutines.delay

@Composable
fun rememberElapsed(run: StretchRun, step: Long): State<Long> {
    val app = LocalContext.current.applicationContext
    val at = remember(run) { mutableLongStateOf(run.elapsed(Now.moment(app))) }
    WhileSeen(run, step) {
        while (true) {
            at.longValue = run.elapsed(Now.moment(app))
            if (run.held) break
            delay(step)
        }
    }
    return at
}

@Composable
fun RunScreen(run: StretchRun, course: Course, repo: StretchRepo) {
    val elapsed = rememberElapsed(run, 100)
    val scene by remember(run, course) { derivedStateOf { course.scene(elapsed.value)?.copy(left = 0, share = 0f) } }
    var taps by remember { mutableIntStateOf(0) }
    var open by remember { mutableStateOf(false) }
    LaunchedEffect(taps, run.held) {
        if (taps > 0 && !run.held) {
            delay(OPEN_MS)
            open = false
        }
    }
    val touch: (() -> Unit) -> () -> Unit = { act ->
        {
            act()
            taps += 1
        }
    }

    LimitedFont(1f) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .fillMaxSize()
                .background(Ink.Ground)
                .clickable(interactionSource = null, indication = null, onClickLabel = "멈추기와 넘기기 보기", onClick = touch { open = !open }),
        ) {
            Ring(elapsed, course)
            val shown = scene
            if (shown == null) Ready(course) else Pose(shown, elapsed, course, repo::muted)
            AnimatedVisibility(open || run.held, enter = fadeIn(tween(120)), exit = fadeOut(tween(160))) {
                Controls(shown, run.held, touch { if (run.held) repo.go() else repo.hold() }, touch(repo::back), touch(repo::next), repo::stop)
            }
        }
    }
}

@Composable
private fun Ready(course: Course) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Say("곧 시작해요", words(fixed(u(14)), FontWeight.Medium, Mood.Text), lines = 1)
        Spacer(Modifier.height(u(3)))
        Big(course.moves.first().name)
        Spacer(Modifier.height(u(3)))
        Say("편하게 서 주세요", words(fixed(u(13)), FontWeight.Medium, Ink.Sub), lines = 1)
    }
}

@Composable
private fun Pose(scene: Scene, elapsed: State<Long>, course: Course, muted: () -> Boolean) {
    val total by remember(course, elapsed) { derivedStateOf { whole((course.total - elapsed.value).coerceAtLeast(0)) } }
    val left by remember(course, elapsed) { derivedStateOf { clock(course.scene(elapsed.value)?.left ?: 0) } }
    var silent by remember { mutableStateOf(false) }
    WhileSeen(Unit) {
        while (true) {
            silent = muted()
            delay(2000)
        }
    }
    val pop = remember { Animatable(1f) }
    LaunchedEffect(scene.index, scene.now) {
        pop.snapTo(1.08f)
        pop.animateTo(1f, tween(320, easing = FastOutSlowInEasing))
    }
    Box(Modifier.fillMaxSize()) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.align(Alignment.TopCenter).padding(top = u(17))) {
            Say("남은 시간 $total", words(fixed(u(11.5f)), FontWeight.Medium, Ink.Sub), lines = 1)
            if (silent) {
                Spacer(Modifier.width(u(3)))
                Mark(R.drawable.ic_mute, Ink.Faint, u(12), Modifier.semantics { contentDescription = "시계 소리 크기가 0이에요" })
            }
        }
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier.align(Alignment.TopCenter).padding(top = u(33)).height(u(82)).width(u(166)).graphicsLayer {
                scaleX = pop.value
                scaleY = pop.value
            },
        ) {
            Big(scene.move.name)
            if (scene.now != null) Turn(scene.now)
        }
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.align(Alignment.TopCenter).padding(top = u(113))) {
            if (scene.beside != null) {
                Say(scene.beside.orEmpty(), words(fixed(u(16)), FontWeight.Bold, Mood.Text), lines = 1)
                Spacer(Modifier.width(u(6)))
            }
            Say(left, digits(fixed(u(30)), Ink.White), lines = 1)
        }
        if (scene.next != null) {
            Line("다음 ${scene.next.name}", 110, FontWeight.Medium, Ink.Sub, listOf(12.5f, 11.5f, 10.5f), Modifier.align(Alignment.TopCenter).padding(top = u(151)))
        }
    }
}

@Composable
private fun Big(name: String) = Line(name, 148, FontWeight.Black, Ink.White, listOf(36f, 33f, 30f, 27.5f, 25f, 23f, 21f, 19.5f), lines = 2)

@Composable
private fun Turn(text: String) = Line(text, 152, FontWeight.Bold, Mood.Text, listOf(23f, 20.5f, 18f, 16f))

@Composable
private fun Line(text: String, wide: Int, weight: FontWeight, color: Color, sizes: List<Float>, modifier: Modifier = Modifier, lines: Int = 1) {
    val measurer = rememberTextMeasurer()
    val width = with(LocalDensity.current) { u(wide).roundToPx() }
    val steps = sizes.map { fixed(u(it)) }
    val size = remember(text, width, steps, weight) {
        steps.firstOrNull { fits(measurer, RowText.keepWords(text), words(it, weight), width, 1) } ?: steps.last()
    }
    Say(text, words(size, weight, color, line = 1.15f), modifier.width(u(wide + 4)), lines = lines)
}

private fun whole(ms: Long): String = Countdown.seconds(ms).let { "${it / 60}:${(it % 60).toString().padStart(2, '0')}" }

@Composable
private fun Ring(elapsed: State<Long>, course: Course) {
    val thick = u(4)
    val gap = u(1.2f)
    Canvas(Modifier.fillMaxSize()) {
        val now = course.scene(elapsed.value)
        val share = now?.share ?: (1f - elapsed.value.toFloat() / Course.LEAD_MS).coerceIn(0f, 1f)
        val line = thick.toPx()
        val inset = gap.toPx() + line / 2
        val box = Size(size.width - inset * 2, size.height - inset * 2)
        val from = Offset(inset, inset)
        drawArc(Ink.Track, 0f, 360f, false, from, box, style = Stroke(line))
        if (share > 0.002f) drawArc(if (now == null) Ink.Faint else Mood.Ring, -90f, 360f * share, false, from, box, style = Stroke(line, cap = StrokeCap.Round))
    }
}

@Composable
private fun Controls(scene: Scene?, held: Boolean, toggle: () -> Unit, back: () -> Unit, next: () -> Unit, stop: () -> Unit) {
    val side = scene?.move?.side
    val top = if (!held) 27 else if (side == null) 17 else 9
    Box(Modifier.fillMaxSize().background(Color(0xEE000000))) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.align(Alignment.TopCenter).padding(top = u(top)).width(u(132))) {
            if (held) Say("멈춤", words(fixed(u(12)), FontWeight.Bold, Ink.Amber, line = 1.15f), lines = 1)
            Say(scene?.move?.name ?: "준비", words(fixed(u(15)), FontWeight.Bold, Ink.White, line = 1.2f), lines = 1)
            if (side != null) Say(side, words(fixed(u(13)), FontWeight.Bold, Mood.Text, line = 1.15f), lines = 1)
        }
        Knob(41f, 98f, 25f, Ink.Track, "이전 동작", back) { Mark(R.drawable.ic_skip, Ink.White, u(26), Modifier.graphicsLayer { scaleX = -1f }) }
        Knob(96f, 98f, 29f, if (held) Mood.Card else Ink.White, if (held) "이어서 하기" else "멈추기", toggle) {
            Mark(if (held) R.drawable.ic_play else R.drawable.ic_pause, if (held) Ink.White else Ink.Ground, u(32))
        }
        Knob(151f, 98f, 25f, Ink.Track, "다음 동작", next) { Mark(R.drawable.ic_skip, Ink.White, u(26)) }
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .align(Alignment.TopStart)
                .offset(u(63), u(137))
                .width(u(66))
                .height(u(34))
                .clip(RoundedCornerShape(50))
                .background(Ink.CoralDeep)
                .clickable(role = Role.Button, onClick = stop),
        ) { Say("끝내기", words(fixed(u(14)), FontWeight.Bold, Ink.CoralText), lines = 1) }
    }
}

@Composable
fun StretchDim(run: StretchRun?, course: Course?, minute: Int, time: String) = Dimmed(minute) {
    Say(time, digits(fixed(if (run == null) u(44) else u(17)), if (run == null) Dim else Dimmer, FontWeight.Light), lines = 1)
    if (run == null || course == null) {
        Say("스트레칭", words(fixed(u(14)), FontWeight.Normal, Dimmer), lines = 1)
        return@Dimmed
    }
    val elapsed = rememberElapsed(run, 1000)
    val scene by remember(run, course) { derivedStateOf { course.scene(elapsed.value)?.copy(left = 0, share = 0f) } }
    val left by remember(run, course) { derivedStateOf { (course.total - elapsed.value + 59_999) / 60_000 } }
    Spacer(Modifier.height(u(6)))
    val now = scene
    Say(now?.move?.name ?: "곧 시작해요", words(fixed(u(26)), FontWeight.Medium, Dim, line = 1.15f), lines = 2)
    if (now?.now != null) Say(now.now, words(fixed(u(18)), FontWeight.Medium, Dim), lines = 1)
    Spacer(Modifier.height(u(5)))
    Say(listOfNotNull(now?.beside, if (run.held) "멈춤" else "남은 시간 ${left}분").joinToString(" · "), words(fixed(u(12.5f)), FontWeight.Normal, Dimmer), lines = 1)
}

private const val OPEN_MS = 5_000L
