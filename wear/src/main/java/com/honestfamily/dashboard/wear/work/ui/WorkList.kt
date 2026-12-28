package com.honestfamily.dashboard.wear.work.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.foundation.lazy.TransformingLazyColumn
import androidx.wear.compose.foundation.lazy.TransformingLazyColumnItemScope
import androidx.wear.compose.foundation.lazy.items
import androidx.wear.compose.foundation.lazy.rememberTransformingLazyColumnState
import androidx.wear.compose.material3.ScreenScaffold
import androidx.wear.compose.material3.SurfaceTransformation
import androidx.wear.compose.material3.Text
import androidx.wear.compose.material3.lazy.TransformationSpec
import androidx.wear.compose.material3.lazy.rememberTransformationSpec
import androidx.wear.compose.material3.lazy.transformedHeight
import com.honestfamily.dashboard.wear.R
import com.honestfamily.dashboard.wear.work.Ai
import com.honestfamily.dashboard.wear.work.Status
import com.honestfamily.dashboard.wear.work.Step
import com.honestfamily.dashboard.wear.work.Tone
import com.honestfamily.dashboard.wear.work.WorkHome
import com.honestfamily.dashboard.wear.work.WorkItem
import com.honestfamily.dashboard.wear.work.WorkLink
import com.honestfamily.dashboard.wear.work.WorkText
import com.honestfamily.dashboard.wear.workout.ui.CheckMark
import com.honestfamily.dashboard.wear.workout.ui.Head
import com.honestfamily.dashboard.wear.workout.ui.Ink
import com.honestfamily.dashboard.wear.workout.ui.LEAVE_MS
import com.honestfamily.dashboard.wear.workout.ui.MenuCard
import com.honestfamily.dashboard.wear.workout.ui.Say
import com.honestfamily.dashboard.wear.workout.ui.Title
import com.honestfamily.dashboard.wear.workout.ui.drift
import com.honestfamily.dashboard.wear.workout.ui.fits
import com.honestfamily.dashboard.wear.workout.ui.fixed
import com.honestfamily.dashboard.wear.workout.ui.slab
import com.honestfamily.dashboard.wear.workout.ui.u
import com.honestfamily.dashboard.wear.workout.ui.words
import kotlinx.coroutines.delay

class WorkMoves(
    val done: (WorkItem) -> Unit,
    val open: (WorkItem) -> Unit,
    val read: (Long) -> Unit,
    val add: () -> Unit,
    val others: () -> Unit,
    val late: () -> Unit,
    val tomorrow: () -> Unit,
    val finished: () -> Unit,
    val options: () -> Unit,
    val connect: () -> Unit,
    val send: () -> Unit,
)

object Hue {
    val Plate = Color(0x73000000)
    val GreenCard = Color(0xFF0D7A4E)
    val AmberCard = Color(0xFF8A5A00)
    val CoralCard = Color(0xFFA83C24)

    fun card(tone: Tone?): Color = when (tone) {
        Tone.GOOD -> GreenCard
        Tone.WARN -> AmberCard
        Tone.BAD -> CoralCard
        else -> Ink.BlueCard
    }

    fun soft(tone: Tone?): Color = when (tone) {
        Tone.GOOD -> Color(0xFFCDF6E1)
        Tone.WARN -> Color(0xFFFFE7B3)
        Tone.BAD -> Color(0xFFFFDDD3)
        else -> Color(0xFFD6E6FF)
    }

    fun text(tone: Tone): Color = when (tone) {
        Tone.GOOD -> Ink.GreenText
        Tone.WARN -> Ink.Amber
        Tone.BAD -> Ink.CoralText
        Tone.BLUE -> Ink.BlueText
        Tone.FAINT -> Ink.Faint
        Tone.PLAIN -> Ink.Sub
    }
}

private class Gone(val item: WorkItem, val index: Int)

private class SeenRows(var rows: List<WorkItem>)

private class Rows(val list: List<WorkItem>, val gone: Long?)

@Composable
private fun rememberRows(rows: List<WorkItem>, left: Long?, moved: List<WorkItem> = emptyList()): Rows {
    val seen = remember { SeenRows(rows) }
    var gone by remember { mutableStateOf<Gone?>(null) }
    if (seen.rows !== rows) {
        val at = seen.rows.indexOfFirst { it.id == left }
        if (at >= 0 && (rows + moved).none { it.id == left }) gone = Gone(seen.rows[at], at)
        seen.rows = rows
    }
    LaunchedEffect(gone) {
        if (gone != null) {
            delay(LEAVE_MS)
            gone = null
        }
    }
    val out = gone?.takeIf { g -> (rows + moved).none { it.id == g.item.id } } ?: return Rows(rows, null)
    return Rows(rows.toMutableList().apply { add(out.index.coerceAtMost(rows.size), out.item) }, out.item.id)
}

