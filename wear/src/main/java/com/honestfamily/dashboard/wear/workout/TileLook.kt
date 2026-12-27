package com.honestfamily.dashboard.wear.workout

import android.content.Context
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.wear.protolayout.ActionBuilders
import androidx.wear.protolayout.ColorBuilders.argb
import androidx.wear.protolayout.DeviceParametersBuilders.DeviceParameters
import androidx.wear.protolayout.DimensionBuilders.degrees
import androidx.wear.protolayout.DimensionBuilders.dp
import androidx.wear.protolayout.DimensionBuilders.expand
import androidx.wear.protolayout.DimensionBuilders.sp
import androidx.wear.protolayout.LayoutElementBuilders
import androidx.wear.protolayout.LayoutElementBuilders.Arc
import androidx.wear.protolayout.LayoutElementBuilders.ArcLine
import androidx.wear.protolayout.LayoutElementBuilders.Box
import androidx.wear.protolayout.LayoutElementBuilders.Column
import androidx.wear.protolayout.LayoutElementBuilders.FontStyle
import androidx.wear.protolayout.LayoutElementBuilders.LayoutElement
import androidx.wear.protolayout.LayoutElementBuilders.Row
import androidx.wear.protolayout.LayoutElementBuilders.Spacer
import androidx.wear.protolayout.LayoutElementBuilders.Text
import androidx.wear.protolayout.ModifiersBuilders.Background
import androidx.wear.protolayout.ModifiersBuilders.Clickable
import androidx.wear.protolayout.ModifiersBuilders.Corner
import androidx.wear.protolayout.ModifiersBuilders.Modifiers
import androidx.wear.protolayout.ModifiersBuilders.Padding
import androidx.wear.protolayout.ModifiersBuilders.Semantics
import com.honestfamily.dashboard.wear.workout.ui.Ink

class TileLook(private val context: Context, private val screen: Class<*>) {
    class Choice(val label: String, val under: String, val key: String, val value: String, val ground: Color)

    fun choices(title: String, line: String, choices: List<Choice>, shape: DeviceParameters): LayoutElement {
        val unit = minOf(shape.screenWidthDp, shape.screenHeightDp).coerceAtLeast(160) / 192f
        val row = Row.Builder().setVerticalAlignment(LayoutElementBuilders.VERTICAL_ALIGN_CENTER)
        choices.forEachIndexed { at, choice ->
            if (at > 0) row.addContent(Spacer.Builder().setWidth(dp(6 * unit)).build())
            row.addContent(
                Box.Builder()
                    .setWidth(dp(76 * unit))
                    .setHeight(dp(76 * unit))
                    .setModifiers(
                        Modifiers.Builder()
                            .setClickable(open(choice.value, choice.key to choice.value))
                            .setSemantics(Semantics.Builder().setContentDescription("$title ${choice.label} 시작").build())
                            .setBackground(
                                Background.Builder()
                                    .setColor(argb(choice.ground.toArgb()))
                                    .setCorner(Corner.Builder().setRadius(dp(38 * unit)).build())
                                    .build(),
                            )
                            .build(),
                    )
                    .addContent(
                        Column.Builder()
                            .setHorizontalAlignment(LayoutElementBuilders.HORIZONTAL_ALIGN_CENTER)
                            .addContent(words(choice.label, 24f, Ink.White, LayoutElementBuilders.FONT_WEIGHT_BOLD, 1))
                            .addContent(words(choice.under, 12f, Ink.White, LayoutElementBuilders.FONT_WEIGHT_MEDIUM, 1))
                            .build(),
                    )
                    .build(),
            )
        }
        return Box.Builder()
            .setWidth(expand())
            .setHeight(expand())
            .setModifiers(Modifiers.Builder().setClickable(open()).build())
            .addContent(
                Column.Builder()
                    .setHorizontalAlignment(LayoutElementBuilders.HORIZONTAL_ALIGN_CENTER)
                    .addContent(words(title, 17f, Ink.White, LayoutElementBuilders.FONT_WEIGHT_BOLD, 1))
                    .addContent(gap(8 * unit))
                    .addContent(row.build())
                    .addContent(gap(7 * unit))
                    .addContent(words(line, 12f, Ink.Sub, LayoutElementBuilders.FONT_WEIGHT_MEDIUM, 1))
                    .build(),
            )
            .build()
    }

