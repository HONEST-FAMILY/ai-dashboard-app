package com.honestfamily.dashboard.wear.work.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.foundation.lazy.TransformingLazyColumnScope
import androidx.wear.compose.foundation.lazy.items
import androidx.wear.compose.material3.SurfaceTransformation
import androidx.wear.compose.material3.lazy.TransformationSpec
import androidx.wear.compose.material3.lazy.transformedHeight
import com.honestfamily.dashboard.wear.BuildConfig
import com.honestfamily.dashboard.wear.R
import com.honestfamily.dashboard.wear.work.DoneItem
import com.honestfamily.dashboard.wear.work.Lost
import com.honestfamily.dashboard.wear.work.Project
import com.honestfamily.dashboard.wear.work.Step
import com.honestfamily.dashboard.wear.work.WorkHome
import com.honestfamily.dashboard.wear.work.WorkItem
import com.honestfamily.dashboard.wear.work.WorkOptions
import com.honestfamily.dashboard.wear.work.WorkText
import com.honestfamily.dashboard.wear.workout.ui.CheckMark
import com.honestfamily.dashboard.wear.workout.ui.Ink
import com.honestfamily.dashboard.wear.workout.ui.Mark
import com.honestfamily.dashboard.wear.workout.ui.MenuCard
import com.honestfamily.dashboard.wear.workout.ui.Page
import com.honestfamily.dashboard.wear.workout.ui.Say
import com.honestfamily.dashboard.wear.workout.ui.Title
import com.honestfamily.dashboard.wear.workout.ui.body
import com.honestfamily.dashboard.wear.workout.ui.fits
import com.honestfamily.dashboard.wear.workout.ui.head
import com.honestfamily.dashboard.wear.workout.ui.rememberCalm
import com.honestfamily.dashboard.wear.workout.ui.slab
import com.honestfamily.dashboard.wear.workout.ui.toggle
import com.honestfamily.dashboard.wear.workout.ui.u
import com.honestfamily.dashboard.wear.workout.ui.words

class ItemMoves(
    val done: () -> Unit,
    val speak: () -> Unit,
    val hand: () -> Unit,
    val order: (String) -> Unit,
    val first: () -> Unit,
    val last: () -> Unit,
    val today: () -> Unit,
    val tomorrow: () -> Unit,
    val phone: (Long) -> Unit,
    val read: (Boolean) -> Unit,
)

@Composable
fun LostPage(lost: List<Lost>, close: () -> Unit) {
    Page(action = "알겠어요", onAction = close) { spec ->
        head("안 됐어요", spec)
        lost.groupBy { it.why }.forEach { (why, same) ->
            same.forEach { one ->
                item(key = "title ${one.title}") {
                    Say(
                        one.title,
                        words(14.sp, FontWeight.Bold, Ink.Main),
                        Modifier.fillMaxWidth().padding(horizontal = u(7)).padding(top = 3.dp).transformedHeight(this, spec),
                        lines = 1,
                    )
                }
            }
            body(why, spec, key = "why $why")
        }
    }
}

