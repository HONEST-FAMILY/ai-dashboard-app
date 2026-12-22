package com.honestfamily.dashboard.wear.workout

import android.content.Context
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.concurrent.futures.CallbackToFutureAdapter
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
import androidx.wear.protolayout.LayoutElementBuilders.Spacer
import androidx.wear.protolayout.LayoutElementBuilders.Text
import androidx.wear.protolayout.ModifiersBuilders.Background
import androidx.wear.protolayout.ModifiersBuilders.Clickable
import androidx.wear.protolayout.ModifiersBuilders.Corner
import androidx.wear.protolayout.ModifiersBuilders.Modifiers
import androidx.wear.protolayout.ModifiersBuilders.Padding
import androidx.wear.protolayout.ModifiersBuilders.Semantics
import androidx.wear.protolayout.ResourceBuilders
import androidx.wear.protolayout.TimelineBuilders.Timeline
import androidx.wear.tiles.RequestBuilders
import androidx.wear.tiles.TileBuilders.Tile
import androidx.wear.tiles.TileService
import com.google.common.util.concurrent.ListenableFuture
import com.honestfamily.dashboard.wear.WorkoutActivity
import com.honestfamily.dashboard.wear.workout.ui.Ink
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

class WorkoutTile : TileService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    override fun onTileRequest(requestParams: RequestBuilders.TileRequest): ListenableFuture<Tile> =
        CallbackToFutureAdapter.getFuture { done ->
            scope.launch {
                val repo = WorkoutRepo.get(applicationContext)
                repo.awaitReady()
                repo.settle()
                val now = System.currentTimeMillis()
                val face = TileFace.of(repo.home.value, Day.of(now))
                done.set(
                    Tile.Builder()
                        .setResourcesVersion(VERSION)
                        .setFreshnessIntervalMillis(Day.untilNext(now).coerceAtMost(FRESH_MS))
                        .setTileTimeline(Timeline.fromLayoutElement(layout(face, requestParams.deviceConfiguration)))
                        .build(),
                )
            }
            "tile"
        }

    override fun onTileResourcesRequest(requestParams: RequestBuilders.ResourcesRequest): ListenableFuture<ResourceBuilders.Resources> =
        CallbackToFutureAdapter.getFuture { done ->
            done.set(ResourceBuilders.Resources.Builder().setVersion(VERSION).build())
            "resources"
        }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    private fun layout(face: TileFace, shape: DeviceParameters): LayoutElement {
        val unit = minOf(shape.screenWidthDp, shape.screenHeightDp).coerceAtLeast(160) / 192f
        val column = Column.Builder()
            .setWidth(dp(146 * unit))
            .setHorizontalAlignment(LayoutElementBuilders.HORIZONTAL_ALIGN_CENTER)
            .addContent(words(face.top, 13f, Ink.BlueText, LayoutElementBuilders.FONT_WEIGHT_MEDIUM, 1))
            .addContent(gap(2 * unit))
            .addContent(words(face.title, if (face.share != null) 22f else 18f, Ink.White, LayoutElementBuilders.FONT_WEIGHT_BOLD, 2))
        if (face.line.isNotEmpty()) {
            column.addContent(gap(2 * unit))
                .addContent(words(face.line, if (face.share != null) 16f else 14f, Ink.Sub, LayoutElementBuilders.FONT_WEIGHT_MEDIUM, 2))
        }
        column.addContent(gap(9 * unit)).addContent(pill(face.button, unit))

        val spoken = listOf(face.top, face.title, face.line, face.button).filter { it.isNotEmpty() }.joinToString(", ")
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

    private fun open(): Clickable =
        Clickable.Builder()
            .setId("open")
            .setOnClick(
                ActionBuilders.LaunchAction.Builder()
                    .setAndroidActivity(
                        ActionBuilders.AndroidActivity.Builder()
                            .setPackageName(packageName)
                            .setClassName(WorkoutActivity::class.java.name)
                            .build(),
                    )
                    .build(),
            )
            .build()

    companion object {
        private const val VERSION = "1"
        private const val FRESH_MS = 3L * 60 * 60 * 1000

        fun refresh(context: Context) {
            try {
                getUpdater(context).requestUpdate(WorkoutTile::class.java)
            } catch (e: Exception) {
            }
        }
    }
}
