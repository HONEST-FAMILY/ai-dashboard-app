package com.honestfamily.dashboard.wear.workout.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.wear.compose.foundation.SwipeToDismissValue
import androidx.wear.compose.foundation.hierarchicalFocusGroup
import androidx.wear.compose.foundation.rememberSwipeToDismissBoxState
import androidx.wear.compose.material3.SwipeToDismissBox

sealed interface Place {
    data object Main : Place
    data object Timer : Place
    data class Detail(val key: String) : Place
    data object Checked : Place
    data object Options : Place
    data object Finish : Place
    data object Ask : Place
    data object Connect : Place
}

@Stable
class Nav {
    private val stack = mutableStateListOf<Place>(Place.Main)
    var forward = false
        private set

    val top: Place get() = stack.last()

    val under: Place? get() = stack.getOrNull(stack.size - 2)

    fun open(place: Place) {
        if (top == place) return
        forward = true
        if (place in stack) stack.remove(place)
        stack.add(place)
    }

    fun back(): Boolean {
        if (stack.size < 2) return false
        forward = false
        stack.removeAt(stack.size - 1)
        return true
    }

    fun close(place: Place) {
        if (place == Place.Main || place !in stack) return
        forward = false
        stack.remove(place)
    }

    fun home() {
        if (stack.size < 2) return
        forward = false
        while (stack.size > 1) stack.removeAt(stack.size - 1)
    }
}

@Composable
fun Stage(nav: Nav, show: @Composable (Place) -> Unit) {
    val swipe = rememberSwipeToDismissBoxState()
    val holder = rememberSaveableStateHolder()
    val top = nav.top
    val under = nav.under

    LaunchedEffect(swipe.currentValue) {
        if (swipe.currentValue == SwipeToDismissValue.Dismissed) {
            swipe.snapTo(SwipeToDismissValue.Default)
            nav.back()
        }
    }

    SwipeToDismissBox(
        state = swipe,
        userSwipeEnabled = under != null,
        backgroundKey = under ?: "nothing",
        contentKey = top,
    ) { isBackground ->
        val place = if (isBackground) under else top
        if (place != null) {
            val enter = remember(place) { Animatable(if (!isBackground && nav.forward) 0f else 1f) }
            LaunchedEffect(place) { enter.animateTo(1f, tween(210, easing = FastOutSlowInEasing)) }
            Box(
                Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        alpha = enter.value
                        val scale = 0.9f + 0.1f * enter.value
                        scaleX = scale
                        scaleY = scale
                    }
                    .background(Ink.Ground)
                    .hierarchicalFocusGroup(active = !isBackground),
            ) {
                holder.SaveableStateProvider(place.toString()) { show(place) }
            }
        }
    }
}