@Composable
fun ItemPage(item: WorkItem, ready: WorkHome.Ready, moves: ItemMoves) {
    val calm = rememberCalm(CALM_MS)
    val line = ready.lineup
    val ai = item.ai
    val status = WorkText.status(item, ready.now, item.id in line.fresh)
    val time = listOfNotNull(WorkText.day(item, line.today), WorkText.later(item, ready.now)).joinToString(" · ")
    val here = item.date <= line.today && item.lastDay >= line.today
    val steps = Step.of(item, here)
    val tap = { act: () -> Unit -> { if (calm()) act() } }
    Page { spec ->
        item(key = "head") {
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                ProjectLine(item.project, tint(item.color), 14f, TextAlign.Center, Modifier.padding(horizontal = u(17)))
                Say(item.title, words(17.sp, FontWeight.Bold, Ink.White), Modifier.padding(horizontal = u(7)), lines = 7)
                if (time.isNotEmpty()) Say(time, words(12.5.sp, FontWeight.Medium, Ink.Faint), Modifier.padding(horizontal = u(7)), lines = 2)
                if (status != null) Say(status.text, words(13.5.sp, FontWeight.Bold, Hue.text(status.tone)), Modifier.padding(horizontal = u(7), vertical = 2.dp))
            }
        }
        val told = ai != null && !ai.busy && (ai.summary != null || ai.todo.isNotEmpty())
        if (ai != null && told) {
            card("report", spec, { moves.read(true) }) {
                if (ai.summary != null) Say(ai.summary, words(14.sp, FontWeight.Medium, Ink.Main, TextAlign.Start, 1.36f))
                if (ai.todo.isNotEmpty()) {
                    Say("내가 할 일", words(12.5.sp, FontWeight.Bold, Ink.Amber, TextAlign.Start), Modifier.padding(top = if (ai.summary == null) 0.dp else 4.dp))
                    ai.todo.forEach { Say("· $it", words(13.5.sp, FontWeight.Medium, Ink.Main, TextAlign.Start, 1.32f)) }
                }
                More("AI 보고 전부 보기")
            }
        }
        steps.forEachIndexed { at, step ->
            val act: () -> Unit = when (step) {
                Step.DONE, Step.CHECK -> moves.done
                Step.TODAY -> moves.today
                Step.HAND -> moves.hand
                Step.SPEAK, Step.ANSWER, Step.MORE -> moves.speak
                Step.GO_ON, Step.AGAIN -> ({ moves.order(step.words!!) })
                Step.PHONE -> ({ item.issue?.let(moves.phone) })
            }
            button(step.label, icon(step), if (at == 0) Ink.BlueCard else Ink.Card, if (at == 0) Ink.White else Ink.Main, spec, tap(act))
        }
        item(key = "gap") { Spacer(Modifier.height(3.dp)) }
        if (item.note != null) {
            card("note", spec, { moves.read(false) }) {
                Say("본문", words(12.5.sp, FontWeight.Bold, Ink.Amber, TextAlign.Start))
                Say(item.note, words(13.5.sp, FontWeight.Medium, Ink.Main, TextAlign.Start, 1.36f), lines = 6)
                More("본문 전부 보기")
            }
        }
        if (ai?.busy != true && !item.loose) {
            if (line.mine.firstOrNull()?.id != item.id) item(key = "first") { MenuCard(R.drawable.ic_up, "먼저 하기", null, spec, tap(moves.first)) }
            if (here) {
                item(key = "last") { MenuCard(R.drawable.ic_down, "나중에 하기", null, spec, tap(moves.last)) }
            } else if (Step.TODAY !in steps) {
                item(key = "today") { MenuCard(icon(Step.TODAY), Step.TODAY.label, null, spec, tap(moves.today)) }
            }
        }
        if (item.lastDay <= line.today && !item.loose) {
            item(key = "tomorrow") { MenuCard(R.drawable.ic_right, "내일로 미루기", null, spec, tap(moves.tomorrow)) }
        }
        if (item.issue != null && Step.PHONE !in steps) {
            item(key = "phone") { MenuCard(R.drawable.ic_phone, "폰에서 보기", null, spec, tap { moves.phone(item.issue) }) }
        }
    }
}

@Composable
fun HandPage(item: WorkItem, go: () -> Unit, speak: () -> Unit) {
    val calm = rememberCalm(CALM_MS)
    Page { spec ->
        head("AI에게 시키기", spec)
        body(listOfNotNull(item.project, item.title).joinToString("\n"), spec, Ink.Sub, side = 8)
        button("이대로 시키기", R.drawable.ic_play, Ink.BlueCard, Ink.White, spec) { if (calm()) go() }
        button("말로 덧붙이기", R.drawable.ic_mic, Ink.Card, Ink.Main, spec) { if (calm()) speak() }
    }
}

@Composable
fun PickPage(projects: List<Project>, pick: (Project) -> Unit) {
    val calm = rememberCalm(CALM_MS)
    Page { spec ->
        head("어느 프로젝트\n일인가요?", spec)
        if (projects.isEmpty()) body("폰에서 프로젝트를 먼저 정해 주세요", spec)
        items(projects, key = { it.id }) { project ->
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .transformedHeight(this, spec)
                    .slab(Ink.Card, RoundedCornerShape(24.dp), SurfaceTransformation(spec))
                    .clickable(role = Role.Button) { if (calm()) pick(project) }
                    .heightIn(min = 48.dp)
                    .padding(horizontal = 16.dp, vertical = 8.dp),
            ) { Say(project.name, words(15.sp, FontWeight.Bold, Ink.Main, TextAlign.Start), lines = 2) }
        }
    }
}

