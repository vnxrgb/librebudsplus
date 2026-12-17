// LibreBuds - Copyright (C) 2026 LibreBuds contributors - SPDX-License-Identifier: GPL-3.0-or-later
package io.github.librebuds.service

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.pm.PackageManager
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import io.github.librebuds.MainActivity
import io.github.librebuds.R
import io.github.librebuds.state.AppPreferences
import io.github.librebuds.state.BudsState

internal fun crossedLowThreshold(previous: Int?, current: Int?, charging: Boolean): Int? {
    if (previous == null || current == null || charging || previous !in 0..100 || current !in 0..100) return null
    return listOf(5, 10, 20).firstOrNull { previous > it && current <= it }
}

internal fun chargeCompleted(previous: Int?, current: Int?, wasCharging: Boolean): Boolean =
    previous != null && previous in 0..99 && current == 100 && wasCharging

/** Consumes the service's existing state updates, without additional timers or Bluetooth reads. */
internal class BatteryAlerts(private val context: Context) {
    private var previous: BudsState? = null
    private val preferences = AppPreferences(context)

    fun update(state: BudsState) {
        if (!state.isConnected || state.address == null || state.battery == null) return
        val old = previous
        previous = state
        if (old == null || old.address != state.address || old.profileId != state.profileId) return
        val before = old.battery ?: return
        val now = state.battery
        val sides = listOf(
            SideReading(R.string.left, before.left, now.left, before.leftCharging, now.leftCharging),
            SideReading(R.string.right, before.right, now.right, before.rightCharging, now.rightCharging)
        )
        sides.forEachIndexed { index, side ->
            val name = context.getString(side.label)
            if (preferences.lowBatteryAlerts) crossedLowThreshold(side.previous, side.current, side.charging == true)?.let {
                notify(state, 310 + index, context.getString(R.string.everyday_low_battery_message, name, side.current ?: it))
            }
            if (preferences.chargeCompleteAlerts && chargeCompleted(side.previous, side.current, side.wasCharging == true))
                notify(state, 320 + index, context.getString(R.string.everyday_charge_message, name))
        }
        val left = now.left
        val right = now.right
        val oldLeft = before.left
        val oldRight = before.right
        if (preferences.batteryImbalanceAlerts && left != null && right != null && oldLeft != null && oldRight != null &&
            left in 0..100 && right in 0..100 && oldLeft in 0..100 && oldRight in 0..100 &&
            now.leftCharging == false && now.rightCharging == false &&
            kotlin.math.abs(left - right) >= 25 && kotlin.math.abs(oldLeft - oldRight) < 25) {
            notify(state, 330, context.getString(R.string.everyday_imbalance_message, left, right))
        }
    }

    private data class SideReading(val label: Int, val previous: Int?, val current: Int?, val wasCharging: Boolean?, val charging: Boolean?)

    private fun notify(state: BudsState, id: Int, message: String) {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        manager.createNotificationChannel(NotificationChannel("battery_alerts",
            context.getString(R.string.everyday_battery_alerts), NotificationManager.IMPORTANCE_DEFAULT))
        val open = PendingIntent.getActivity(context, id, MainActivity.openIntent(context, state.address),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val notification = NotificationCompat.Builder(context, "battery_alerts")
            .setSmallIcon(R.drawable.ic_buds)
            .setContentTitle(state.name ?: context.getString(R.string.everyday_battery_alerts))
            .setContentText(message).setContentIntent(open)
            .setAutoCancel(true).setOnlyAlertOnce(true)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE).build()
        try { manager.notify(id, notification) } catch (_: SecurityException) { }
    }
}
