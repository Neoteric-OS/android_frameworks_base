/*
 * Copyright (C) 2026 Neoteric OS
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.neoteric.livepill.data

import android.provider.Settings
import com.android.systemui.dagger.SysUISingleton
import com.android.systemui.shared.settings.data.repository.SystemSettingsRepository
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow

/** Horizontal span reserved for LivePill in the status bar, in absolute pixels. */
data class LivePillFootprint(val left: Int, val right: Int)

/**
 * LivePill's user settings, plus the state it shares with the rest of the status bar.
 *
 * Deliberately has no dependency on the status bar, so that the status bar can depend on it.
 */
@SysUISingleton
class LivePillRepository @Inject constructor(settings: SystemSettingsRepository) {

    val isEnabled: Flow<Boolean> = settings.boolSetting(Settings.System.LIVE_PILL_ENABLED, true)

    val isMediaEnabled: Flow<Boolean> = settings.boolSetting(Settings.System.LIVE_PILL_MEDIA, true)

    val areSystemEventsEnabled: Flow<Boolean> =
        settings.boolSetting(Settings.System.LIVE_PILL_SYSTEM_EVENTS, true)

    /**
     * True while LivePill presents ongoing activities on the default display, in which case the
     * status bar must not show its own chips for them.
     */
    val ownsOngoingActivities = MutableStateFlow(false)

    /**
     * True while LivePill announces charging, in which case the stock battery chip is redundant.
     */
    val announcesCharging = MutableStateFlow(false)

    /** Space the status bar has to keep clear for LivePill, or null if there is none. */
    val footprint = MutableStateFlow<LivePillFootprint?>(null)
}
