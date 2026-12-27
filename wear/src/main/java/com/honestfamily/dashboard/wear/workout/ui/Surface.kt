package com.honestfamily.dashboard.wear.workout.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.painter.ColorPainter
import androidx.wear.compose.material3.SurfaceTransformation

@Composable
fun Modifier.drift(morph: SurfaceTransformation): Modifier = this
    .graphicsLayer { with(morph) { applyContainerTransformation() } }
    .graphicsLayer { with(morph) { applyContentTransformation() } }

@Composable
fun Modifier.slab(color: Color, shape: Shape, morph: SurfaceTransformation): Modifier {
    val shown by animateColorAsState(color, tween(200), label = "slab")
    val painter = remember(morph, shown, shape) { morph.createContainerPainter(ColorPainter(shown), shape) }
    return this
        .graphicsLayer { with(morph) { applyContainerTransformation() } }
        .drawBehind { with(painter) { draw(size) } }
        .graphicsLayer {
            this.shape = shape
            with(morph) { applyContentTransformation() }
            clip = true
        }
}
