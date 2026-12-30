package com.honestfamily.dashboard.wear.workout.ui

import android.os.SystemClock
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.wear.compose.foundation.lazy.TransformingLazyColumn
import androidx.wear.compose.foundation.lazy.TransformingLazyColumnScope
import androidx.wear.compose.foundation.lazy.TransformingLazyColumnState
import androidx.wear.compose.foundation.lazy.items
import androidx.wear.compose.foundation.lazy.rememberTransformingLazyColumnState
import androidx.wear.compose.material3.ButtonDefaults
import androidx.wear.compose.material3.EdgeButton
import androidx.wear.compose.material3.EdgeButtonSize
import androidx.wear.compose.material3.ScreenScaffold
import androidx.wear.compose.material3.SurfaceTransformation
import androidx.wear.compose.material3.SwitchButton
import androidx.wear.compose.material3.SwitchButtonDefaults
import androidx.wear.compose.material3.lazy.TransformationSpec
import androidx.wear.compose.material3.lazy.rememberTransformationSpec
import androidx.wear.compose.material3.lazy.transformedHeight
import com.honestfamily.dashboard.wear.BuildConfig
import com.honestfamily.dashboard.wear.R
import com.honestfamily.dashboard.wear.workout.Board
import com.honestfamily.dashboard.wear.workout.Day
import com.honestfamily.dashboard.wear.workout.Doc
import com.honestfamily.dashboard.wear.workout.Link
import com.honestfamily.dashboard.wear.workout.NextDay
import com.honestfamily.dashboard.wear.workout.Options
import com.honestfamily.dashboard.wear.workout.Outcome
import com.honestfamily.dashboard.wear.workout.RowText
import com.honestfamily.dashboard.wear.workout.WorkoutRow
import kotlinx.coroutines.delay

private const val STALE_MS = 1_200L
private const val TRY_MS = 900L

@Composable
fun Page(
    action: String? = null,
    size: EdgeButtonSize = EdgeButtonSize.Small,
    enabled: Boolean = true,
    onAction: () -> Unit = {},
    veil: Boolean = false,
    tone: Color = Ink.Blue,
    lead: Boolean = false,
    content: TransformingLazyColumnScope.(TransformationSpec) -> Unit,
) {
    val scroll = rememberTransformingLazyColumnState()
    StayOnTop(scroll, lead)
    val spec = rememberTransformationSpec()
    val padding = PaddingValues(start = u(12), end = u(12), top = u(26), bottom = u(44))
    val list: @Composable (PaddingValues) -> Unit = { inner ->
        TransformingLazyColumn(
            state = scroll,
            contentPadding = inner,
            verticalArrangement = Arrangement.spacedBy(5.dp),
            modifier = Modifier.fillMaxSize(),
        ) { content(spec) }
    }
    if (action == null) {
        ScreenScaffold(scrollState = scroll, contentPadding = padding) {
            list(it)
            if (veil) Veil(scroll)
        }
    } else {
        ScreenScaffold(
            scrollState = scroll,
            contentPadding = padding,
            edgeButtonSpacing = 8.dp,
            edgeButton = {
                EdgeButton(
                    onClick = onAction,
                    buttonSize = size,
                    enabled = enabled,
                    colors = ButtonDefaults.buttonColors(containerColor = tone, contentColor = Ink.White),
                ) {
                    Say(action, words(15.sp, FontWeight.Bold, Ink.White, line = 1.15f), lines = 2)
                }
            },
        ) {
            list(it)
            if (veil) Veil(scroll)
        }
    }
}

@Composable
internal fun StayOnTop(scroll: TransformingLazyColumnState, lead: Boolean) {
    val last = remember { booleanArrayOf(lead) }
    SideEffect {
        if (last[0] != lead && !scroll.canScrollBackward) scroll.requestScrollToItem(0)
        last[0] = lead
    }
}