    fun layout(face: TileFace, shape: DeviceParameters): LayoutElement {
        val unit = minOf(shape.screenWidthDp, shape.screenHeightDp).coerceAtLeast(160) / 192f
        val column = Column.Builder()
            .setWidth(dp(146 * unit))
            .setHorizontalAlignment(LayoutElementBuilders.HORIZONTAL_ALIGN_CENTER)
            .addContent(words(face.top, 13f, Ink.BlueText, LayoutElementBuilders.FONT_WEIGHT_MEDIUM, 1))
            .addContent(gap(2 * unit))
        if (face.name.isNotEmpty()) column.addContent(words(face.name, 14f, Ink.Amber, LayoutElementBuilders.FONT_WEIGHT_BOLD, 1))
        column.addContent(words(face.title, if (face.big) 22f else 18f, Ink.White, LayoutElementBuilders.FONT_WEIGHT_BOLD, 2))
        if (face.line.isNotEmpty()) {
            column.addContent(gap(2 * unit))
                .addContent(words(face.line, if (face.big) 16f else 14f, Ink.Sub, LayoutElementBuilders.FONT_WEIGHT_MEDIUM, if (face.name.isEmpty()) 2 else 1))
        }
        column.addContent(gap(9 * unit)).addContent(pill(face.button, unit))

        val spoken = listOf(face.top, face.name, face.title, face.line, face.button).filter { it.isNotEmpty() }.joinToString(", ")
        val root = Box.Builder()
            .setWidth(expand())
            .setHeight(expand())
            .setModifiers(
                Modifiers.Builder()
                    .setClickable(open())
                    .setSemantics(Semantics.Builder().setContentDescription(spoken).build())
                    .build(),
            )
        if (face.share != null) {
            root.addContent(ring(360f, Ink.Track, unit))
            if (face.share > 0f) root.addContent(ring((360f * face.share).coerceAtLeast(4f), Ink.Blue, unit))
        }
        return root.addContent(column.build()).build()
    }

    private fun words(text: String, size: Float, color: Color, weight: Int, lines: Int): LayoutElement =
        Text.Builder()
            .setText(RowText.keepWords(text))
            .setMaxLines(lines)
            .setOverflow(LayoutElementBuilders.TEXT_OVERFLOW_ELLIPSIZE)
            .setMultilineAlignment(LayoutElementBuilders.TEXT_ALIGN_CENTER)
            .setFontStyle(FontStyle.Builder().setSize(sp(size)).setWeight(weight).setColor(argb(color.toArgb())).build())
            .build()

    private fun gap(height: Float): LayoutElement = Spacer.Builder().setHeight(dp(height)).build()

    private fun pill(text: String, unit: Float): LayoutElement =
        Box.Builder()
            .setHeight(dp(34 * unit))
            .setModifiers(
                Modifiers.Builder()
                    .setClickable(open())
                    .setBackground(
                        Background.Builder()
                            .setColor(argb(Ink.BlueCard.toArgb()))
                            .setCorner(Corner.Builder().setRadius(dp(17 * unit)).build())
                            .build(),
                    )
                    .setPadding(Padding.Builder().setStart(dp(16 * unit)).setEnd(dp(16 * unit)).build())
                    .build(),
            )
            .addContent(words(text, 14f, Ink.White, LayoutElementBuilders.FONT_WEIGHT_BOLD, 1))
            .build()

    private fun ring(length: Float, color: Color, unit: Float): LayoutElement =
        Box.Builder()
            .setWidth(expand())
            .setHeight(expand())
            .setModifiers(Modifiers.Builder().setPadding(Padding.Builder().setAll(dp(3 * unit)).build()).build())
            .addContent(
                Arc.Builder()
                    .setAnchorAngle(degrees(0f))
                    .setAnchorType(LayoutElementBuilders.ARC_ANCHOR_START)
                    .addContent(
                        ArcLine.Builder()
                            .setLength(degrees(length))
                            .setThickness(dp(6 * unit))
                            .setColor(argb(color.toArgb()))
                            .build(),
                    )
                    .build(),
            )
            .build()

    private fun open(id: String = "open", extra: Pair<String, String>? = null): Clickable =
        Clickable.Builder()
            .setId(id)
            .setOnClick(
                ActionBuilders.LaunchAction.Builder()
                    .setAndroidActivity(
                        ActionBuilders.AndroidActivity.Builder()
                            .setPackageName(context.packageName)
                            .setClassName(screen.name)
                            .apply { if (extra != null) addKeyToExtraMapping(extra.first, ActionBuilders.stringExtra(extra.second)) }
                            .build(),
                    )
                    .build(),
            )
            .build()
}