@Composable
fun WorkList(ready: WorkHome.Ready, link: WorkLink, left: Long?, lifted: Long?, near: (Boolean) -> Unit, moves: WorkMoves) {
    val line = ready.lineup
    val scroll = rememberTransformingLazyColumnState()
    val spec = rememberTransformationSpec()
    val rows = rememberRows(line.mine, left, line.busy)
    val top = if (link.signedOut) LOST else line.mine.firstOrNull()?.id
    var seenTop by rememberSaveable { mutableStateOf(top) }
    var atTop by remember(scroll) { mutableStateOf(scroll.anchorItemIndex <= NEAR) }
    LaunchedEffect(scroll) {
        near(atTop)
        var moved = false
        snapshotFlow { scroll.isScrollInProgress to (scroll.anchorItemIndex <= NEAR) }.collect { (moving, close) ->
            if (moving || moved) {
                atTop = close
                near(close)
            }
            moved = moving
        }
    }
    LaunchedEffect(top, (line.mine + line.busy).map { it.id }) {
        if (rows.gone != null) delay(LEAVE_MS)
        val fresh = top != seenTop
        seenTop = top
        if ((fresh && top == lifted) || (atTop && (fresh || scroll.anchorItemIndex > NEAR))) scroll.animateScrollToItem(0)
    }

    ScreenScaffold(
        scrollState = scroll,
        contentPadding = PaddingValues(start = u(9), end = u(9), top = u(21) + ((LocalDensity.current.fontScale - 1f).coerceAtLeast(0f) * 14).dp, bottom = u(44)),
    ) { padding ->
        TransformingLazyColumn(
            state = scroll,
            contentPadding = padding,
            verticalArrangement = Arrangement.spacedBy(5.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            item(key = "head") {
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                    Head("업무", line.left, line.share)
                    if (link.offline || ready.now - link.fetchedAt > OLD_MS) {
                        Say("${WorkText.ago(ready.now - link.fetchedAt)} 내용이에요", words(11.5.sp, FontWeight.Medium, Ink.Amber), Modifier.padding(top = 2.dp), lines = 1)
                    }
                }
            }
            if (link.signedOut) {
                item(key = "link") { MenuCard(R.drawable.ic_phone, "다시 연결하기", "폰과 연결이 풀렸어요", spec, moves.connect) }
            }
            items(rows.list, key = { it.id }) { item ->
                WorkRow(
                    item = item,
                    status = WorkText.status(item, ready.now, item.id in line.fresh),
                    parts = listOfNotNull(WorkText.later(item, ready.now)),
                    first = item.id == rows.list.first().id,
                    leaving = item.id == rows.gone,
                    spec = spec,
                    done = { moves.done(item) },
                    open = { moves.open(item) },
                    read = { moves.read(item.id) },
                )
            }
            if (rows.list.isEmpty()) {
                item(key = "empty") {
                    Say(
                        when {
                            line.busy.isNotEmpty() -> "지금 할 일은 없어요"
                            line.done.isNotEmpty() -> "오늘 할 일을\n다 했어요"
                            else -> "오늘 할 일이 없어요"
                        },
                        words(17.sp, FontWeight.Bold),
                        Modifier.padding(vertical = 12.dp).transformedHeight(this, spec).drift(SurfaceTransformation(spec)),
                    )
                }
            }
            if (line.others.isNotEmpty()) {
                item(key = "others") { MenuCard(R.drawable.ic_check, "AI가 끝낸 다른 일 ${line.others.size}개", null, spec, moves.others) }
            }
            if (line.busy.isNotEmpty()) {
                item(key = "busy") {
                    Say(
                        "AI에게 맡긴 일 ${line.busy.size}개",
                        words(12.5.sp, FontWeight.Bold, Ink.BlueText),
                        Modifier.fillMaxWidth().padding(top = 7.dp, bottom = 1.dp).transformedHeight(this, spec).drift(SurfaceTransformation(spec)),
                    )
                }
                items(line.busy, key = { it.id }) { item ->
                    BusyRow(item, WorkText.status(item, ready.now, false), spec, { moves.read(item.id) }) { moves.open(item) }
                }
            }
            if (line.left > 0) {
                item(key = "hint") {
                    Say(
                        "줄을 길게 누르면 본문이 보여요",
                        words(12.sp, FontWeight.Normal, Ink.Faint),
                        Modifier.fillMaxWidth().padding(horizontal = u(16), vertical = 4.dp).transformedHeight(this, spec),
                    )
                }
            }
            item(key = "gap") { Spacer(Modifier.height(4.dp)) }
            item(key = "add") { MenuCard(R.drawable.ic_mic, "말로 추가", null, spec, moves.add) }
            if (line.late.isNotEmpty()) {
                item(key = "late") { MenuCard(R.drawable.ic_clock, "밀린 일 ${line.late.size}개", null, spec, moves.late) }
            }
            if (line.tomorrow.isNotEmpty()) {
                item(key = "tomorrow") { MenuCard(R.drawable.ic_right, "내일 할 일 ${line.tomorrow.size}개", null, spec, moves.tomorrow) }
            }
            if (line.done.isNotEmpty()) {
                item(key = "finished") { MenuCard(R.drawable.ic_list, "끝낸 일 ${line.done.size}개", null, spec, moves.finished) }
            }
            item(key = "options") { MenuCard(R.drawable.ic_gear, "설정", null, spec, moves.options) }
            if (link.waiting && link.offline && !link.signedOut) {
                item(key = "unsent") {
                    Say(
                        "못 보낸 것이 있어요\n인터넷이 되면 저절로 보내요",
                        words(12.sp, FontWeight.Normal, Ink.Faint),
                        Modifier.clip(RoundedCornerShape(16.dp)).clickable(onClick = moves.send).padding(horizontal = 8.dp, vertical = 6.dp),
                    )
                }
            }
        }
    }
}

