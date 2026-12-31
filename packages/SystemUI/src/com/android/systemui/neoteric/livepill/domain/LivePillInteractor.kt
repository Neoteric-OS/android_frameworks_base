/*
 * Copyright (C) 2026 Neoteric OS
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.neoteric.livepill.domain

import android.content.Context
import android.view.Display.DEFAULT_DISPLAY
import com.android.app.displaylib.PerDisplayRepository
import com.android.internal.util.neoteric.cutout.LivePillCutout
import com.android.systemui.activity.data.repository.ActivityManagerRepository
import com.android.systemui.dagger.SysUISingleton
import com.android.systemui.dagger.qualifiers.Application
import com.android.systemui.desktop.domain.interactor.DesktopInteractor
import com.android.systemui.display.dagger.SystemUIDisplaySubcomponent
import com.android.systemui.keyguard.domain.interactor.KeyguardInteractor
import com.android.systemui.log.LogBuffer
import com.android.systemui.log.core.Logger
import com.android.systemui.neoteric.livepill.data.LivePillRepository
import com.android.systemui.neoteric.livepill.shared.LivePillAction
import com.android.systemui.neoteric.livepill.shared.LivePillActivity
import com.android.systemui.neoteric.livepill.shared.LivePillActivity.Rank
import com.android.systemui.neoteric.livepill.shared.LivePillActivityOrder
import com.android.systemui.res.R
import com.android.systemui.statusbar.chips.StatusBarChipsLog
import com.android.systemui.statusbar.chips.casttootherdevice.ui.viewmodel.CastToOtherDeviceChipViewModel
import com.android.systemui.statusbar.chips.screenrecord.domain.interactor.ScreenRecordChipInteractor
import com.android.systemui.statusbar.chips.screenrecord.ui.viewmodel.ScreenRecordChipViewModel
import com.android.systemui.statusbar.chips.ui.model.OngoingActivityChipModel
import com.android.systemui.statusbar.notification.domain.interactor.HeadsUpNotificationInteractor
import com.android.systemui.statusbar.policy.onConfigChanged
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.shareIn
import kotlinx.coroutines.launch

/** What LivePill has to show. Empty means that there should be no LivePill at all. */
data class LivePillContent(
    val activities: List<LivePillActivity> = emptyList(),
    /** Short-lived announcement that takes precedence over [activities]. */
    val glance: LivePillActivity? = null,
) {
    val isEmpty: Boolean
        get() = activities.isEmpty() && glance == null
}

