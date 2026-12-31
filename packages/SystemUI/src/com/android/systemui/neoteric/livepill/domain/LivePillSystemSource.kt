/*
 * Copyright (C) 2026 Neoteric OS
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.neoteric.livepill.domain

import android.content.Context
import android.media.AudioManager
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.lifecycle.asFlow
import com.android.settingslib.bluetooth.CachedBluetoothDevice
import com.android.systemui.common.shared.model.Icon
import com.android.systemui.dagger.SysUISingleton
import com.android.systemui.dagger.qualifiers.Application
import com.android.systemui.dagger.qualifiers.Main
import com.android.systemui.flashlight.domain.interactor.FlashlightInteractor
import com.android.systemui.flashlight.flags.FlashlightStrength
import com.android.systemui.flashlight.shared.model.FlashlightModel
import com.android.systemui.neoteric.livepill.shared.LivePillAction
import com.android.systemui.neoteric.livepill.shared.LivePillActivity
import com.android.systemui.neoteric.livepill.shared.LivePillActivity.Rank
import com.android.systemui.neoteric.livepill.shared.LivePillTorchStrength
import com.android.systemui.res.R
import com.android.systemui.statusbar.chips.ui.model.OngoingActivityChipModel.Content
import com.android.systemui.statusbar.policy.BatteryController
import com.android.systemui.statusbar.policy.BluetoothController
import com.android.systemui.statusbar.policy.FlashlightController
import com.android.systemui.util.RingerModeTracker
import com.android.systemui.utils.coroutines.flow.conflatedCallbackFlow
import dagger.Lazy
import java.text.NumberFormat
import javax.inject.Inject
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge

/** Device state worth a glance, and hardware worth remembering to turn off. */
@SysUISingleton
class LivePillSystemSource
@Inject
constructor(
    @Application private val context: Context,
    @Main private val mainDispatcher: CoroutineDispatcher,
    private val batteryController: BatteryController,
    private val bluetoothController: BluetoothController,
    private val flashlightController: FlashlightController,
    private val flashlightInteractor: Lazy<FlashlightInteractor>,
    private val ringerModeTracker: RingerModeTracker,
) {
    private val isAdjustingTorch = MutableStateFlow(false)

    val flashlight: Flow<LivePillActivity?>
        get() =
            if (FlashlightStrength.isEnabled) {
                combine(flashlightInteractor.get().state, isAdjustingTorch) { state, adjusting ->
                    when {
                        state is FlashlightModel.Available && state.enabled ->
                            flashlightActivity(state as? FlashlightModel.Available.Level)
                        adjusting && state is FlashlightModel.Available.Level ->
                            flashlightActivity(state)
                        else -> null
                    }
                }
            } else {
                legacyFlashlight
            }

    private val legacyFlashlight: Flow<LivePillActivity?> =
        conflatedCallbackFlow {
                val listener =
                    object : FlashlightController.FlashlightListener {
                        override fun onFlashlightChanged(enabled: Boolean) {
                            trySend(enabled)
                        }

                        override fun onFlashlightError() {
                            trySend(false)
                        }

                        override fun onFlashlightAvailabilityChanged(available: Boolean) {
                            trySend(available && flashlightController.isEnabled)
                        }
                    }
                flashlightController.addCallback(listener)
                trySend(flashlightController.isEnabled)
                awaitClose { flashlightController.removeCallback(listener) }
            }
            .distinctUntilChanged()
            .map { isOn -> if (isOn) flashlightActivity() else null }

    private val charging: Flow<LivePillActivity> = callbackFlow {
        val listener =
            object : BatteryController.BatteryStateChangeCallback {
                var wasPluggedIn = batteryController.isPluggedIn

                override fun onBatteryLevelChanged(
                    level: Int,
                    pluggedIn: Boolean,
                    charging: Boolean,
                ) {
                    if (pluggedIn && !wasPluggedIn) {
                        trySend(
                            glance(
                                key = "charging",
                                icon = R.drawable.ic_live_pill_bolt,
                                title = R.string.live_pill_charging,
                                level = level,
                                accent = R.color.live_pill_charging,
                            )
                        )
                    }
                    wasPluggedIn = pluggedIn
                }
            }
        batteryController.addCallback(listener)
        awaitClose { batteryController.removeCallback(listener) }
    }

    private val ringer: Flow<LivePillActivity> =
        ringerModeTracker.ringerModeInternal
            .asFlow()
            .distinctUntilChanged()
            // The first value is the current mode, not a change.
            .drop(1)
            .map { mode ->
                when (mode) {
                    AudioManager.RINGER_MODE_SILENT ->
                        glance(
                            "ringer",
                            R.drawable.ic_volume_ringer_mute,
                            R.string.volume_ringer_status_silent,
                        )
                    AudioManager.RINGER_MODE_VIBRATE ->
                        glance(
                            "ringer",
                            R.drawable.ic_volume_ringer_vibrate,
                            R.string.volume_ringer_status_vibrate,
                        )
                    else ->
                        glance(
                            "ringer",
                            R.drawable.ic_volume_ringer,
                            R.string.volume_ringer_status_normal,
                        )
                }
            }
            .flowOn(mainDispatcher)

    private val bluetooth: Flow<LivePillActivity> = callbackFlow {
        fun connected(): Map<String, CachedBluetoothDevice> =
            bluetoothController.connectedDevices.associateBy { it.address }

        var known = connected().keys
        val callback =
            object : BluetoothController.Callback {
                override fun onBluetoothStateChange(enabled: Boolean) {}

                override fun onBluetoothDevicesChanged() {
                    val current = connected()
                    current
                        .filterKeys { it !in known }
                        .values
                        .firstOrNull()
                        ?.let { trySend(deviceGlance(it)) }
                    known = current.keys
                }
            }
        bluetoothController.addCallback(callback)
        awaitClose { bluetoothController.removeCallback(callback) }
    }

    val glances: Flow<LivePillActivity> = merge(charging, ringer, bluetooth)

    private fun flashlightActivity(
        level: FlashlightModel.Available.Level? = null
    ): LivePillActivity {
        val label = context.getString(R.string.quick_settings_flashlight_label)
        val isOn = level?.enabled != false
        return LivePillActivity(
            key = "flashlight",
            rank = Rank.Tool,
            icon =
                Icon.Resource(
                    if (isOn) R.drawable.vd_flashlight_on else R.drawable.vd_flashlight_off,
                    contentDescription = null,
                ),
            source = label,
            title = label,
            torchStrength =
                level?.let {
                    val interactor = flashlightInteractor.get()
                    fun applyLevel(target: Int, persist: Boolean) {
                        if (target == 0) {
                            interactor.setEnabled(false)
                            return
                        }
                        val current = interactor.state.value as? FlashlightModel.Available.Level
                        if (current != null && !current.enabled && target == current.level) {
                            interactor.setEnabled(true)
                        }
                        if (persist) interactor.setLevel(target)
                        else interactor.setTemporaryLevel(target)
                    }
                    it.toLivePillStrength(
                        preview = { target -> applyLevel(target, persist = false) },
                        commit = { target -> applyLevel(target, persist = true) },
                        onAdjusting = { adjusting -> isAdjustingTorch.value = adjusting },
                    )
                },
            actions =
                listOf(
                    if (isOn) {
                        LivePillAction(context.getString(R.string.live_pill_turn_off)) {
                            isAdjustingTorch.value = false
                            if (FlashlightStrength.isEnabled) {
                                flashlightInteractor.get().setEnabled(false)
                            } else {
                                flashlightController.setFlashlight(false)
                            }
                        }
                    } else {
                        LivePillAction(
                            context.getString(R.string.live_pill_turn_on),
                            tone = LivePillAction.Tone.Positive,
                            collapseOnPerform = false,
                        ) {
                            isAdjustingTorch.value = false
                            flashlightInteractor.get().setEnabled(true)
                        }
                    }
                ),
        )
    }

    private fun deviceGlance(device: CachedBluetoothDevice): LivePillActivity {
        val battery = device.batteryLevel.takeIf { it in 0..100 }
        val source = context.getString(R.string.quick_settings_bluetooth_label)
        return LivePillActivity(
            key = "bluetooth:${device.address}",
            rank = Rank.Live,
            icon = Icon.Resource(R.drawable.ic_bluetooth_connected, contentDescription = null),
            source = source,
            title = device.name.takeUnless { it.isNullOrBlank() } ?: source,
            metric = battery?.let { Content.Text(percent(it)) },
            level = battery?.let { it / 100f },
        )
    }

    private fun glance(
        key: String,
        @DrawableRes icon: Int,
        @StringRes title: Int,
        level: Int? = null,
        accent: Int? = null,
    ): LivePillActivity {
        val label = context.getString(title)
        return LivePillActivity(
            key = key,
            rank = Rank.Live,
            icon = Icon.Resource(icon, contentDescription = null),
            source = label,
            title = label,
            isCompactStatus = true,
            metric = level?.let { Content.Text(percent(it)) },
            level = level?.let { it / 100f },
            accent = accent?.let(context::getColor),
        )
    }

    private fun percent(value: Int): String =
        NumberFormat.getPercentInstance().format(value / 100.0)
}

private fun FlashlightModel.Available.Level.toLivePillStrength(
    preview: (Int) -> Unit,
    commit: (Int) -> Unit,
    onAdjusting: (Boolean) -> Unit,
): LivePillTorchStrength? =
    if (max > 1) {
        LivePillTorchStrength(
            level = if (enabled) level.coerceIn(1, max) else 0,
            max = max,
            preview = preview,
            commit = commit,
            onAdjusting = onAdjusting,
        )
    } else {
        null
    }