@Composable
private fun Veil(scroll: TransformingLazyColumnState) {
    val above by animateFloatAsState(if (scroll.canScrollBackward) 1f else 0f, tween(160), label = "above")
    val below by animateFloatAsState(if (scroll.canScrollForward) 1f else 0f, tween(160), label = "below")
    Canvas(Modifier.fillMaxSize()) {
        val clear = Ink.Ground.copy(alpha = 0f)
        val reach = size.height * 0.21f
        if (above > 0f) drawRect(Brush.verticalGradient(0f to Ink.Ground, 0.36f to Ink.Ground, 1f to clear, endY = reach), size = Size(size.width, reach), alpha = above)
        if (below > 0f) drawRect(
            Brush.verticalGradient(0f to clear, 0.78f to Ink.Ground, 1f to Ink.Ground, startY = size.height - reach, endY = size.height),
            Offset(0f, size.height - reach),
            Size(size.width, reach),
            alpha = below,
        )
    }
}

internal fun TransformingLazyColumnScope.head(text: String, spec: TransformationSpec) = item(key = "head") {
    Say(
        text,
        words(17.sp, FontWeight.Bold, Ink.White),
        Modifier.fillMaxWidth().padding(horizontal = u(9)).transformedHeight(this, spec),
    )
}

internal fun TransformingLazyColumnScope.body(
    text: String,
    spec: TransformationSpec,
    color: Color = Ink.Sub,
    key: String = "body",
    side: Int = 5,
) = item(key = key) {
    Say(
        text,
        words(13.5.sp, FontWeight.Normal, color, line = 1.34f),
        Modifier.fillMaxWidth().padding(horizontal = u(side)).transformedHeight(this, spec),
    )
}

@Composable
internal fun rememberStale(link: Link): Boolean {
    var stale by remember { mutableStateOf(false) }
    LaunchedEffect(link.offline) {
        if (link.offline) delay(STALE_MS)
        stale = link.offline
    }
    return stale
}

internal fun TransformingLazyColumnScope.again(link: Link, spec: TransformationSpec, tap: () -> Unit) = item(key = "again") {
    var asked by remember { mutableStateOf(false) }
    LaunchedEffect(asked, link.busy) {
        if (asked) {
            delay(TRY_MS)
            asked = link.busy
        }
    }
    MenuCard(R.drawable.ic_undo, if (asked) "받는 중" else "다시 받기", "${link.need}\u00A0필요", spec) {
        asked = true
        tap()
    }
}

private fun TransformingLazyColumnScope.missed(link: Link, spec: TransformationSpec) =
    body("${link.why} · 새로\u00A0못\u00A0받음", spec, Ink.Amber, "stale", side = 14)

@Composable
fun OfflinePage(apart: Boolean, busy: Boolean, retry: () -> Unit) = MessagePage(
    if (apart) "폰과 끊겼어요" else "인터넷이 안 돼요",
    if (apart) "폰 블루투스나 와이파이를 켜\u00A0주세요" else "폰 데이터나 와이파이를 켜\u00A0주세요",
    "다시 시도",
    busy,
    retry,
)

@Composable
fun MessagePage(title: String, text: String, action: String, busy: Boolean = false, onAction: () -> Unit) {
    Page(action = if (busy) "불러오는 중" else action, enabled = !busy, onAction = onAction) { spec ->
        head(title, spec)
        body(text, spec)
    }
}

@Composable
fun LoadingPage(late: Boolean, text: String = "운동을 불러오는 중") {
    Box(Modifier.fillMaxSize().background(Ink.Ground), contentAlignment = Alignment.Center) {
        if (late) Say(text, words(14.sp, FontWeight.Medium, Ink.Sub))
    }
}

@Composable
fun PairPage(code: String?, failed: Boolean, retry: () -> Unit) {
    if (failed) {
        MessagePage("인터넷이 안 돼요", "폰이 가까이 있는지 보고 다시 눌러 주세요", "다시 시도", onAction = retry)
        return
    }
    Page { spec ->
        head("폰과 연결하기", spec)
        item(key = "code") {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .transformedHeight(this, spec)
                    .slab(Ink.Card, RoundedCornerShape(20.dp), SurfaceTransformation(spec))
                    .fillMaxWidth()
                    .heightIn(min = 50.dp),
            ) {
                if (code == null) {
                    Say("코드를 받는 중", words(14.sp, FontWeight.Medium, Ink.Sub))
                } else {
                    Say(code, words(fixed(u(27)), FontWeight.Bold, Ink.White).copy(letterSpacing = 0.1.em), lines = 1)
                }
            }
        }
        body("폰 대시보드 메뉴의 ‘워치 연결’에 이 코드를 넣어 주세요", spec)
    }
}

