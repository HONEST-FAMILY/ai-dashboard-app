package com.honestfamily.dashboard.wear.work.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.honestfamily.dashboard.wear.R
import com.honestfamily.dashboard.wear.work.Pop
import com.honestfamily.dashboard.wear.workout.ui.Dim
import com.honestfamily.dashboard.wear.workout.ui.Dimmed
import com.honestfamily.dashboard.wear.workout.ui.Dimmer
import com.honestfamily.dashboard.wear.workout.ui.Ink
import com.honestfamily.dashboard.wear.workout.ui.LimitedFont
import com.honestfamily.dashboard.wear.workout.ui.Mark
import com.honestfamily.dashboard.wear.workout.ui.Say
import com.honestfamily.dashboard.wear.workout.ui.WorkoutTheme
import com.honestfamily.dashboard.wear.workout.ui.rememberCalm
import com.honestfamily.dashboard.wear.workout.ui.u
import com.honestfamily.dashboard.wear.workout.ui.wide
import com.honestfamily.dashboard.wear.workout.ui.words

@Composable
fun PopPage(pop: Pop, dark: Boolean, open: () -> Unit, close: () -> Unit) = WorkoutTheme {
    if (dark) PopDim(pop) else PopBright(pop, open, close)
}

@Composable
private fun PopDim(pop: Pop) = Dimmed(0) {
    Say(pop.status, words(wide(13f), FontWeight.Normal, Dim), lines = 1)
    if (pop.project != null) Say(pop.project, words(wide(12.4f), FontWeight.Normal, Dimmer), lines = 1)
    Say(pop.title, words(wide(15f), FontWeight.Normal, Dim), lines = 3)
}

@Composable
private fun PopBright(pop: Pop, open: () -> Unit, close: () -> Unit) {
    val calm = rememberCalm(CALM_MS)
    LimitedFont(1.1f) {
        Box(Modifier.fillMaxSize().background(Ink.Ground).clickable(role = Role.Button) { if (calm()) open() }) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterVertically),
                modifier = Modifier.fillMaxSize().padding(top = u(20), bottom = u(58)),
            ) {
                Say(pop.status, words(15.sp, FontWeight.Bold, Hue.text(pop.tone)), Modifier.padding(horizontal = u(34)), lines = 1)
                if (pop.project != null) ProjectLine(pop.project, tint(pop.color), 13f, TextAlign.Center, Modifier.padding(horizontal = u(24)), lines = 1)
                Say(pop.title, words(17.sp, FontWeight.Bold, Ink.White, line = 1.2f), Modifier.padding(horizontal = u(15)), lines = 2)
                val under = if (pop.more > 0) "이것 말고 ${pop.more}개 더 끝났어요" else pop.detail.takeIf { LocalConfiguration.current.screenWidthDp >= ROOMY_DP }
                if (under != null) Say(under, words(13.sp, FontWeight.Medium, Ink.Sub, line = 1.25f), Modifier.padding(horizontal = u(17)), lines = 2)
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = u(17)),
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.size(44.dp).clip(CircleShape).background(Ink.Track)
                        .clickable(role = Role.Button) { if (calm()) close() }
                        .semantics { contentDescription = "닫기" },
                ) { Mark(R.drawable.ic_close, Ink.Main, 20.dp) }
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.height(44.dp).clip(RoundedCornerShape(22.dp)).background(Ink.Blue)
                        .clickable(role = Role.Button) { if (calm()) open() }
                        .padding(horizontal = 24.dp),
                ) { Say("보기", words(16.sp, FontWeight.Bold, Ink.White), lines = 1) }
            }
        }
    }
}

private const val CALM_MS = 500L
private const val ROOMY_DP = 210
