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
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.honestfamily.dashboard.wear.workout.Doc
import com.honestfamily.dashboard.wear.workout.RowText
import com.honestfamily.dashboard.wear.workout.WorkoutTimer

private val Dim = Color(0xFFB9C0CA)
private val Dimmer = Color(0xFF858D99)

@Composable
fun AmbientScreen(doc: Doc?, timer: WorkoutTimer?, minute: Int, time: String) {
    val shiftX = listOf(0, 3, -3, 2, -2)[minute % 5]
    val shiftY = listOf(0, -3, 2, 3, -2)[minute % 5]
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
                val left by rememberLeft(timer, 250)
                val far = left > FAR_MS
                val text = if (far) "${(left + 59_999) / 60_000}분" else clock(left)
                Say(text, digits(fixed(u(56)), Dim, FontWeight.Light), lines = 1)
                Spacer(Modifier.height(u(2)))
                val line = if (timer.rest) board?.next?.let { RowText.line(it) } else row?.title
                Say(if (timer.rest) "쉬는 중" else "하는 중", words(13.sp, FontWeight.Normal, Dimmer), lines = 1)
                if (line != null) Say(line, words(13.sp, FontWeight.Normal, Dim), lines = 2)
            } else if (board != null) {
                val next = board.next
                if (next != null) {
                    Say(next.title, words(16.sp, FontWeight.Normal, Dim), lines = 2)
                    val detail = RowText.amount(next)
                    if (detail.isNotEmpty()) Say(detail, words(13.sp, FontWeight.Normal, Dimmer), lines = 1)
                    Say("남은 ${board.left.size}개", words(13.sp, FontWeight.Normal, Dimmer), lines = 1)
                }
            }
        }
    }
}

private const val FAR_MS = 6L * 60 * 1000
