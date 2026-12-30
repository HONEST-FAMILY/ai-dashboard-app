package com.honestfamily.dashboard.wear.workout.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.foundation.lazy.TransformingLazyColumn
import androidx.wear.compose.foundation.lazy.TransformingLazyColumnItemScope
import androidx.wear.compose.foundation.lazy.items
import androidx.wear.compose.foundation.lazy.rememberTransformingLazyColumnState
import androidx.wear.compose.material3.ScreenScaffold
import androidx.wear.compose.material3.SurfaceTransformation
import androidx.wear.compose.material3.lazy.TransformationSpec
import androidx.wear.compose.material3.lazy.rememberTransformationSpec
import androidx.wear.compose.material3.lazy.transformedHeight
import com.honestfamily.dashboard.wear.R
import com.honestfamily.dashboard.wear.workout.Doc
import com.honestfamily.dashboard.wear.workout.Link
import com.honestfamily.dashboard.wear.workout.RowText
import com.honestfamily.dashboard.wear.workout.WorkoutRow
import com.honestfamily.dashboard.wear.workout.WorkoutTimer
import kotlinx.coroutines.delay

class ListActions(
    val tap: (WorkoutRow) -> Unit,
    val hold: (WorkoutRow) -> Unit,
    val timer: () -> Unit,
    val add: () -> Unit,
    val checked: () -> Unit,
    val finish: () -> Unit,
    val options: () -> Unit,
    val connect: () -> Unit,
    val send: () -> Unit,
)

private class Leaving(val row: WorkoutRow, val index: Int)

private class Seen(var rows: List<WorkoutRow>)

const val LEAVE_MS = 230L

@Composable
fun ListScreen(
    doc: Doc,
    timer: WorkoutTimer?,
    link: Link,
    swim: Boolean,
    adding: Boolean,
    checkedKey: String?,
    actions: ListActions,
) {
    val board = doc.board
    val stale = rememberStale(link) && !doc.started && timer == null
    val scroll = rememberTransformingLazyColumnState()
    StayOnTop(scroll, stale)
    val spec = rememberTransformationSpec()
    var leaving by remember { mutableStateOf<Leaving?>(null) }
    val seen = remember { Seen(board.left) }

    if (seen.rows !== board.left) {
        val at = seen.rows.indexOfFirst { it.key == checkedKey }
        if (at >= 0 && board.left.none { it.key == checkedKey }) {
            leaving = Leaving(seen.rows[at], at.coerceAtMost(board.left.size))
        }
        seen.rows = board.left
    }
    LaunchedEffect(leaving) {
        if (leaving != null) {
            delay(LEAVE_MS)
            leaving = null
        }
    }
    LaunchedEffect(board.next?.key) {
        if (leaving != null) delay(LEAVE_MS)
        if (scroll.anchorItemIndex > 0) scroll.animateScrollToItem(0)
    }

    val rows = leaving?.let { out ->
        board.left.toMutableList().apply { add(out.index, out.row) }
    } ?: board.left
    val first = if (leaving?.index == 0) leaving?.row?.key else board.next?.key

    ScreenScaffold(
        scrollState = scroll,
        contentPadding = PaddingValues(start = u(9), end = u(9), top = u(21) + ((LocalDensity.current.fontScale - 1f).coerceAtLeast(0f) * 14).dp, bottom = u(40)),
    ) { padding ->
        TransformingLazyColumn(
            state = scroll,
            contentPadding = padding,
            verticalArrangement = Arrangement.spacedBy(5.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            item(key = "head") {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.fillMaxWidth().transformedHeight(this, spec),
                ) {
                    if (timer != null) {
                        MiniTimer(timer, board.row(timer.key), actions.timer)
                    } else {
                        Head(doc.title, board.left.size, board.share)
                    }
                    if (stale) {
                        Say("${link.gap.why} · 받아 둔 운동", words(11.5.sp, FontWeight.Medium, Ink.Amber), Modifier.padding(top = 3.dp), lines = 1)
                    }
                    if (swim && board.next != null) {
                        Say(
                            if (timer?.rest == true) "아래 버튼 = 바로 시작" else "아래 버튼 = 체크",
                            words(11.5.sp, FontWeight.Medium, Ink.BlueText),
                            Modifier.padding(top = 3.dp),
                        )
                    }
                }
            }
            items(rows, key = { it.key }) { row ->
                RowCard(
                    row = row,
                    next = row.key == first,
                    leaving = leaving?.row?.key == row.key,
                    running = timer?.rest == false && timer.key == row.key,
                    spec = spec,
                    tap = { actions.tap(row) },
                    hold = { actions.hold(row) },
                )
            }
            if (rows.isEmpty()) {
                item(key = "empty") {
                    Say("다 했어요", words(17.sp, FontWeight.Bold), Modifier.padding(vertical = 10.dp))
                }
            }
            if (board.left.any { it.weighted }) {
                item(key = "hint") {
                    Say(
                        "줄을 길게 누르면 무게를 바꿀 수 있어요",
                        words(12.sp, FontWeight.Normal, Ink.Faint),
                        Modifier.fillMaxWidth().padding(horizontal = u(16), vertical = 4.dp).transformedHeight(this, spec),
                    )
                }
            }
            item(key = "gap") { Spacer(Modifier.height(4.dp)) }
            item(key = "add") {
                MenuCard(R.drawable.ic_plus, if (adding) "넣는 중" else "직접 추가", null, spec, actions.add)
            }
            if (board.done.isNotEmpty()) {
                item(key = "checked") {
                    MenuCard(R.drawable.ic_list, "완료한 것 ${board.done.size}개", null, spec, actions.checked)
                }
            }
            item(key = "finish") {
                MenuCard(R.drawable.ic_flag, "여기까지 하고 끝내기", null, spec, actions.finish)
            }
            item(key = "options") {
                MenuCard(R.drawable.ic_gear, "설정", null, spec, actions.options)
            }
            if (stale) again(link, spec, actions.send)
            if (link.signedOut) {
                item(key = "link") {
                    MenuCard(R.drawable.ic_undo, "다시 연결하기", "연결이 풀렸어요", spec, actions.connect)
                }
            } else if (link.waiting > 0 && !link.busy) {
                item(key = "link") {
                    Say(
                        "못 보낸 기록이 있어요\n인터넷이 되면 저절로 보내요",
                        words(12.sp, FontWeight.Normal, Ink.Faint),
                        Modifier
                            .clip(RoundedCornerShape(16.dp))
                            .combinedClickable(onClick = actions.send)
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                    )
                }
            }
        }
    }
}

