package com.honestfamily.dashboard.wear.stretch.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.wear.compose.material3.AppScaffold
import androidx.wear.compose.material3.TimeText
import com.honestfamily.dashboard.wear.stretch.StretchRepo
import com.honestfamily.dashboard.wear.workout.ui.Ink
import com.honestfamily.dashboard.wear.workout.ui.Nav
import com.honestfamily.dashboard.wear.workout.ui.Stage
import com.honestfamily.dashboard.wear.workout.ui.WorkoutTheme
import kotlinx.coroutines.delay
import java.time.LocalTime
import java.time.format.DateTimeFormatter

object Mood {
    val Ring = Color(0xFF9B83FF)
    val Card = Color(0xFF6440E0)
    val Soft = Color(0xFF3A2C78)
    val Text = Color(0xFFCFC4FF)
}

sealed interface Corner {
    data object Main : Corner
    data class Moves(val key: String) : Corner
    data object Options : Corner
}

@Stable
class Mat {
    val nav = Nav<Corner>(Corner.Main)
    var dark by mutableStateOf(false)
    var minute by mutableStateOf(0)
        private set
    var time by mutableStateOf("")
        private set

    fun tick() {
        val now = LocalTime.now()
        minute = now.minute
        time = now.format(DateTimeFormatter.ofPattern("H:mm"))
    }
}

@Composable
fun StretchApp(repo: StretchRepo, mat: Mat) {
    val run by repo.run.collectAsState()
    val done by repo.done.collectAsState()
    val options by repo.store.options.collectAsState()
    val nav = mat.nav
    val now = run
    val course = now?.let { repo.course(it.course) }
    val over = done

    LaunchedEffect(now == null) { if (now != null) nav.home() }
    BackHandler(enabled = now == null && (over != null || nav.under != null)) { if (over != null) repo.seen() else nav.back() }

    WorkoutTheme {
        AppScaffold(containerColor = Ink.Ground, timeText = { if (now == null && !mat.dark) TimeText() }) {
            when {
                now != null && course != null -> RunScreen(now, course, repo)
                over != null -> OverPage(over, repo::seen)
                else -> Stage(nav, forget = true) { spot ->
                    when (spot) {
                        Corner.Main -> HomePage(repo.courses, repo::start, { nav.open(Corner.Moves(it)) }) { nav.open(Corner.Options) }
                        is Corner.Moves -> repo.course(spot.key)?.let { MovesPage(it) { repo.start(it.key) } }
                        Corner.Options -> StretchOptionsPage(options, repo::muted, repo.store::set, repo::tryOut)
                    }
                }
            }
            var shield by remember { mutableStateOf(false) }
            LaunchedEffect(mat.dark) {
                if (!mat.dark) delay(WAKE_MS)
                shield = mat.dark
            }
            if (mat.dark || shield) {
                Box(Modifier.fillMaxSize().pointerInput(Unit) {}) { if (mat.dark) StretchDim(now, course, mat.minute, mat.time) }
            }
        }
    }
}

private const val WAKE_MS = 450L
