package com.honestfamily.dashboard.wear.workout.ui

import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.wear.compose.material3.ColorScheme
import androidx.wear.compose.material3.Icon
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.Text
import com.honestfamily.dashboard.wear.workout.RowText

object Ink {
    val Ground = Color(0xFF000000)
    val Card = Color(0xFF1C2027)
    val CardSoft = Color(0xFF14171C)
    val Track = Color(0xFF232932)
    val White = Color(0xFFFFFFFF)
    val Main = Color(0xFFF2F4F6)
    val Sub = Color(0xFFB6BEC9)
    val Faint = Color(0xFF8D97A5)
    val Blue = Color(0xFF3182F6)
    val BlueCard = Color(0xFF1D63D8)
    val BlueDeep = Color(0xFF143A78)
    val BlueText = Color(0xFF9CC7FF)
    val Green = Color(0xFF22C77A)
    val GreenDeep = Color(0xFF0E4A30)
    val GreenText = Color(0xFF8CF0BE)
    val Coral = Color(0xFFFF7A59)
    val CoralDeep = Color(0xFF5A2417)
    val CoralText = Color(0xFFFFC2AF)
    val Amber = Color(0xFFFFC233)
    val AmberDeep = Color(0xFF4A3608)
}

@Composable
fun WorkoutTheme(content: @Composable () -> Unit) {
    val colors = remember {
        ColorScheme(
            primary = Ink.Blue,
            primaryDim = Ink.BlueCard,
            primaryContainer = Ink.BlueDeep,
            onPrimary = Ink.White,
            onPrimaryContainer = Ink.BlueText,
            secondary = Ink.BlueText,
            secondaryContainer = Ink.Card,
            onSecondaryContainer = Ink.Main,
            surfaceContainerLow = Ink.CardSoft,
            surfaceContainer = Ink.Card,
            surfaceContainerHigh = Ink.Track,
            onSurface = Ink.Main,
            onSurfaceVariant = Ink.Sub,
            background = Ink.Ground,
            onBackground = Ink.Main,
        )
    }
    MaterialTheme(colorScheme = colors, content = content)
}

@Composable
@ReadOnlyComposable
fun unit(): Float {
    val shape = LocalConfiguration.current
    return minOf(shape.screenWidthDp, shape.screenHeightDp) / 192f
}

@Composable
@ReadOnlyComposable
fun u(value: Float): Dp = (value * unit()).dp

@Composable
@ReadOnlyComposable
fun u(value: Int): Dp = (value * unit()).dp

@Composable
@ReadOnlyComposable
fun fixed(size: Dp): TextUnit = with(LocalDensity.current) { size.toSp() }

@Composable
@ReadOnlyComposable
fun wide(value: Float): TextUnit = (value * unit()).sp

@Composable
fun LimitedFont(limit: Float, content: @Composable () -> Unit) {
    val now = LocalDensity.current
    val calm = remember(now, limit) { Density(now.density, minOf(now.fontScale, limit)) }
    CompositionLocalProvider(LocalDensity provides calm, content = content)
}

fun words(
    size: TextUnit,
    weight: FontWeight = FontWeight.Medium,
    color: Color = Ink.Main,
    align: TextAlign = TextAlign.Center,
    line: Float = 1.24f,
): TextStyle = TextStyle(
    fontSize = size,
    fontWeight = weight,
    color = color,
    textAlign = align,
    lineHeight = line.em,
    letterSpacing = 0.sp,
)

fun digits(size: TextUnit, color: Color, weight: FontWeight = FontWeight.Bold): TextStyle = TextStyle(
    fontSize = size,
    fontWeight = weight,
    color = color,
    textAlign = TextAlign.Center,
    letterSpacing = (-0.02).em,
    fontFeatureSettings = "tnum",
)

fun Modifier.band(height: Dp): Modifier = height(height).wrapContentHeight(unbounded = true)

@Composable
fun Say(text: String, style: TextStyle, modifier: Modifier = Modifier, lines: Int = Int.MAX_VALUE) {
    Text(
        text = remember(text) { RowText.keepWords(text) },
        modifier = modifier,
        style = style,
        color = style.color,
        maxLines = lines,
        overflow = TextOverflow.Ellipsis,
    )
}

@Composable
fun Title(text: String, style: TextStyle, modifier: Modifier = Modifier, lines: Int = 2) {
    val measurer = rememberTextMeasurer()
    BoxWithConstraints(modifier, contentAlignment = spot(style)) {
        val width = constraints.maxWidth
        val shown = remember(text, width, style, lines) {
            RowText.keepWords(RowText.fitTitle(text) { fits(measurer, RowText.keepWords(it), style, width, lines) })
        }
        Text(text = shown, style = style, color = style.color, maxLines = lines, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
fun Parts(parts: List<String>, style: TextStyle, modifier: Modifier = Modifier) {
    val measurer = rememberTextMeasurer()
    BoxWithConstraints(modifier, contentAlignment = spot(style)) {
        val width = constraints.maxWidth
        val shown = remember(parts, width, style) {
            RowText.lines(parts) { fits(measurer, it, style, width, 1) }.joinToString("\n") { RowText.keepWords(it) }
        }
        Text(text = shown, style = style, color = style.color)
    }
}

private fun spot(style: TextStyle): Alignment =
    if (style.textAlign == TextAlign.Center) Alignment.TopCenter else Alignment.TopStart

internal fun fits(measurer: TextMeasurer, text: String, style: TextStyle, width: Int, lines: Int): Boolean {
    val result = measurer.measure(text, style, maxLines = lines, constraints = Constraints(maxWidth = width), softWrap = lines > 1)
    return !result.hasVisualOverflow
}

@Composable
fun Mark(@DrawableRes icon: Int, color: Color, size: Dp, modifier: Modifier = Modifier) {
    Icon(painter = painterResource(icon), contentDescription = null, tint = color, modifier = modifier.size(size))
}
