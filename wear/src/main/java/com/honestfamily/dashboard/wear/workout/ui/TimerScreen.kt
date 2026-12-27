package com.honestfamily.dashboard.wear.workout.ui

import android.os.SystemClock
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.input.rotary.onRotaryScrollEvent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import androidx.wear.compose.foundation.requestFocusOnHierarchyActive
import com.honestfamily.dashboard.wear.R
import com.honestfamily.dashboard.wear.workout.Countdown
import com.honestfamily.dashboard.wear.workout.Now
import com.honestfamily.dashboard.wear.workout.RowText
import com.honestfamily.dashboard.wear.workout.WorkoutRow
import com.honestfamily.dashboard.wear.workout.WorkoutTimer
import kotlinx.coroutines.delay
import kotlin.math.abs

const val ENDING_MS = 5000L

fun clock(left: Long): String = Countdown.clock(left)

@Composable
fun rememberLeft(timer: WorkoutTimer, step: Long = 1000): State<Long> {
    val app = LocalContext.current.applicationContext
    val left = remember(timer) { mutableLongStateOf(timer.left(Now.moment(app)).coerceAtLeast(0)) }
    WhileSeen(timer, step) {
        while (true) {
            val now = timer.left(Now.moment(app)).coerceAtLeast(0)
            left.longValue = now
            delay(minOf(step, if (now % 1000 == 0L) 1000 else now % 1000).coerceAtLeast(16))
        }
    }
    return left
}

@Composable
internal fun WhileSeen(vararg keys: Any?, work: suspend () -> Unit) {
    val life = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(life, *keys) {
        life.repeatOnLifecycle(Lifecycle.State.STARTED) { work() }
    }
}

private fun pace(timer: WorkoutTimer): Long = (timer.span / 1400).coerceIn(33, 250)

class Tone(val ring: Color, val deep: Color, val text: Color)

fun toneOf(timer: WorkoutTimer, row: WorkoutRow?): Tone = when {
    timer.rest -> Tone(Ink.Blue, Ink.BlueDeep, Ink.BlueText)
    row?.hard == true -> Tone(Ink.Coral, Ink.CoralDeep, Ink.CoralText)
    else -> Tone(Ink.Green, Ink.GreenDeep, Ink.GreenText)
}

@Composable
fun TimerScreen(
    timer: WorkoutTimer,
    row: WorkoutRow?,
    next: WorkoutRow?,
    muted: () -> Boolean,
    shift: (Int) -> Unit,
    go: () -> Unit,
    undo: () -> Unit,
) {
    val left = rememberLeft(timer, pace(timer))
    val text by remember(left) { derivedStateOf { clock(left.value) } }
    val ending by remember(left) { derivedStateOf { left.value <= ENDING_MS } }
    val tone = toneOf(timer, row)
    val ring by animateColorAsState(if (ending) Ink.Amber else tone.ring, tween(160), label = "ring")
    val ink by animateColorAsState(if (ending) Ink.Amber else Ink.White, tween(160), label = "ink")
    var silent by remember(timer.id) { mutableStateOf(false) }
    WhileSeen(timer.id) {
        while (true) {
            silent = muted()
            delay(2000)
        }
    }
    val opened = remember { SystemClock.elapsedRealtime() }
    val calm = { SystemClock.elapsedRealtime() - opened > SETTLE_MS }

    LimitedFont(1.08f) {
        Box(
            Modifier
                .fillMaxSize()
                .background(Ink.Ground)
                .turning { shift(it * 5) },
        ) {
            Ring(left, timer, ring, text)

            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .width(u(104))
                    .height(u(35))
                    .clickable(interactionSource = null, indication = null, role = Role.Button) { if (calm()) undo() },
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(top = u(9)),
                ) {
                    Mark(if (timer.rest) R.drawable.ic_undo else R.drawable.ic_close, Ink.Faint, u(13))
                    Spacer(Modifier.width(3.dp))
                    Say(if (timer.rest) "되돌리기" else "멈추기", words(wide(11.5f), FontWeight.Medium, Ink.Sub), lines = 1)
                }
            }

            Digits(text, ink, ending, Modifier.align(Alignment.TopCenter).offset(y = u(30.5f)))

            val shown = if (timer.rest) next else row
            if (shown != null) {
                val detail = if (timer.rest) {
                    RowText.amount(shown)
                } else {
                    listOfNotNull(shown.level?.let { "레벨 $it" }, shown.heart?.let { "심박 $it" }, RowText.count(shown)).joinToString(" · ")
                }
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.align(Alignment.TopCenter).offset(y = u(76)).width(u(154)),
                ) {
                    Title(shown.title, words(wide(13.6f), FontWeight.Bold, Ink.White), Modifier.band(u(16.5f)), lines = 1)
                    if (detail.isNotEmpty()) Say(detail, words(wide(12f), FontWeight.Medium, tone.text), Modifier.band(u(14)), lines = 1)
                }
            }

            if (silent) {
                Box(
                    Modifier
                        .align(Alignment.TopStart)
                        .offset(u(89), u(111))
                        .semantics { contentDescription = "시계 소리 크기가 0이에요" },
                ) { Mark(R.drawable.ic_mute, Ink.Faint, u(14)) }
            }

            Knob(47f, 133f, 25f, Ink.Track, "5초 줄이기", { shift(-5) }) {
                Say("−5", digits(fixed(u(21)), Ink.White), lines = 1)
            }
            Knob(145f, 133f, 25f, Ink.Track, "5초 늘리기", { shift(5) }) {
                Say("+5", digits(fixed(u(21)), Ink.White), lines = 1)
            }
            Knob(96f, 156f, 25f, tone.deep, if (timer.rest) "건너뛰기" else "다 했어요", { if (calm()) go() }) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Mark(if (timer.rest) R.drawable.ic_skip else R.drawable.ic_check, tone.text, u(19))
                    Say(
                        if (timer.rest) "건너뛰기" else "다 했어요",
                        words(fixed(u(10.4f)), FontWeight.Bold, tone.text, line = 1.1f),
                        lines = 1,
                    )
                }
            }
        }
    }
}