@Composable
fun SidePage(title: String, text: String, items: List<WorkItem>, ready: WorkHome.Ready, left: Long?, done: (WorkItem) -> Unit, open: (WorkItem) -> Unit, read: (Long) -> Unit) {
    val scroll = rememberTransformingLazyColumnState()
    val spec = rememberTransformationSpec()
    val rows = rememberRows(items, left)
    ScreenScaffold(
        scrollState = scroll,
        contentPadding = PaddingValues(start = u(9), end = u(9), top = u(26), bottom = u(44)),
    ) { padding ->
        TransformingLazyColumn(
            state = scroll,
            contentPadding = padding,
            verticalArrangement = Arrangement.spacedBy(5.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            item(key = "head") {
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth().padding(bottom = 3.dp)) {
                    Say(title, words(17.sp, FontWeight.Bold, Ink.White))
                    Say(if (rows.list.isEmpty()) "남은 게 없어요" else text, words(13.5.sp, FontWeight.Normal, Ink.Sub, line = 1.34f), Modifier.padding(horizontal = u(9)))
                }
            }
            items(rows.list, key = { it.id }) { item ->
                val status = WorkText.status(item, ready.now, item.id in ready.lineup.fresh)
                val day = WorkText.day(item, ready.lineup.today).takeIf { item !in ready.lineup.tomorrow }
                WorkRow(
                    item = item,
                    status = status,
                    parts = listOfNotNull(day, WorkText.later(item, ready.now)),
                    first = false,
                    leaving = item.id == rows.gone,
                    spec = spec,
                    done = { done(item) },
                    open = { open(item) },
                    read = { read(item.id) },
                )
            }
        }
    }
}