@Composable
internal fun Head(title: String, left: Int, share: Float) {
    val shown by animateFloatAsState(share, tween(320), label = "share")
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Say(title, words(13.sp, FontWeight.Medium, Ink.Sub), lines = 1)
            Spacer(Modifier.width(6.dp))
            Say("남은 ${left}개", words(13.sp, FontWeight.Bold, Ink.White), lines = 1)
        }
        Spacer(Modifier.height(5.dp))
        Canvas(Modifier.size(width = u(76), height = 3.5.dp)) {
            val round = CornerRadius(size.height / 2)
            drawRoundRect(Ink.Track, cornerRadius = round)
            if (shown > 0f) {
                drawRoundRect(Ink.Blue, size = Size((size.width * shown).coerceAtLeast(size.height), size.height), cornerRadius = round)
            }
        }
        Spacer(Modifier.height(2.dp))
    }
}

@Composable
private fun MiniTimer(timer: WorkoutTimer, row: WorkoutRow?, open: () -> Unit) {
    val left by rememberLeft(timer)
    val ending = left <= ENDING_MS
    val back = when {
        ending -> Ink.AmberDeep
        timer.rest -> Ink.BlueDeep
        row?.hard == true -> Ink.CoralDeep
        else -> Ink.GreenDeep
    }
    val front = when {
        ending -> Ink.Amber
        timer.rest -> Ink.BlueText
        row?.hard == true -> Ink.CoralText
        else -> Ink.GreenText
    }
    LimitedFont(1.1f) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
            modifier = Modifier
                .padding(top = 2.dp, bottom = 2.dp)
                .width(u(140))
                .heightIn(min = 38.dp)
                .clip(RoundedCornerShape(50))
                .background(back)
                .combinedClickable(onClick = open)
                .padding(horizontal = 9.dp),
        ) {
            Say(if (timer.rest) "쉬는 중" else "하는 중", words(13.sp, FontWeight.Medium, front), lines = 1)
            Spacer(Modifier.width(7.dp))
            Say(clock(left), digits(20.sp, Ink.White), lines = 1)
            Spacer(Modifier.width(2.dp))
            Mark(R.drawable.ic_next, front, 16.dp)
        }
    }
}

