package com.honestfamily.dashboard.wear.work

import android.content.Context
import androidx.concurrent.futures.CallbackToFutureAdapter
import androidx.wear.protolayout.ResourceBuilders
import androidx.wear.protolayout.TimelineBuilders.Timeline
import androidx.wear.tiles.RequestBuilders
import androidx.wear.tiles.TileBuilders.Tile
import androidx.wear.tiles.TileService
import com.google.common.util.concurrent.ListenableFuture
import com.honestfamily.dashboard.wear.WatchActivity
import com.honestfamily.dashboard.wear.workout.TileLook
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

class WorkTile : TileService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val look by lazy { TileLook(this, WatchActivity::class.java) }

    override fun onTileRequest(requestParams: RequestBuilders.TileRequest): ListenableFuture<Tile> =
        CallbackToFutureAdapter.getFuture { done ->
            scope.launch {
                val repo = WorkRepo.get(applicationContext)
                repo.awaitReady()
                repo.settle()
                done.set(
                    Tile.Builder()
                        .setResourcesVersion(VERSION)
                        .setFreshnessIntervalMillis(FRESH_MS)
                        .setTileTimeline(Timeline.fromLayoutElement(look.layout(WorkFace.of(repo.home.value), requestParams.deviceConfiguration)))
                        .build(),
                )
                repo.look()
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

    companion object {
        private const val VERSION = "1"
        private const val FRESH_MS = 10L * 60 * 1000

        fun refresh(context: Context) {
            try {
                getUpdater(context).requestUpdate(WorkTile::class.java)
            } catch (e: Exception) {
            }
        }
    }
}
