package com.honestfamily.dashboard.wear.stretch

import androidx.concurrent.futures.CallbackToFutureAdapter
import androidx.wear.protolayout.ResourceBuilders
import androidx.wear.protolayout.TimelineBuilders.Timeline
import androidx.wear.tiles.RequestBuilders
import androidx.wear.tiles.TileBuilders.Tile
import androidx.wear.tiles.TileService
import com.google.common.util.concurrent.ListenableFuture
import com.honestfamily.dashboard.wear.StretchActivity
import com.honestfamily.dashboard.wear.stretch.ui.Mood
import com.honestfamily.dashboard.wear.workout.TileLook

class StretchTile : TileService() {
    private val look by lazy { TileLook(this, StretchActivity::class.java) }

    override fun onTileRequest(requestParams: RequestBuilders.TileRequest): ListenableFuture<Tile> =
        CallbackToFutureAdapter.getFuture { done ->
            val choices = StretchRepo.get(applicationContext).courses.mapIndexed { at, course ->
                TileLook.Choice(course.name, "시작", StretchActivity.COURSE, course.key, if (at == 0) Mood.Card else Mood.Soft)
            }
            done.set(
                Tile.Builder()
                    .setResourcesVersion(VERSION)
                    .setTileTimeline(Timeline.fromLayoutElement(look.choices("스트레칭", "누르면 바로 시작해요", choices, requestParams.deviceConfiguration)))
                    .build(),
            )
            "tile"
        }

    override fun onTileResourcesRequest(requestParams: RequestBuilders.ResourcesRequest): ListenableFuture<ResourceBuilders.Resources> =
        CallbackToFutureAdapter.getFuture { done ->
            done.set(ResourceBuilders.Resources.Builder().setVersion(VERSION).build())
            "resources"
        }

    private companion object {
        const val VERSION = "1"
    }
}