@Composable
private fun TransformingLazyColumnItemScope.RowCard(
    row: WorkoutRow,
    next: Boolean,
    leaving: Boolean,
    running: Boolean,
    spec: TransformationSpec,
    tap: () -> Unit,
    hold: () -> Unit,
) {
    val touch = remember { MutableInteractionSource() }
    val pressed by touch.collectIsPressedAsState()
    val push by animateFloatAsState(if (pressed) 0.965f else 1f, tween(90), label = "push")
    val slide = remember { Animatable(0f) }
    val tick = remember { Animatable(0f) }
    LaunchedEffect(leaving) {
        if (leaving) {
            tick.animateTo(1f, tween(90))
            slide.animateTo(1f, tween(140, easing = FastOutLinearInEasing))
        } else {
            tick.snapTo(0f)
            slide.snapTo(0f)
        }
    }
    val ground = if (next) Ink.BlueCard else Ink.Card
    val soft = if (next) Color(0xFFD6E6FF) else Ink.Sub
    val spoken = listOfNotNull(row.title, row.amount.ifEmpty { null }, RowText.count(row), RowText.rest(row)).joinToString(", ")

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .animateItem(fadeOutSpec = null)
            .transformedHeight(this, spec)
            .graphicsLayer {
                scaleX = push
                scaleY = push
                translationX = slide.value * size.width
                alpha = 1f - slide.value * 0.7f
            }
            .slab(ground, RoundedCornerShape(26.dp), SurfaceTransformation(spec))
            .combinedClickable(
                interactionSource = touch,
                indication = null,
                role = Role.Checkbox,
                onClickLabel = if (row.timed) "시작" else "체크",
                onLongClickLabel = "자세히",
                onLongClick = hold,
                onClick = tap,
            )
            .semantics { contentDescription = spoken }
            .heightIn(min = 58.dp)
            .padding(start = 11.dp, end = 14.dp, top = 10.dp, bottom = 10.dp),
    ) {
        if (row.timed && !leaving) StartMark(next, running) else CheckMark(next, tick.value)
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            val parts = RowText.parts(row)
            Title(
                row.title,
                words(16.sp, FontWeight.Bold, Ink.White, TextAlign.Start, 1.2f),
                Modifier.fillMaxWidth(),
                lines = if (parts.isEmpty()) 3 else 2,
            )
            if (parts.isNotEmpty()) {
                Spacer(Modifier.height(1.dp))
                Parts(parts, words(13.sp, FontWeight.Medium, soft, TextAlign.Start, 1.28f), Modifier.fillMaxWidth())
            }
        }
    }
}

@Composable
fun CheckMark(next: Boolean, share: Float, sign: Color = if (next) Ink.BlueCard else Color(0xFF12161C)) {
    val ring = if (next) Ink.White else Color(0xFF6B7686)
    val fill = Ink.White
    Canvas(Modifier.size(27.dp)) {
        val line = 2.4.dp.toPx()
        drawCircle(ring, radius = size.minDimension / 2 - line / 2, style = Stroke(line))
        if (share > 0f) {
            drawCircle(fill, radius = size.minDimension / 2 * share.coerceAtLeast(0.4f))
            val path = Path().apply {
                moveTo(size.width * 0.29f, size.height * 0.52f)
                lineTo(size.width * 0.44f, size.height * 0.67f)
                lineTo(size.width * 0.72f, size.height * 0.35f)
            }
            val measure = PathMeasure().apply { setPath(path, false) }
            val part = Path()
            measure.getSegment(0f, measure.length * share, part, true)
            drawPath(part, sign, style = Stroke(3.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
    }
}

@Composable
private fun StartMark(next: Boolean, running: Boolean) {
    val ground = when {
        next -> Ink.White
        running -> Ink.Green
        else -> Color(0xFF39424F)
    }
    val sign = if (next) Ink.BlueCard else Ink.White
    Canvas(Modifier.size(27.dp)) {
        drawCircle(ground)
        val path = Path().apply {
            moveTo(size.width * 0.41f, size.height * 0.31f)
            lineTo(size.width * 0.41f, size.height * 0.69f)
            lineTo(size.width * 0.71f, size.height * 0.5f)
            close()
        }
        drawPath(path, sign)
        drawPath(path, sign, style = Stroke(2.dp.toPx(), join = StrokeJoin.Round))
    }
}

@Composable
fun TransformingLazyColumnItemScope.MenuCard(icon: Int, label: String, sub: String?, spec: TransformationSpec, tap: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .animateItem()
            .transformedHeight(this, spec)
            .slab(Ink.CardSoft, RoundedCornerShape(24.dp), SurfaceTransformation(spec))
            .combinedClickable(role = Role.Button, onClick = tap)
            .heightIn(min = 48.dp)
            .padding(horizontal = 14.dp, vertical = 8.dp),
    ) {
        Mark(icon, Ink.Faint, 21.dp)
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Say(label, words(14.sp, FontWeight.Medium, Ink.Main, TextAlign.Start), lines = 2)
            if (sub != null) Say(sub, words(12.sp, FontWeight.Normal, Ink.Faint, TextAlign.Start), lines = 2)
        }
    }
}
