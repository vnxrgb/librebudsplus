// LibreBuds - Copyright (C) 2026 LibreBuds contributors - SPDX-License-Identifier: GPL-3.0-or-later
package io.github.librebuds.qs

import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import io.github.librebuds.LibreBudsApp
import io.github.librebuds.R
import io.github.librebuds.state.SettingChange
import io.github.librebuds.ui.model.matchesNoiseTarget
import io.github.librebuds.ui.model.settingsModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** Cycles only EQ presets reported as selectable by the current device. */
class EqTileService : TileService() {
    private var collector: Job? = null
    private var busy = false

    override fun onStartListening() {
        super.onStartListening()
        val app = LibreBudsApp.from(this)
        collector?.cancel()
        collector = app.appScope.launch {
            app.repository.state.collect { render() }
        }
        render()
    }

    override fun onStopListening() {
        collector?.cancel()
        collector = null
        super.onStopListening()
    }

    override fun onDestroy() {
        collector?.cancel()
        super.onDestroy()
    }

    override fun onClick() {
        super.onClick()
        if (isLocked) {
            unlockAndRun { cycle() }
        } else cycle()
    }

    private fun cycle() {
        if (busy) return
        val app = LibreBudsApp.from(this)
        val state = app.repository.state.value
        if (!state.isConnected) return
        val picker = settingsModel(app.profile(state.profileId), state).equalizer ?: return
        val options = picker.options
        if (options.size < 2) return
        val next = options[(options.indexOfFirst { it.code == picker.current } + 1) % options.size].code
        busy = true
        render()
        app.appScope.launch {
            try {
                if (matchesNoiseTarget(app.repository.state.value, state.address, state.profileId))
                    app.repository.apply(SettingChange.EqualizerPreset(next))
            } finally {
                busy = false
                render()
            }
        }
    }

    private fun render() {
        val tile = qsTile ?: return
        val app = LibreBudsApp.from(this)
        val state = app.repository.state.value
        val picker = settingsModel(app.profile(state.profileId), state).equalizer.takeIf { state.isConnected }
        tile.label = getString(R.string.everyday_eq_tile)
        tile.state = if (picker == null || picker.options.size < 2) Tile.STATE_UNAVAILABLE else Tile.STATE_ACTIVE
        val current = picker?.options?.firstOrNull { it.code == picker.current }
        tile.subtitle = when {
            busy -> getString(R.string.everyday_eq_tile_switching)
            picker == null -> getString(R.string.everyday_eq_tile_unavailable)
            current == null -> getString(R.string.not_reported)
            else -> current.label ?: current.key?.replace('_', ' ')?.replaceFirstChar { it.uppercase() } ?: current.code.toString()
        }
        tile.updateTile()
    }
}
