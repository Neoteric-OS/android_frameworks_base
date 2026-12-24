/*
 * Copyright (C) 2026 The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.qs.panels.domain.startable

import android.content.Context
import android.os.Bundle
import com.android.internal.infra.AndroidFuture
import com.android.systemui.CoreStartable
import com.android.systemui.common.shared.model.Text.Companion.loadText
import com.android.systemui.dagger.SysUISingleton
import com.android.systemui.dagger.qualifiers.Application
import com.android.systemui.dagger.qualifiers.Main
import com.android.systemui.plugins.qs.QSTile
import com.android.systemui.qs.panels.domain.interactor.EditTilesListInteractor
import com.android.systemui.qs.panels.domain.interactor.TilesAvailabilityInteractor
import com.android.systemui.qs.pipeline.domain.interactor.CurrentTilesInteractor
import com.android.systemui.qs.pipeline.shared.TileSpec
import com.android.systemui.shade.ShadeDisplayAware
import com.android.systemui.statusbar.CommandQueue
import javax.inject.Inject
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Handles privileged remote Quick Settings tile queries and clicks routed through
 * [CommandQueue] so system clients can dynamically enumerate and toggle any platform tile.
 */
@SysUISingleton
class QSTileRemoteController
@Inject
constructor(
    private val commandQueue: CommandQueue,
    private val currentTilesInteractor: CurrentTilesInteractor,
    private val editTilesListInteractor: EditTilesListInteractor,
    private val tilesAvailabilityInteractor: TilesAvailabilityInteractor,
    @ShadeDisplayAware private val context: Context,
    @Application private val scope: CoroutineScope,
    @Main private val mainDispatcher: CoroutineDispatcher,
) : CoreStartable, CommandQueue.Callbacks {

    private val offPanelMutex = Mutex()
    private val offPanelTiles = mutableMapOf<TileSpec, QSTile>()
    private var cachedUserId: Int = -1

    override fun start() {
        commandQueue.addCallback(this)

        // Evict cached off-panel tiles if they are added to the active QS panel or user changes
        scope.launch {
            currentTilesInteractor.currentTiles.collect { models ->
                val activeSpecs = models.map { it.spec }.toSet()
                offPanelMutex.withLock {
                    val toRemove = offPanelTiles.keys.filter { it in activeSpecs }
                    for (spec in toRemove) {
                        offPanelTiles.remove(spec)?.destroy()
                    }
                }
            }
        }
        scope.launch {
            currentTilesInteractor.userId.collect { userId ->
                offPanelMutex.withLock {
                    if (cachedUserId != -1 && cachedUserId != userId) {
                        offPanelTiles.values.forEach { it.destroy() }
                        offPanelTiles.clear()
                    }
                    cachedUserId = userId
                }
            }
        }
    }

    override fun getAvailableQsTiles(future: AndroidFuture<Bundle>) {
        scope.launch {
            try {
                val editTilesData = editTilesListInteractor.getTilesToEdit()
                val currentSpecs = currentTilesInteractor.currentTilesSpecs.toSet()
                val unavailable =
                    tilesAvailabilityInteractor.getUnavailableTiles(
                        editTilesData.stockTiles.map { it.tileSpec }.minus(currentSpecs)
                    )

                val specs = ArrayList<String>()
                val labels = ArrayList<String>()
                val iconResIds = ArrayList<Int>()

                for (tile in editTilesData.stockTiles) {
                    if (tile.tileSpec in unavailable) continue
                    val specStr = tile.tileSpec.spec
                    val label =
                        tile.label.loadText(context)?.takeIf { it.isNotBlank() } ?: specStr
                    val iconResId = tile.icon.resId ?: 0
                    specs.add(specStr)
                    labels.add(label)
                    iconResIds.add(iconResId)
                }

                val result = Bundle().apply {
                    putStringArrayList(KEY_SPECS, specs)
                    putStringArrayList(KEY_LABELS, labels)
                    putIntArray(KEY_ICON_RES_IDS, iconResIds.toIntArray())
                }
                future.complete(result)
            } catch (t: Throwable) {
                future.completeExceptionally(t)
            }
        }
    }

    override fun clickTileBySpec(tileSpec: String?) {
        if (tileSpec.isNullOrBlank()) return
        val spec = TileSpec.create(tileSpec)
        if (spec is TileSpec.Invalid) return

        scope.launch {
            val existing =
                currentTilesInteractor.currentTiles.value.firstOrNull { it.spec == spec }?.tile
            if (existing != null) {
                clickTileInternal(existing)
                return@launch
            }

            if (spec is TileSpec.PlatformTileSpec) {
                val tile = getOrCreateOffPanelTile(spec) ?: return@launch
                clickTileInternal(tile)
            }
        }
    }

    private suspend fun getOrCreateOffPanelTile(spec: TileSpec.PlatformTileSpec): QSTile? {
        return offPanelMutex.withLock {
            val cached = offPanelTiles[spec]
            if (cached != null && !cached.isDestroyed && cached.isAvailable) {
                return@withLock cached
            }
            if (cached != null) {
                offPanelTiles.remove(spec)
                if (!cached.isDestroyed) {
                    cached.destroy()
                }
            }

            val created = withContext(mainDispatcher) { currentTilesInteractor.createTileSync(spec) }
                ?: return@withLock null
            if (!created.isAvailable) {
                created.destroy()
                return@withLock null
            }
            cachedUserId = currentTilesInteractor.userId.value
            offPanelTiles[spec] = created
            created
        }
    }

    private suspend fun clickTileInternal(tile: QSTile) {
        val wasListening = tile.isListening
        val token = if (!wasListening) Any() else null
        if (token != null) {
            tile.setListening(token, true)
            delay(LISTENING_SETTLE_MS)
        }
        try {
            withContext(mainDispatcher) {
                if (tile.state.handlesSecondaryClick) {
                    tile.secondaryClick(null)
                } else {
                    tile.click(null)
                }
            }
        } finally {
            if (token != null) {
                delay(POST_CLICK_HOLD_MS)
                tile.setListening(token, false)
            }
        }
    }

    companion object {
        private const val KEY_SPECS = "specs"
        private const val KEY_LABELS = "labels"
        private const val KEY_ICON_RES_IDS = "icon_res_ids"
        private const val LISTENING_SETTLE_MS = 150L
        private const val POST_CLICK_HOLD_MS = 500L
    }
}