@Composable
fun AskPage(text: String = "시계 화면에서도 쉬는 시간이 보여요", allow: () -> Unit, later: () -> Unit) {
    Page { spec ->
        head("알림을 켤까요?", spec)
        body(text, spec)
        choice("켜기", Ink.BlueCard, Ink.White, spec, allow)
        choice("나중에", Ink.Card, Ink.Main, spec, later)
    }
}

@Composable
fun StopPage(left: Int, started: Boolean, stop: () -> Unit) {
    val calm = rememberCalm(500)
    Page(action = "끝내기", onAction = { if (calm()) stop() }) { spec ->
        head("여기까지 할까요?", spec)
        body(if (started) "남은 ${left}개는 안 한 걸로 기록돼요" else "체크 없이 끝내면 오늘 운동을 다 한 걸로 기록돼요", spec)
    }
}

@Composable
internal fun rememberCalm(ms: Long = 750): () -> Boolean {
    val opened = remember { SystemClock.elapsedRealtime() }
    return { SystemClock.elapsedRealtime() - opened > ms }
}

@Composable
fun FeelPage(board: Board, choose: (String) -> Unit, checked: () -> Unit) {
    val calm = rememberCalm()
    Page { spec ->
        head("오늘 어땠어요?", spec)
        choice("쉬웠다", Ink.GreenDeep, Ink.GreenText, spec) { if (calm()) choose("easy") }
        choice("딱 좋았다", Ink.BlueCard, Ink.White, spec) { if (calm()) choose("ok") }
        choice("힘들었다", Ink.CoralDeep, Ink.CoralText, spec) { if (calm()) choose("hard") }
        if (board.finished) {
            item(key = "gap") { Spacer(Modifier.height(4.dp)) }
            item(key = "checked") { MenuCard(R.drawable.ic_undo, "잘못 체크했어요", null, spec, checked) }
        }
    }
}

internal fun TransformingLazyColumnScope.choice(label: String, ground: Color, ink: Color, spec: TransformationSpec, tap: () -> Unit) = item(key = label) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .transformedHeight(this, spec)
            .slab(ground, RoundedCornerShape(50), SurfaceTransformation(spec))
            .clickable(role = Role.Button, onClick = tap)
            .fillMaxWidth(0.88f)
            .heightIn(min = u(40).coerceAtLeast(40.dp)),
    ) { Say(label, words(16.sp, FontWeight.Bold, ink), lines = 1) }
}

@Composable
fun DonePage(
    outcome: Outcome,
    next: NextDay?,
    today: String,
    canPull: Boolean,
    link: Link,
    connect: () -> Unit,
    again: () -> Unit,
    pull: () -> Unit,
) {
    val stale = rememberStale(link)
    Page { spec ->
        item(key = "badge") {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.transformedHeight(this, spec).size(u(34)).clip(CircleShape).background(Ink.Green),
            ) { Mark(R.drawable.ic_check, Color(0xFF032314), u(24)) }
        }
        head("수고하셨어요", spec)
        if (outcome.lines.isNotEmpty()) {
            item(key = "changes") {
                Column(
                    verticalArrangement = Arrangement.spacedBy(5.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .transformedHeight(this, spec)
                        .slab(Ink.CardSoft, RoundedCornerShape(22.dp), SurfaceTransformation(spec))
                        .padding(horizontal = 15.dp, vertical = 12.dp),
                ) {
                    Say("다음엔 이렇게 바뀌어요", words(12.sp, FontWeight.Medium, Ink.BlueText, TextAlign.Start))
                    outcome.lines.take(3).forEach { Say(it, words(13.5.sp, FontWeight.Medium, Ink.Main, TextAlign.Start, 1.3f)) }
                }
            }
        } else if (outcome.refusal != null) {
            body("이 운동은 기록되지 않았어요.\n${outcome.refusal}", spec)
        } else if (link.signedOut && !outcome.sent) {
            body("폰과 연결이 풀려서 기록을 아직 못 보냈어요", spec)
            item(key = "link") { MenuCard(R.drawable.ic_undo, "다시 연결하기", null, spec, connect) }
        } else if (!outcome.sent) {
            body("기록은 시계에 저장했어요. 인터넷이 되면 저절로 보내요.", spec)
        }
        upcoming(next, today, spec)
        if (canPull) {
            item(key = "pull") { MenuCard(R.drawable.ic_play, "다음 운동 당겨서 하기", null, spec, pull) }
        }
        if (stale && outcome.sent) {
            missed(link, spec)
            again(link, spec, again)
        }
    }
}