@Composable
fun FinishedPage(done: List<DoneItem>, putBack: (DoneItem) -> Unit, read: (DoneItem) -> Unit) {
    Page { spec ->
        head("끝낸 일", spec)
        body(if (done.isEmpty()) "아직 끝낸 게 없어요" else "누르면 다시 할 일로 돌아가고\n길게 누르면 본문이 보여요", spec)
        items(done, key = { it.id }) { item ->
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .animateItem()
                    .transformedHeight(this, spec)
                    .slab(Ink.CardSoft, RoundedCornerShape(24.dp), SurfaceTransformation(spec))
                    .combinedClickable(role = Role.Checkbox, onClickLabel = "다시 할 일로", onLongClickLabel = "본문 보기", onLongClick = { read(item) }) { putBack(item) }
                    .heightIn(min = 52.dp)
                    .padding(start = 12.dp, end = 14.dp, top = 8.dp, bottom = 8.dp),
            ) {
                CheckMark(true, 1f)
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    ProjectLine(item.project, tint(item.color).copy(alpha = 0.8f))
                    Title(item.title, words(14.5.sp, FontWeight.Bold, Ink.Sub, TextAlign.Start, 1.2f), Modifier.fillMaxWidth())
                }
            }
        }
    }
}

@Composable
fun WorkOptionsPage(options: WorkOptions, allowed: Boolean, set: (Boolean) -> Unit, feel: () -> Boolean) {
    var mute by remember { mutableStateOf(false) }
    Page { spec ->
        head("설정", spec)
        toggle("AI 일이 끝나면 알리기", if (options.notice && !allowed) "워치 설정에서 알림을 켜 주세요" else null, options.notice, spec, set = set)
        item(key = "feel") { MenuCard(R.drawable.ic_buzz, "진동 확인", if (mute) "방해 금지나 무음이라 안 울려요" else null, spec) { mute = !feel() } }
        body("버전 ${BuildConfig.VERSION_NAME}", spec, Ink.Faint, "version")
    }
}

@Composable
private fun More(text: String) = Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 2.dp)) {
    Say(text, words(13.sp, FontWeight.Bold, Ink.BlueText, TextAlign.Start), lines = 1)
    Mark(R.drawable.ic_next, Ink.BlueText, 14.dp)
}

private fun TransformingLazyColumnScope.card(key: String, spec: TransformationSpec, open: () -> Unit, content: @Composable () -> Unit) = item(key = key) {
    Column(
        verticalArrangement = Arrangement.spacedBy(4.dp),
        modifier = Modifier
            .fillMaxWidth()
            .transformedHeight(this, spec)
            .slab(Ink.CardSoft, RoundedCornerShape(22.dp), SurfaceTransformation(spec))
            .combinedClickable(role = Role.Button, onClickLabel = "전부 보기", onLongClickLabel = "전부 보기", onLongClick = open, onClick = open)
            .padding(horizontal = 15.dp, vertical = 12.dp),
    ) { content() }
}

internal fun TransformingLazyColumnScope.button(label: String, icon: Int, ground: Color, ink: Color, spec: TransformationSpec, tap: () -> Unit) = item(key = label) {
    BoxWithConstraints(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .transformedHeight(this, spec)
            .slab(ground, RoundedCornerShape(50), SurfaceTransformation(spec))
            .clickable(role = Role.Button, onClick = tap)
            .fillMaxWidth(0.94f)
            .heightIn(min = u(42).coerceAtLeast(44.dp))
            .padding(horizontal = 12.dp, vertical = 4.dp),
    ) {
        val style = words(16.sp, FontWeight.Bold, ink)
        val measurer = rememberTextMeasurer()
        val room = constraints.maxWidth - with(LocalDensity.current) { (MARK + SPACE).roundToPx() }
        val marked = remember(label, style, room) { fits(measurer, label, style, room, 1) }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
            if (marked) {
                Mark(icon, ink, MARK)
                Spacer(Modifier.width(SPACE))
            }
            Say(label, style, lines = 2)
        }
    }
}

internal fun icon(step: Step): Int = when (step) {
    Step.DONE, Step.CHECK -> R.drawable.ic_check
    Step.SPEAK, Step.ANSWER, Step.MORE, Step.HAND -> R.drawable.ic_mic
    Step.GO_ON, Step.AGAIN -> R.drawable.ic_play
    Step.TODAY -> R.drawable.ic_plus
    Step.PHONE -> R.drawable.ic_phone
}

private val MARK = 20.dp
private val SPACE = 7.dp
private const val CALM_MS = 420L
