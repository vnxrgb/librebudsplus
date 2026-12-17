// LibreBuds - Copyright (C) 2026 LibreBuds contributors - SPDX-License-Identifier: GPL-3.0-or-later
package io.github.librebuds.service

import android.app.KeyguardManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
import io.github.librebuds.LibreBudsApp
import io.github.librebuds.protocol.command.AncMode
import io.github.librebuds.state.BudsState
import io.github.librebuds.ui.model.listedMode
import io.github.librebuds.ui.model.matchesNoiseTarget
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/** Explicit, non-exported notification actions; never connect or take over another pair. */
class NoiseControlReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_SET_MODE) return
        if (context.getSystemService(KeyguardManager::class.java)?.isDeviceLocked == true) return
        val address = intent.getStringExtra(EXTRA_ADDRESS)
        val profile = intent.getStringExtra(EXTRA_PROFILE)
        val app = LibreBudsApp.from(context)
        val pending = goAsync()
        app.appScope.launch {
            try {
                val state = app.controller.state.value
                if (!matchesNoiseTarget(state, address, profile)) return@launch
                val mode = listedMode(intent.getIntExtra(EXTRA_MODE, -1), app.profile(state.profileId)) ?: return@launch
                withTimeoutOrNull(11_000L) { app.controller.setAnc(mode) }
                    ?.onFailure { Log.w("NoiseControlReceiver", "Noise control command failed", it) }
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        private const val ACTION_SET_MODE = "io.github.librebuds.action.NOTIFICATION_SET_NOISE_MODE"
        private const val EXTRA_ADDRESS = "address"
        private const val EXTRA_PROFILE = "profile"
        private const val EXTRA_MODE = "mode"

        internal fun intent(context: Context, state: BudsState, mode: AncMode): PendingIntent {
            val target = Intent(context, NoiseControlReceiver::class.java)
                .setAction(ACTION_SET_MODE)
                .setData(Uri.Builder().scheme("librebuds").authority("noise-control")
                    .appendPath(state.address.orEmpty()).appendPath(state.profileId)
                    .appendPath(mode.code.toString()).build())
                .putExtra(EXTRA_ADDRESS, state.address)
                .putExtra(EXTRA_PROFILE, state.profileId)
                .putExtra(EXTRA_MODE, mode.code)
            return PendingIntent.getBroadcast(context, mode.code, target,
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        }
    }
}
