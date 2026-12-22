package com.honestfamily.dashboard.wear.workout.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.honestfamily.dashboard.wear.workout.Doc
import com.honestfamily.dashboard.wear.workout.RowText
import com.honestfamily.dashboard.wear.workout.WorkoutTimer

private val Dim = Color(0xFFB9C0CA)
private val Dimmer = Color(0xFF858D99)

@Composable
fun AmbientScreen(doc: Doc?, timer: WorkoutTimer?, minute: Int, time: String) {
    val shiftX = listOf(0, 3, -3, 2, -2)[minute % 5]
    val shiftY = listOf(0, -3, 2, 3, -2)[minute % 5]
    LimitedFont(1.08f) {
        Box(Modifier.fillMaxSize().background(Ink.Ground), contentAlignment = Alignment.Center) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
                modifier = Modifier.offset(shiftX.dp, shiftY.dp).padding(horizontal = u(22)),
            ) {
                val board = doc?.board
                Say(time, digits(fixed(if (timer == null) u(44) else u(17)), if (timer == null) Dim else Dimmer, FontWeight.Light), lines = 1)
                Spacer(Modifier.height(u(4)))
                if (timer != null) {
                    val row = board?.row(timer.key)
                    val left = rememberLeft(timer)
                    val text by remember(left) {
                        derivedStateOf { if (left.value > FAR_MS) "${(left.value + 59_999) / 60_000}분" else clock(left.value) }
                    }
                    Say(text, digits(fixed(u(56)), Dim, FontWeight.Light), lines = 1)
                    Spacer(Modifier.height(u(2)))
                    val shown = if (timer.rest) board?.next else row
                    Say(if (timer.rest) "쉬는 중" else "하는 중", words(wide(12.4f), FontWeight.Normal, Dimmer), lines = 1)
                    if (shown != null) {
                        Title(shown.title, words(wide(12.4f), FontWeight.Normal, Dim), lines = 1)
                        val detail = if (timer.rest) RowText.amount(shown) else ""
                        if (detail.isNotEmpty()) Say(detail, words(wide(12.4f), FontWeight.Normal, Dim), lines = 1)
                    }
                } else if (board != null) {
                    val next = board.next
                    if (next != null) {
                        Say(next.title, words(wide(15f), FontWeight.Normal, Dim), lines = 2)
                        val detail = RowText.amount(next)
                        if (detail.isNotEmpty()) Say(detail, words(wide(12.4f), FontWeight.Normal, Dimmer), lines = 1)
                        Say("남은 ${board.left.size}개", words(wide(12.4f), FontWeight.Normal, Dimmer), lines = 1)
                    }
                }
            }
        }
    }
}

private const val FAR_MS = 6L * 60 * 1000