@Composable
private fun Ring(left: State<Long>, timer: WorkoutTimer, color: Color, spoken: String) {
    val drawn = remember { floatArrayOf(timer.share(left.value)) }
    val from = remember(timer.id, timer.upEnd) { drawn[0] }
    val move = remember(timer.id, timer.upEnd) { Animatable(0f) }
    LaunchedEffect(move) { move.animateTo(1f, tween(220, easing = FastOutSlowInEasing)) }
    val thick = u(7)
    val gap = u(3)
    Canvas(Modifier.fillMaxSize().semantics { contentDescription = spoken }) {
        val share = from + (timer.share(left.value) - from) * move.value
        drawn[0] = share
        val line = thick.toPx()
        val inset = gap.toPx() + line / 2
        val box = Size(size.width - inset * 2, size.height - inset * 2)
        val from = Offset(inset, inset)
        drawArc(Ink.Track, 0f, 360f, false, from, box, style = Stroke(line))
        if (share > 0.002f) {
            drawArc(color, -90f, 360f * share, false, from, box, style = Stroke(line, cap = StrokeCap.Round))
        }
    }
}

@Composable
private fun Digits(text: String, color: Color, ending: Boolean, modifier: Modifier) {
    val pulse = remember { Animatable(1f) }
    LaunchedEffect(text, ending) {
        if (ending) {
            pulse.snapTo(1.1f)
            pulse.animateTo(1f, tween(420, easing = FastOutSlowInEasing))
        } else {
            pulse.snapTo(1f)
        }
    }
    val size = if (text.length >= 5) u(45) else u(54)
    Box(modifier.height(u(45)).fillMaxWidth(), contentAlignment = Alignment.Center) {
        Say(
            text,
            digits(fixed(size), color),
            Modifier
                .wrapContentHeight(unbounded = true)
                .graphicsLayer {
                    scaleX = pulse.value
                    scaleY = pulse.value
                },
            lines = 1,
        )
    }
}

@Composable
internal fun BoxScope.Knob(
    x: Float,
    y: Float,
    radius: Float,
    ground: Color,
    spoken: String,
    tap: () -> Unit,
    content: @Composable BoxScope.() -> Unit,
) {
    val touch = remember { MutableInteractionSource() }
    val pressed by touch.collectIsPressedAsState()
    val push by animateFloatAsState(if (pressed) 0.9f else 1f, tween(80), label = "knob")
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .align(Alignment.TopStart)
            .offset(u(x - radius), u(y - radius))
            .size(u(radius * 2))
            .graphicsLayer {
                scaleX = push
                scaleY = push
            }
            .clip(CircleShape)
            .background(ground)
            .clickable(touch, null, role = Role.Button, onClickLabel = spoken, onClick = tap)
            .semantics { contentDescription = spoken },
        content = content,
    )
}

@Composable
fun Modifier.turning(step: (Int) -> Unit): Modifier {
    val lowRes = LocalContext.current.packageManager.hasSystemFeature(LOW_RES)
    val notch = with(androidx.compose.ui.platform.LocalDensity.current) { NOTCH.toPx() }
    var pile by remember { mutableLongStateOf(0L) }
    var lastAt by remember { mutableLongStateOf(0L) }
    return this
        .onRotaryScrollEvent { event ->
            val amount = event.verticalScrollPixels
            if (lowRes) {
                if (abs(amount) > 0.5f) step(if (amount > 0) 1 else -1)
            } else {
                if (event.uptimeMillis - lastAt > 400) pile = 0
                lastAt = event.uptimeMillis
                pile += (amount * 100).toLong()
                val whole = (pile / (notch * 100)).toInt()
                if (whole != 0) {
                    pile -= (whole * notch * 100).toLong()
                    step(whole.coerceIn(-3, 3))
                }
            }
            true
        }
        .requestFocusOnHierarchyActive()
        .focusable()
}

@Composable
fun CueScreen(row: WorkoutRow?, done: () -> Unit) {
    val enter = remember { Animatable(0f) }
    LaunchedEffect(Unit) { enter.animateTo(1f, tween(260, easing = FastOutSlowInEasing)) }
    LimitedFont(1.12f) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { alpha = enter.value }
                .background(Color(0xFF12B76A))
                .clickable(interactionSource = null, indication = null, onClick = done)
                .padding(horizontal = u(20)),
        ) {
            Say(
                "시작",
                words(fixed(u(50)), FontWeight.Black, Color(0xFF032314), line = 1.12f),
                Modifier.graphicsLayer {
                    val scale = 0.8f + 0.2f * enter.value
                    scaleX = scale
                    scaleY = scale
                },
                lines = 1,
            )
            if (row != null) {
                Spacer(Modifier.height(u(5)))
                Title(row.title, words(wide(17.5f), FontWeight.Bold, Color(0xFF032314), line = 1.2f), lines = 2)
                val detail = RowText.amount(row)
                if (detail.isNotEmpty()) {
                    Spacer(Modifier.height(1.dp))
                    Say(detail, words(wide(14.5f), FontWeight.Bold, Color(0xFF0A4A2C), line = 1.2f), lines = 2)
                }
            }
        }
    }
}

private val NOTCH: Dp = 40.dp
private const val LOW_RES = "android.hardware.rotaryencoder.lowres"
private const val SETTLE_MS = 420L