@Composable
fun RestPage(next: NextDay?, today: String, canPull: Boolean, link: Link, again: () -> Unit, pull: () -> Unit) {
    val stale = rememberStale(link)
    Page(lead = stale) { spec ->
        head("오늘은 쉬는 날이에요", spec)
        if (stale) missed(link, spec)
        upcoming(next, today, spec)
        if (canPull) {
            item(key = "pull") { MenuCard(R.drawable.ic_play, "다음 운동 당겨서 하기", null, spec, pull) }
        }
        if (stale) again(link, spec, again)
    }
}

private fun TransformingLazyColumnScope.upcoming(next: NextDay?, today: String, spec: TransformationSpec) {
    if (next == null) return
    item(key = "next") {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.fillMaxWidth().transformedHeight(this, spec).padding(vertical = 5.dp),
        ) {
            Say("다음 운동", words(12.sp, FontWeight.Medium, Ink.Faint))
            Say(next.title, words(16.sp, FontWeight.Bold, Ink.White))
            Say(Day.near(next.date, today), words(13.5.sp, FontWeight.Medium, Ink.BlueText))
        }
    }
}

@Composable
fun LatePage(doc: Doc, today: String, save: () -> Unit, drop: () -> Unit) {
    val board = doc.board
    val calm = rememberCalm(500)
    Page { spec ->
        head("못 끝낸 운동", spec)
        body("${Day.near(doc.date, today)} ${doc.title}\n${board.total}개 중 ${board.done.size}개 했어요", spec)
        choice("한 만큼 기록", Ink.BlueCard, Ink.White, spec) { if (calm()) save() }
        choice("기록 안 하기", Ink.Card, Ink.Main, spec) { if (calm()) drop() }
    }
}

@Composable
fun CheckedPage(board: Board, putBack: (WorkoutRow) -> Unit) {
    Page { spec ->
        head("완료한 것", spec)
        body(if (board.done.isEmpty()) "아직 체크한 게 없어요" else "누르면 다시 할 일로 돌아가요", spec)
        items(board.done, key = { it.key }) { row ->
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .animateItem()
                    .transformedHeight(this, spec)
                    .slab(Ink.CardSoft, RoundedCornerShape(24.dp), SurfaceTransformation(spec))
                    .clickable(role = Role.Checkbox) { putBack(row) }
                    .heightIn(min = 52.dp)
                    .padding(start = 12.dp, end = 14.dp, top = 8.dp, bottom = 8.dp),
            ) {
                CheckMark(true, 1f)
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Title(row.title, words(14.5.sp, FontWeight.Bold, Ink.Sub, TextAlign.Start, 1.2f), Modifier.fillMaxWidth())
                    val parts = listOfNotNull(row.amount.ifEmpty { null }, RowText.count(row))
                    if (parts.isNotEmpty()) Parts(parts, words(12.5.sp, FontWeight.Normal, Ink.Faint, TextAlign.Start), Modifier.fillMaxWidth())
                }
            }
        }
    }
}

@Composable
fun DetailPage(
    row: WorkoutRow,
    weigh: (Double) -> Unit,
    check: () -> Unit,
    start: () -> Unit,
    remove: () -> Unit,
) {
    Page(action = if (row.timed) "시작" else "체크", onAction = if (row.timed) start else check) { spec ->
        item(key = "head") {
            Title(
                row.title,
                words(17.sp, FontWeight.Bold, Ink.White),
                Modifier.fillMaxWidth().padding(horizontal = u(9)).transformedHeight(this, spec),
                lines = 3,
            )
        }
        if (row.weighted) item(key = "weight") { Weight(row, weigh, Modifier.transformedHeight(this, spec)) }
        val parts = if (row.weighted) {
            listOfNotNull(row.reps?.let { "${it}회" }, RowText.count(row), RowText.rest(row))
        } else {
            RowText.parts(row) + listOfNotNull(row.heart?.let { "심박 $it" })
        }
        if (parts.isNotEmpty()) {
            item(key = "parts") {
                Parts(parts, words(13.5.sp, FontWeight.Medium, Ink.BlueText), Modifier.fillMaxWidth().transformedHeight(this, spec))
            }
        }
        if (row.cue.isNotEmpty()) body(row.cue, spec, Ink.Main, side = 15)
        if (row.timed) item(key = "just") { MenuCard(R.drawable.ic_check, "시간 안 재고 체크", null, spec, check) }
        if (row.kind == WorkoutRow.EXTRA) item(key = "remove") { MenuCard(R.drawable.ic_close, "이 운동 지우기", null, spec, remove) }
    }
}

