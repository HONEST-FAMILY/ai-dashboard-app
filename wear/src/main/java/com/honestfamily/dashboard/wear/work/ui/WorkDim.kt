package com.honestfamily.dashboard.wear.work.ui

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import com.honestfamily.dashboard.wear.work.WorkHome
import com.honestfamily.dashboard.wear.work.WorkText
import com.honestfamily.dashboard.wear.workout.ui.Dim
import com.honestfamily.dashboard.wear.workout.ui.Dimmed
import com.honestfamily.dashboard.wear.workout.ui.Dimmer
import com.honestfamily.dashboard.wear.workout.ui.Say
import com.honestfamily.dashboard.wear.workout.ui.digits
import com.honestfamily.dashboard.wear.workout.ui.fixed
import com.honestfamily.dashboard.wear.workout.ui.u
import com.honestfamily.dashboard.wear.workout.ui.wide
import com.honestfamily.dashboard.wear.workout.ui.words

@Composable
fun WorkDim(home: WorkHome, minute: Int, time: String) = Dimmed(minute) {
    Say(time, digits(fixed(u(44)), Dim, FontWeight.Light), lines = 1)
    Spacer(Modifier.height(u(4)))
    val line = (home as? WorkHome.Ready)?.lineup
    val first = line?.mine?.firstOrNull()
    if (first != null) {
        if (first.project != null) Say(first.project, words(wide(12.4f), FontWeight.Normal, Dimmer), lines = 1)
        Say(first.title, words(wide(15f), FontWeight.Normal, Dim), lines = 2)
        val brief = WorkText.brief(first, home.now, first.id in line.fresh)
        if (brief != null) Say(brief, words(wide(12.4f), FontWeight.Normal, Dimmer), lines = 1)
    }
    if (line != null && line.left > 0) Say("남은 ${line.left}개", words(wide(12.4f), FontWeight.Normal, Dimmer), lines = 1)
}
