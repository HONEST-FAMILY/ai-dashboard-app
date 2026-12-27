package com.honestfamily.dashboard.wear.work.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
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
import com.honestfamily.dashboard.wear.workout.ui.Mark
import com.honestfamily.dashboard.wear.workout.ui.MenuCard
import com.honestfamily.dashboard.wear.workout.ui.Page
import com.honestfamily.dashboard.wear.workout.ui.Say
import com.honestfamily.dashboard.wear.workout.ui.Title
import com.honestfamily.dashboard.wear.workout.ui.rememberCalm
import com.honestfamily.dashboard.wear.workout.ui.u
import com.honestfamily.dashboard.wear.workout.ui.words

class Reading(val full: FullText?, val fresh: Boolean, val failed: Boolean, val offline: Boolean, val now: Long)

class ReadMoves(val load: () -> Unit, val steps: List<Step>, val act: (Step) -> Unit, val phone: (() -> Unit)?, val putBack: (() -> Unit)?)

fun tint(color: String?): Color = Tint.of(color)?.let { Color(0xFF000000 or it.toLong()) } ?: Ink.BlueText

@Composable
fun ProjectLine(project: String?, color: Color, size: Float = 13f, align: TextAlign = TextAlign.Start, modifier: Modifier = Modifier, none: Color = Ink.Faint, lines: Int = 2) =
    Title(project ?: "프로젝트 없음", words(size.sp, if (project == null) FontWeight.Medium else FontWeight.Bold, if (project == null) none else color, align, 1.2f), modifier, lines = lines)

@Composable
fun ReadPage(sheet: Sheet, status: Status?, reading: Reading, reportFirst: Boolean, moves: ReadMoves) {
    val calm = rememberCalm(420)
    val full = reading.full
    val body = remember(full?.body, sheet.note, full == null) { TextLine.of(if (full == null) sheet.note else full.body) }
    val report = remember(full?.report) { TextLine.of(full?.report) }
    val waiting = !reading.fresh
    val kept = when {
        full == null -> if (waiting && reading.failed) "지금은 앞부분만 보여요" else null
        reading.offline -> "인터넷이 없어 받아 둔 글이에요"
        waiting && reading.failed -> "전에 받아 둔 글이에요"
        else -> null
    }
    LaunchedEffect(Unit) { moves.load() }
    Page(veil = true) { spec ->
        item(key = "head") {
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                ProjectLine(sheet.project, tint(sheet.color), 14f, TextAlign.Center, Modifier.padding(horizontal = u(17)), lines = 3)
                Say(sheet.title, words(15.sp, FontWeight.Bold, Ink.White, line = 1.2f), Modifier.padding(horizontal = u(7)), lines = 3)
                if (status != null) Say(status.text, words(13.sp, FontWeight.Bold, Hue.text(status.tone)), Modifier.padding(horizontal = u(7), vertical = 2.dp))
                if (kept != null) Say(kept, words(12.5.sp, FontWeight.Medium, Ink.Faint), Modifier.padding(horizontal = u(7), vertical = 2.dp))
            }
        }
        val texts: () -> Unit = { section("body", "본문", Ink.Amber, body, reportFirst && report.isNotEmpty()) }
        val reports: () -> Unit = {
            val at = if (status != null) "" else full?.reportAt?.let { " · ${WorkText.ago(reading.now - it)}" }.orEmpty()
            section("report", "AI 보고$at", Ink.BlueText, report, !reportFirst && body.isNotEmpty())
        }
        if (reportFirst) reports()
        texts()
        if (!reportFirst) reports()
        val word = when {
            waiting && reading.failed && full == null -> "지금은 전부 못 불러왔어요\n인터넷이 되면 다시 불러와요"
            waiting && reading.failed -> null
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

private fun TransformingLazyColumnScope.section(key: String, name: String, color: Color, lines: List<TextLine>, second: Boolean) {
    if (lines.isEmpty()) return
    item(key = key) {
        Column(Modifier.fillMaxWidth().padding(horizontal = u(SIDE)).padding(top = if (second) 12.dp else 0.dp)) {
            if (second) {
                Box(Modifier.fillMaxWidth().height(1.dp).background(Ink.Track))
                Spacer(Modifier.height(10.dp))
            }
            Say(name, words(13.sp, FontWeight.Bold, color, TextAlign.Start, 1.1f))
        }
    }
    lines.forEachIndexed { at, line -> item(key = "$key $at") { Line(line, lines.getOrNull(at - 1)) } }
}

@Composable
private fun Line(line: TextLine, before: TextLine?) {
    val style = words(14.5.sp, FontWeight.Medium, Ink.Main, TextAlign.Start, LINE)
    val top = when {
        before == null -> 0.dp
        line.kind == TextLine.Kind.HEAD -> 8.dp
        line.kind != before.kind && before.kind != TextLine.Kind.HEAD -> 6.dp
        else -> 0.dp
    }
    val side = Modifier.fillMaxWidth().padding(horizontal = u(SIDE)).padding(top = top)
    when (line.kind) {
        TextLine.Kind.HEAD -> Say(line.text, words(15.sp, FontWeight.Bold, Ink.White, TextAlign.Start, 1.3f), side)
        TextLine.Kind.PLAIN -> Say(line.text, style, side)
        TextLine.Kind.PICTURE -> Say(line.text, words(13.sp, FontWeight.Medium, Ink.Faint, TextAlign.Start, LINE), side)
        TextLine.Kind.ITEM -> Row(side) {
            Bullet(line.mark, style)
            Say(line.text, style, Modifier.weight(1f))
        }
    }
}

@Composable
private fun Bullet(mark: String, style: TextStyle) {
    val (tall, wide) = with(LocalDensity.current) { (style.fontSize * LINE).toDp() to (style.fontSize * 1.32f).toDp() }
    Box(contentAlignment = Alignment.CenterStart, modifier = Modifier.height(tall).widthIn(min = wide)) {
        when (mark) {
            "" -> {}
            "•" -> Box(Modifier.padding(start = 3.dp).size(5.dp).background(Ink.Sub, CircleShape))
            "☐" -> Box(Modifier.size(13.dp).border(1.5.dp, Ink.Sub, RoundedCornerShape(4.dp)))
            "☑" -> Box(Modifier.size(13.dp).background(Ink.Green, RoundedCornerShape(4.dp)), Alignment.Center) { Mark(R.drawable.ic_check, Ink.Ground, 12.dp) }
            else -> Say(mark, style.copy(color = Ink.Sub), Modifier.padding(end = 5.dp), lines = 1)
        }
    }
}

private const val SIDE = 9
private const val LINE = 1.4f
