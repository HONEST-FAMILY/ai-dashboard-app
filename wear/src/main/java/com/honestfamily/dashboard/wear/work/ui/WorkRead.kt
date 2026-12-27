package com.honestfamily.dashboard.wear.work.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.foundation.lazy.TransformingLazyColumnScope
import com.honestfamily.dashboard.wear.R
import com.honestfamily.dashboard.wear.work.FullText
import com.honestfamily.dashboard.wear.work.Sheet
import com.honestfamily.dashboard.wear.work.Status
import com.honestfamily.dashboard.wear.work.Step
import com.honestfamily.dashboard.wear.work.TextLine
import com.honestfamily.dashboard.wear.work.Tint
import com.honestfamily.dashboard.wear.work.WorkText
import com.honestfamily.dashboard.wear.workout.ui.Ink
import com.honestfamily.dashboard.wear.workout.ui.MenuCard
import com.honestfamily.dashboard.wear.workout.ui.Page
import com.honestfamily.dashboard.wear.workout.ui.Say
import com.honestfamily.dashboard.wear.workout.ui.Title
import com.honestfamily.dashboard.wear.workout.ui.rememberCalm
import com.honestfamily.dashboard.wear.workout.ui.u
import com.honestfamily.dashboard.wear.workout.ui.words

class Reading(val full: FullText?, val fresh: Boolean, val failed: Boolean, val now: Long)

class ReadMoves(val load: () -> Unit, val steps: List<Step>, val act: (Step) -> Unit, val phone: (() -> Unit)?, val putBack: (() -> Unit)?)

fun tint(color: String?): Color = Tint.of(color)?.let { Color(0xFF000000 or it.toLong()) } ?: Ink.BlueText

@Composable
fun ProjectLine(project: String, color: Color, size: Float = 13f, align: TextAlign = TextAlign.Start, modifier: Modifier = Modifier) =
    Title(project, words(size.sp, FontWeight.Bold, color, align, 1.24f), modifier, lines = 1)

@Composable
fun ReadPage(sheet: Sheet, status: Status?, reading: Reading, reportFirst: Boolean, moves: ReadMoves) {
    val calm = rememberCalm(420)
    val full = reading.full
    val body = remember(full?.body, sheet.note, full == null) { TextLine.of(if (full == null) sheet.note else full.body) }
    val report = remember(full?.report) { TextLine.of(full?.report) }
    val waiting = !reading.fresh
    LaunchedEffect(Unit) { moves.load() }
    Page { spec ->
        item(key = "head") {
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp)) {
                if (sheet.project != null) ProjectLine(sheet.project, tint(sheet.color), 14f, TextAlign.Center, Modifier.padding(horizontal = u(17)))
                Say(sheet.title, words(17.sp, FontWeight.Bold, Ink.White), Modifier.padding(horizontal = if (sheet.project == null) u(16) else u(7)), lines = 7)
                if (status != null) Say(status.text, words(13.sp, FontWeight.Bold, Hue.text(status.tone)), Modifier.padding(horizontal = u(7), vertical = 2.dp))
            }
        }
        val texts: () -> Unit = { section("body", "본문", Ink.Amber, body) }
        val reports: () -> Unit = {
            val at = full?.reportAt?.let { " · ${WorkText.ago(reading.now - it)}" }.orEmpty()
            section("report", "AI 보고$at", Ink.BlueText, report)
        }
        if (reportFirst) reports()
        texts()
        if (!reportFirst) reports()
        val word = when {
            waiting && reading.failed -> "지금은 전부 못 불러왔어요\n인터넷이 되면 다시 불러와요"
            waiting -> "불러오는 중"
            body.isEmpty() && report.isEmpty() -> "적어 둔 내용이 없어요"
            full?.cut == true -> "여기까지만 보여요\n나머지는 폰에서 볼 수 있어요"
            else -> null
        }
        if (word != null) {
            item(key = "word") { Say(word, words(13.sp, FontWeight.Medium, Ink.Faint), Modifier.fillMaxWidth().padding(vertical = 6.dp)) }
        }
        item(key = "gap") { Spacer(Modifier.height(5.dp)) }
        moves.steps.forEachIndexed { at, step ->
            button(step.label, icon(step), if (at == 0) Ink.BlueCard else Ink.Card, if (at == 0) Ink.White else Ink.Main, spec) { if (calm()) moves.act(step) }
        }
        if (moves.putBack != null) button("다시 할 일로", R.drawable.ic_undo, Ink.Card, Ink.Main, spec) { if (calm()) moves.putBack.invoke() }
        if (moves.phone != null) item(key = "phone") { MenuCard(R.drawable.ic_phone, "폰에서 보기", null, spec) { if (calm()) moves.phone.invoke() } }
    }
}

private fun TransformingLazyColumnScope.section(key: String, name: String, color: Color, lines: List<TextLine>) {
    if (lines.isEmpty()) return
    item(key = key) {
        Say(name, words(13.sp, FontWeight.Bold, color, TextAlign.Start), Modifier.fillMaxWidth().padding(horizontal = SIDE).padding(top = 6.dp))
    }
    lines.forEachIndexed { at, line -> item(key = "$key $at") { Line(line) } }
}

@Composable
private fun Line(line: TextLine) {
    val style = words(14.5.sp, FontWeight.Medium, Ink.Main, TextAlign.Start, 1.4f)
    when (line.kind) {
        TextLine.Kind.HEAD -> Say(line.text, words(15.sp, FontWeight.Bold, Ink.White, TextAlign.Start, 1.3f), Modifier.fillMaxWidth().padding(horizontal = SIDE).padding(top = 7.dp))
        TextLine.Kind.PLAIN -> Say(line.text, style, Modifier.fillMaxWidth().padding(horizontal = SIDE))
        TextLine.Kind.ITEM -> Row(Modifier.fillMaxWidth().padding(horizontal = SIDE)) {
            Say(line.mark, style.copy(color = Ink.Sub), Modifier.widthIn(min = 14.dp).padding(end = 4.dp), lines = 1)
            Say(line.text, style, Modifier.weight(1f))
        }
    }
}

private val SIDE = 3.dp