@Composable
private fun TransformingLazyColumnItemScope.WorkRow(
    item: WorkItem,
    status: Status?,
    parts: List<String>,
    first: Boolean,
    leaving: Boolean,
    spec: TransformationSpec,
    done: () -> Unit,
    open: () -> Unit,
    read: () -> Unit,
) {
    val touch = remember { MutableInteractionSource() }
    val ring = remember { MutableInteractionSource() }
    val pressed by touch.collectIsPressedAsState()
    val held by ring.collectIsPressedAsState()
    val push by animateFloatAsState(if (pressed) 0.965f else 1f, tween(90), label = "push")
    val squeeze by animateFloatAsState(if (held) 0.86f else 1f, tween(90), label = "squeeze")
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
    val tone = status?.tone
    val ground = if (first) Hue.card(tone) else Ink.Card
    val busy = item.ai?.busy == true
    val finish = if (item.loose) Step.CHECK else Step.DONE
    val spoken = (listOfNotNull(item.project, item.title, status?.text) + parts).joinToString(", ")

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .animateItem(fadeOutSpec = null)
            .transformedHeight(this, spec)
            .graphicsLayer {
                scaleX = push
                scaleY = push
                translationX = slide.value * size.width
                alpha = (1f - slide.value * 0.7f) * (if (item.waiting) 0.55f else 1f)
            }
            .slab(ground, RoundedCornerShape(26.dp), SurfaceTransformation(spec))
            .combinedClickable(
                interactionSource = touch,
                indication = null,
                role = Role.Button,
                onClickLabel = "열기",
                onLongClickLabel = "본문 보기",
                onLongClick = read,
                onClick = open,
            )
            .semantics { contentDescription = spoken },
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 60.dp)
                .padding(start = 11.dp, end = 13.dp, top = 9.dp, bottom = 9.dp),
        ) {
            Box(
                Modifier.graphicsLayer {
                    scaleX = squeeze
                    scaleY = squeeze
                },
            ) { if (busy) AiMark() else CheckMark(first, tick.value, if (first) ground else Color(0xFF12161C)) }
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                if (first && item.project != null) {
                    ProjectLine(item.project, tint(item.color), modifier = Modifier.clip(RoundedCornerShape(9.dp)).background(Hue.Plate).padding(horizontal = 7.dp, vertical = 2.dp))
                    Spacer(Modifier.height(3.dp))
                } else {
                    ProjectLine(item.project, tint(item.color), none = if (first) Hue.soft(tone) else Ink.Faint)
                }
                Title(item.title, words(16.sp, FontWeight.Bold, Ink.White, TextAlign.Start, 1.2f), Modifier.fillMaxWidth(), lines = if (first) 3 else 2)
                if (status != null || parts.isNotEmpty()) {
                    Spacer(Modifier.height(1.dp))
                    SubLine(status, parts, if (first) Hue.soft(tone) else null)
                }
            }
        }
        if (!busy) {
            Box(Modifier.matchParentSize()) {
                Box(
                    Modifier
                        .fillMaxHeight()
                        .width(50.dp)
                        .combinedClickable(
                            interactionSource = ring,
                            indication = null,
                            role = Role.Checkbox,
                            onClickLabel = finish.label,
                            onLongClickLabel = "본문 보기",
                            onLongClick = read,
                            onClick = done,
                        )
                        .semantics { contentDescription = "${item.title} ${finish.label}" },
                )
            }
        }
    }
}

@Composable
private fun TransformingLazyColumnItemScope.BusyRow(item: WorkItem, status: Status?, spec: TransformationSpec, read: () -> Unit, open: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .animateItem()
            .transformedHeight(this, spec)
            .slab(Ink.CardSoft, RoundedCornerShape(24.dp), SurfaceTransformation(spec))
            .combinedClickable(role = Role.Button, onClickLabel = "열기", onLongClickLabel = "본문 보기", onLongClick = read, onClick = open)
            .heightIn(min = 52.dp)
            .padding(start = 12.dp, end = 13.dp, top = 8.dp, bottom = 8.dp),
    ) {
        AiMark(item.ai?.state == Ai.BOOK)
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            ProjectLine(item.project, tint(item.color))
            Title(item.title, words(14.5.sp, FontWeight.Bold, Ink.Sub, TextAlign.Start, 1.2f), Modifier.fillMaxWidth(), lines = 2)
            if (status != null) SubLine(status, emptyList(), null)
        }
    }
}

@Composable
private fun SubLine(status: Status?, parts: List<String>, soft: Color?) {
    val measurer = rememberTextMeasurer()
    val plain = words(13.sp, FontWeight.Medium, soft ?: Ink.Sub, TextAlign.Start, 1.28f)
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val width = constraints.maxWidth
        val (head, tail) = remember(status, parts, width, plain) {
            val fit = { text: String -> fits(measurer, text, plain.copy(fontWeight = FontWeight.Bold), width, 1) }
            val head = status?.let { s -> (listOf(s.text) + s.shorter).let { all -> all.firstOrNull(fit) ?: all.last() } } ?: parts.first()
            var line = head
            for (part in if (status == null) parts.drop(1) else parts) {
                val next = "$line · $part"
                if (!fit(next)) break
                line = next
            }
            head to line.removePrefix(head)
        }
        Text(
            text = buildAnnotatedString {
                if (status == null) {
                    append(head)
                } else {
                    withStyle(SpanStyle(color = soft ?: Hue.text(status.tone), fontWeight = FontWeight.Bold)) { append(head) }
                }
                append(tail)
            },
            style = plain,
            color = plain.color,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun AiMark(resting: Boolean = false) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier.size(27.dp).clip(CircleShape).background(if (resting) Ink.Track else Ink.BlueDeep),
    ) { Say("AI", words(fixed(12.dp), FontWeight.Bold, if (resting) Ink.Sub else Ink.BlueText, line = 1f), lines = 1) }
}

private const val OLD_MS = 5L * 60 * 1000
private const val NEAR = 3
private const val LOST = 0L