@Composable
private fun Weight(row: WorkoutRow, weigh: (Double) -> Unit, modifier: Modifier) {
    val now = row.weight ?: return
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
            Step(R.drawable.ic_minus, "무게 줄이기") { weigh((now - row.increment).coerceAtLeast(0.0)) }
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.weight(1f)) {
                val hand = when (row.unit) {
                    "kg_each" -> "한 손"
                    "kg_one" -> "덤벨 1개"
                    else -> null
                }
                if (hand != null) Say(hand, words(12.sp, FontWeight.Medium, Ink.Sub), lines = 1)
                Say(RowText.kg(now), digits(23.sp, Ink.White), lines = 1)
            }
            Step(R.drawable.ic_plus, "무게 늘리기") { weigh((now + row.increment).coerceAtMost(500.0)) }
        }
        if (row.of > 1) {
            Spacer(Modifier.height(3.dp))
            Say("남은 세트에도 적용돼요", words(12.sp, FontWeight.Normal, Ink.Faint))
        }
    }
}

@Composable
private fun Step(icon: Int, spoken: String, tap: () -> Unit) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(u(46).coerceAtLeast(44.dp))
            .clip(CircleShape)
            .background(Ink.Track)
            .clickable(role = Role.Button, onClick = tap)
            .semantics { contentDescription = spoken },
    ) { Mark(icon, Ink.White, 26.dp) }
}

@Composable
fun OptionsPage(options: Options, muted: () -> Boolean, set: (Options) -> Unit, listen: () -> Unit) {
    val silent = remember(options.sound) { muted() }
    var asked by remember { mutableStateOf(false) }
    Page { spec ->
        head("설정", spec)
        toggle("소리", if (options.sound && (silent || (asked && muted()))) "시계 소리 크기가 0이에요" else null, options.sound, spec) { set(options.copy(sound = it)) }
        toggle("진동", null, options.vibration, spec) { set(options.copy(vibration = it)) }
        toggle("쉬는 동안 화면 켜 두기", null, options.screenOn, spec) { set(options.copy(screenOn = it)) }
        item(key = "listen") {
            MenuCard(R.drawable.ic_sound, "소리와 진동 확인", null, spec) {
                asked = true
                listen()
            }
        }
        body("버전 ${BuildConfig.VERSION_NAME}", spec, Ink.Faint, "version")
    }
}

internal fun TransformingLazyColumnScope.toggle(
    label: String,
    sub: String?,
    on: Boolean,
    spec: TransformationSpec,
    tone: Color = Ink.Blue,
    set: (Boolean) -> Unit,
) = item(key = label) {
    SwitchButton(
        checked = on,
        onCheckedChange = set,
        transformation = SurfaceTransformation(spec),
        modifier = Modifier.fillMaxWidth().transformedHeight(this, spec),
        colors = SwitchButtonDefaults.switchButtonColors(
            checkedContainerColor = Ink.Card,
            checkedContentColor = Ink.Main,
            checkedThumbColor = Ink.White,
            checkedThumbIconColor = tone,
            checkedTrackColor = tone,
            checkedTrackBorderColor = tone,
            uncheckedContainerColor = Ink.CardSoft,
            uncheckedContentColor = Ink.Sub,
            uncheckedThumbColor = Ink.Faint,
            uncheckedTrackColor = Ink.Track,
            uncheckedTrackBorderColor = Ink.Faint,
        ),
        secondaryLabel = sub?.let { text -> { Say(text, words(12.sp, FontWeight.Medium, Ink.Amber, TextAlign.Start)) } },
        label = { Say(label, words(14.5.sp, FontWeight.Medium, if (on) Ink.Main else Ink.Sub, TextAlign.Start)) },
    )
}