/** Decides what LivePill shows and when it may be on screen. */
@SysUISingleton
class LivePillInteractor
@Inject
constructor(
    @Application private val context: Context,
    private val repository: LivePillRepository,
    private val notificationSource: LivePillNotificationSource,
    private val mediaSource: LivePillMediaSource,
    private val systemSource: LivePillSystemSource,
    private val screenRecordInteractor: ScreenRecordChipInteractor,
    private val activityManagerRepository: ActivityManagerRepository,
    private val displaySubcomponents: PerDisplayRepository<SystemUIDisplaySubcomponent>,
    private val keyguardInteractor: KeyguardInteractor,
    private val desktopInteractor: DesktopInteractor,
    private val headsUpInteractor: HeadsUpNotificationInteractor,
    @StatusBarChipsLog logBuffer: LogBuffer,
) {
    private val logger = Logger(logBuffer, "LivePill")

    private val glance = MutableStateFlow<LivePillActivity?>(null)
    private val isGlanceHeld = MutableStateFlow(false)

    private val _content = MutableStateFlow(LivePillContent())
    val content: Flow<LivePillContent> = _content

    /** Runs LivePill for as long as it is enabled. Never returns. */
    suspend fun run() {
        val display = displaySubcomponents[DEFAULT_DISPLAY] ?: return
        // Recheck the active panel when a foldable changes displays. Keep the user's setting.
        val supported =
            display.statusBarConfigurationController.onConfigChanged
                .map { LivePillCutout.isSupported(context) }
                .onStart { emit(LivePillCutout.isSupported(context)) }
                .distinctUntilChanged()
        combine(repository.isEnabled, supported) { enabled, available -> enabled && available }
            .distinctUntilChanged()
            .collectLatest { isEnabled ->
                if (isEnabled) {
                    try {
                        runWhileEnabled(display)
                    } finally {
                        glance.value = null
                        isGlanceHeld.value = false
                        _content.value = LivePillContent()
                        repository.ownsOngoingActivities.value = false
                        repository.announcesCharging.value = false
                        repository.footprint.value = null
                    }
                }
            }
    }

    private suspend fun runWhileEnabled(display: SystemUIDisplaySubcomponent) {
        val ownsStatusBar = ownsStatusBar(display)
        val isOnScreen =
            combine(ownsStatusBar, isUnobstructed(display)) { owns, clear -> owns && clear }
        coroutineScope {
            launch { ownsStatusBar.collect { repository.ownsOngoingActivities.value = it } }
            launch {
                combine(isOnScreen, activities(display), glance) { onScreen, activities, glance ->
                        if (onScreen) LivePillContent(activities, glance) else LivePillContent()
                    }
                    .distinctUntilChanged()
                    .collect { _content.value = it }
            }
            launch {
                combine(isOnScreen, repository.areSystemEventsEnabled) { visible, enabled ->
                        visible && enabled
                    }
                    .distinctUntilChanged()
                    .flatMapLatest { enabled ->
                        repository.announcesCharging.value = enabled
                        if (enabled) systemSource.glances else flowOf(null)
                    }
                    .collect { glance.value = it }
            }
            launch {
                // A glance leaves by itself, but never while the user is busy with it.
                glance.collectLatest { current ->
                    if (current != null) {
                        delay(GLANCE_DURATION_MS)
                        isGlanceHeld.first { held -> !held }
                        glance.value = null
                    }
                }
            }
        }
    }

    /** Dismisses the currently showing glance. */
    fun dismissGlance() {
        glance.value = null
    }

    /** Keeps the current glance around while the user interacts with it. */
    fun holdGlance(held: Boolean) {
        isGlanceHeld.value = held
    }

    /** Whether LivePill, rather than the status bar's own chips, presents ongoing activities. */
    private fun ownsStatusBar(display: SystemUIDisplaySubcomponent): Flow<Boolean> =
        combine(
                // Content is unredacted, so LivePill stays away from anything shown over keyguard.
                @Suppress("DEPRECATION") keyguardInteractor.isKeyguardShowing,
                desktopInteractor.useDesktopStatusBar,
                display.disableFlagsInteractor.disableFlags,
            ) { isKeyguardShowing, isDesktop, disableFlags ->
                !isKeyguardShowing && !isDesktop && disableFlags.areNotificationIconsEnabled
            }
            .distinctUntilChanged()

    private fun isUnobstructed(display: SystemUIDisplaySubcomponent): Flow<Boolean> =
        combine(
                display.statusBarVisibilityInteractor.shouldHomeStatusBarBeVisible,
                headsUpInteractor.hasPinnedRows.onStart { emit(false) },
            ) { isStatusBarVisible, hasHeadsUp ->
                isStatusBarVisible && !hasHeadsUp
            }
            .distinctUntilChanged()

    private fun CoroutineScope.activities(
        display: SystemUIDisplaySubcomponent
    ): Flow<List<LivePillActivity>> {
        val chips = display.ongoingActivityChipsViewModel.rankedChips
        val notifications =
            combine(notificationSource.activities, chips) { activities, chips ->
                val metrics = chips.associate { it.notificationKey to it.content }
                // The chip pipeline already resolved the short form of promoted notifications.
                activities.map { activity ->
                    val metric =
                        metrics[activity.key].takeUnless {
                            it is OngoingActivityChipModel.Content.IconOnly
                        }
                    if (metric != null) activity.copy(metric = metric) else activity
                }
            }
        val media =
            repository.isMediaEnabled.flatMapLatest {
                if (it) mediaSource.activities else flowOf(emptyList())
            }
        val flashlight =
            repository.areSystemEventsEnabled.flatMapLatest {
                if (it) systemSource.flashlight else flowOf(null)
            }
        val all =
            combine(
                    chips.map { chips -> chips.mapNotNull { it.toCaptureActivity() } },
                    notifications,
                    media.onStart { emit(emptyList()) },
                    flashlight.onStart { emit(null) },
                ) { captures, notifications, media, flashlight ->
                    captures + notifications + media + listOfNotNull(flashlight)
                }
                // Visibility and ordering must see the same starts, with one listener per source.
                .shareIn(this, SharingStarted.Lazily, replay = 1)
        val visibility =
            all.map { activities -> activities.mapNotNull { it.uid }.toSet() }
                .distinctUntilChanged()
                .flatMapLatest { uids -> visibleUids(uids).map { visible -> uids to visible } }
        val order = LivePillActivityOrder()
        return combine(all, visibility) { activities, (observed, visible) ->
                // A new player may already be in the foreground. Wait for its initial visibility
                // before showing it, even if we have a cached result for the previous player.
                if (activities.any { it.uid != null && it.uid !in observed }) return@combine null
                order.rankActivities(activities, visible)
            }
            .filterNotNull()
            .distinctUntilChanged()
    }

    private fun visibleUids(uids: Set<Int>): Flow<Set<Int>> {
        if (uids.isEmpty()) return flowOf(emptySet())
        val flows =
            uids.map { uid ->
                activityManagerRepository
                    .createIsAppVisibleFlow(uid, logger, "LivePill[$uid]")
                    .map { isVisible -> if (isVisible) uid else null }
            }
        return combine(flows) { it.filterNotNull().toSet() }
    }

    /** Recording, sharing and casting have no notification; their chip is the only source. */
    private fun OngoingActivityChipModel.Active.toCaptureActivity(): LivePillActivity? {
        if (notificationKey != null || isHidden) return null
        val title =
            context.getString(
                when {
                    key == ScreenRecordChipViewModel.KEY -> R.string.live_pill_recording
                    key == CastToOtherDeviceChipViewModel.KEY -> R.string.live_pill_casting
                    else -> R.string.live_pill_sharing
                }
            )
        return LivePillActivity(
            key = key,
            rank = Rank.Capture,
            icon = (icon as? OngoingActivityChipModel.ChipIcon.SingleColorIcon)?.impl,
            source = title,
            title = title,
            metric = content.takeUnless { it is OngoingActivityChipModel.Content.IconOnly },
            accent = context.getColor(R.color.live_pill_capture),
            actions =
                listOfNotNull(
                    captureStopAction(
                        key,
                        context.getString(R.string.live_pill_stop),
                        clickBehavior,
                        screenRecordInteractor::stopRecording,
                    )
                ),
        )
    }

    private companion object {
        const val GLANCE_DURATION_MS = 4_000L
    }
}

/**
 * The recording chip opens a toolbar or dialog. LivePill already offers an explicit Stop button.
 */
fun captureStopAction(
    key: String,
    label: String,
    behavior: OngoingActivityChipModel.ClickBehavior,
    stopRecording: () -> Unit,
): LivePillAction? {
    if (behavior !is OngoingActivityChipModel.ClickBehavior.ExpandAction) return null
    return LivePillAction(
        label,
        // The same plain button the torch card offers to turn itself off.
        tone = LivePillAction.Tone.Neutral,
        perform =
            if (key == ScreenRecordChipViewModel.KEY) {
                { stopRecording() }
            } else {
                behavior.onClick
            },
    )
}
