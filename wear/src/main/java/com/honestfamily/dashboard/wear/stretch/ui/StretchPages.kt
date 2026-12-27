package com.honestfamily.dashboard.wear.stretch.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.material3.SurfaceTransformation
import androidx.wear.compose.material3.lazy.transformedHeight
import com.honestfamily.dashboard.wear.BuildConfig
import com.honestfamily.dashboard.wear.R
import com.honestfamily.dashboard.wear.stretch.Course
import com.honestfamily.dashboard.wear.stretch.StretchOptions
import com.honestfamily.dashboard.wear.workout.ui.Ink
import com.honestfamily.dashboard.wear.workout.ui.Mark
import com.honestfamily.dashboard.wear.workout.ui.MenuCard
import com.honestfamily.dashboard.wear.workout.ui.Page
import com.honestfamily.dashboard.wear.workout.ui.Say
import com.honestfamily.dashboard.wear.workout.ui.body
import com.honestfamily.dashboard.wear.workout.ui.clock
import com.honestfamily.dashboard.wear.workout.ui.head
import com.honestfamily.dashboard.wear.workout.ui.rememberCalm
import com.honestfamily.dashboard.wear.workout.ui.slab
import com.honestfamily.dashboard.wear.workout.ui.toggle
import com.honestfamily.dashboard.wear.workout.ui.u
import com.honestfamily.dashboard.wear.workout.ui.words
import kotlinx.coroutines.delay

@Composable
fun HomePage(courses: List<Course>, start: (String) -> Unit, moves: (String) -> Unit, options: () -> Unit) {
    val calm = rememberCalm(350)
    Page(veil = true) { spec ->
        head("스트레칭", spec)
        courses.forEachIndexed { at, course ->
            item(key = course.key) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .transformedHeight(this, spec)
                        .slab(if (at == 0) Mood.Card else Mood.Soft, RoundedCornerShape(30.dp), SurfaceTransformation(spec))
                        .combinedClickable(
                            role = Role.Button,
                            onClickLabel = "시작",
                            onLongClickLabel = "동작 순서 보기",
                            onLongClick = { moves(course.key) },
                        ) { if (calm()) start(course.key) }
                        .heightIn(min = u(54))
                        .padding(start = 18.dp, end = 14.dp, top = 7.dp, bottom = 7.dp),
                ) {
                    Column(Modifier.weight(1f)) {
                        Say(course.name, words(24.sp, FontWeight.Black, Ink.White, TextAlign.Start, 1.12f), lines = 1)
                        Say(course.about, words(13.sp, FontWeight.Medium, if (at == 0) Color(0xFFE7E0FF) else Mood.Text, TextAlign.Start), lines = 1)
                    }
                    Mark(R.drawable.ic_play, Ink.White, 28.dp)
                }
            }
        }
        courses.forEach { course ->
            item(key = "moves ${course.key}") { MenuCard(R.drawable.ic_list, "${course.name} 동작 순서", null, spec) { moves(course.key) } }
        }
        item(key = "options") { MenuCard(R.drawable.ic_gear, "설정", null, spec, options) }
    }
}

@Composable
fun MovesPage(course: Course, start: () -> Unit) {
    Page(action = "${course.name} 시작", onAction = start, veil = true, tone = Mood.Card) { spec ->
        head("${course.name} 동작 순서", spec)
        course.moves.forEachIndexed { at, move ->
            item(key = "move $at") {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth().transformedHeight(this, spec).padding(horizontal = 6.dp, vertical = 2.dp),
                ) {
                    Say("${at + 1}", words(12.5.sp, FontWeight.Medium, Ink.Faint, TextAlign.Start), Modifier.width(23.dp), lines = 1)
                    Say(move.called, words(14.5.sp, FontWeight.Bold, Ink.Main, TextAlign.Start), Modifier.weight(1f), lines = 2)
                    Spacer(Modifier.width(6.dp))
                    Say(if (move.ms < 60_000) "${(move.ms + 500) / 1000}초" else clock(move.ms), words(13.sp, FontWeight.Medium, Mood.Text), lines = 1)
                }
            }
        }
    }
}

@Composable
fun OverPage(course: Course, close: () -> Unit) {
    LaunchedEffect(course) {
        delay(OVER_MS)
        close()
    }
    val calm = rememberCalm(800)
    Page(action = "닫기", onAction = { if (calm()) close() }, tone = Mood.Card) { spec ->
        item(key = "badge") {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.transformedHeight(this, spec).size(u(28)).clip(CircleShape).background(Mood.Card),
            ) { Mark(R.drawable.ic_check, Ink.White, u(20)) }
        }
        head("수고하셨어요", spec)
        body("${course.name} 완료", spec)
    }
}

@Composable
fun StretchOptionsPage(options: StretchOptions, muted: () -> Boolean, set: (StretchOptions) -> Unit, listen: () -> Unit) {
    val silent = remember(options.sound) { muted() }
    var asked by remember { mutableStateOf(false) }
    Page(veil = true) { spec ->
        head("설정", spec)
        toggle("말로 안내", if (options.sound && (silent || (asked && muted()))) "시계 소리 크기가 0이에요" else null, options.sound, spec, Mood.Card) { set(options.copy(sound = it)) }
        toggle("진동", null, options.vibration, spec, Mood.Card) { set(options.copy(vibration = it)) }
        item(key = "listen") {
            MenuCard(R.drawable.ic_sound, "소리와 진동 확인", "이어폰을 끼면 이어폰으로 들려요", spec) {
                asked = true
                listen()
            }
        }
        body("버전 ${BuildConfig.VERSION_NAME}", spec, Ink.Faint, "version")
    }
}

private const val OVER_MS = 90_000L
