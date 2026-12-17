// LibreBuds - Copyright (C) 2026 LibreBuds contributors - SPDX-License-Identifier: GPL-3.0-or-later
package io.github.librebuds.ui.model

import android.content.Context
import io.github.librebuds.LibreBudsApp
import io.github.librebuds.R
import io.github.librebuds.state.BudsState

/** Only a live control channel can expose interactive noise controls. */
internal fun quickNoiseModes(context: Context, state: BudsState): List<NoiseControlMode> =
    if (state.isConnected && state.address != null) offeredModes(listedModes(LibreBudsApp.from(context).profile(state.profileId)), io.github.librebuds.state.AppPreferences(context).showOffMode)
    else emptyList()

internal fun matchesNoiseTarget(state: BudsState, address: String?, profileId: String?): Boolean =
    state.isConnected && address != null && state.address == address && state.profileId == profileId

internal data class QuickNoiseButton(val mode: NoiseControlMode, val container: Int, val icon: Int, val label: Int)

internal val quickNoiseButtons = listOf(
    QuickNoiseButton(NoiseControlMode.AWARENESS, R.id.quick_mode_awareness, R.id.quick_mode_awareness_icon, R.id.quick_mode_awareness_label),
    QuickNoiseButton(NoiseControlMode.OFF, R.id.quick_mode_off, R.id.quick_mode_off_icon, R.id.quick_mode_off_label),
    QuickNoiseButton(NoiseControlMode.NOISE_CANCELLATION, R.id.quick_mode_cancellation, R.id.quick_mode_cancellation_icon, R.id.quick_mode_cancellation_label),
)

internal val NoiseControlMode.quickLabel: Int
    get() = when (this) {
        NoiseControlMode.AWARENESS -> R.string.awareness
        NoiseControlMode.OFF -> R.string.off
        NoiseControlMode.NOISE_CANCELLATION -> R.string.quick_anc
    }
