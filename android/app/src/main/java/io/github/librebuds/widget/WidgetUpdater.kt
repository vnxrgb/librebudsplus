// LibreBuds - Copyright (C) 2026 LibreBuds contributors - SPDX-License-Identifier: GPL-3.0-or-later
package io.github.librebuds.widget

import io.github.librebuds.media.HuaweiMedia
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.service.quicksettings.TileService
import android.util.Log
import io.github.librebuds.qs.BudsTileService
import io.github.librebuds.state.AppPreferences
import io.github.librebuds.state.BudsRepository
import io.github.librebuds.state.BudsState
import io.github.librebuds.state.PresentationGate
import io.github.librebuds.qs.tileModel
import io.github.librebuds.ui.model.NoiseControlMode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** Pushes only visible changes to home-screen widgets and the Quick Settings tile. */
class WidgetUpdater(
    context: Context,
    private val repository: BudsRepository,
    private val scope: CoroutineScope,
) {
    private val context = context.applicationContext
    private val batteryGate = PresentationGate<List<Any?>>()
    private val noiseGate = PresentationGate<List<Any?>>()
    private val tileGate = PresentationGate<io.github.librebuds.qs.TileModel>()

    private val appearanceListener = android.content.SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        if (key == "accent_preset" || key == "show_off_mode" || key == "official_media_revision") scope.launch { runCatching { push(repository.state.value) } }
    }

    fun start() {
        context.getSharedPreferences("settings", Context.MODE_PRIVATE).registerOnSharedPreferenceChangeListener(appearanceListener)
        scope.launch {
            repository.state.collect { state ->
                // One failed push must not stop later updates.
                runCatching { push(state) }.onFailure { Log.w(TAG, "Widget/tile update failed", it) }
            }
        }
    }

    private fun push(state: BudsState) {
        val battery = state.battery.takeIf { state.isConnected }
        val batteryKey = listOf(state.profileId,HuaweiMedia.revisions.value,battery?.left, battery?.right, battery?.case,
            battery?.leftCharging, battery?.rightCharging, battery?.caseCharging)
        batteryGate.publish(batteryKey) {
            val manager = AppWidgetManager.getInstance(context)
            manager.getAppWidgetIds(ComponentName(context, BatteryWidget::class.java)).takeIf { it.isNotEmpty() }
                ?.let { manager.updateAppWidget(it, BatteryWidget.render(context, state)) }
        }
        val showOff = AppPreferences(context).showOffMode
        val noiseKey = listOf(state.profileId, showOff, AppPreferences(context).accentPreset, NoiseControlMode.of(state.anc).takeIf { state.isConnected })
        noiseGate.publish(noiseKey) {
            val manager = AppWidgetManager.getInstance(context)
            manager.getAppWidgetIds(ComponentName(context, NoiseControlWidget::class.java)).takeIf { it.isNotEmpty() }
                ?.let { manager.updateAppWidget(it, NoiseControlWidget.render(context, state, showOff)) }
        }
        tileGate.publish(tileModel(state)) {
            TileService.requestListeningState(context, ComponentName(context, BudsTileService::class.java))
        }
    }

    private companion object {
        const val TAG = "WidgetUpdater"
    }
}
