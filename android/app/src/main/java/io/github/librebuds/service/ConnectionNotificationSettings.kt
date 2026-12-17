// LibreBuds - Copyright (C) 2026 LibreBuds contributors - SPDX-License-Identifier: GPL-3.0-or-later
package io.github.librebuds.service

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.util.Log
import android.widget.Toast
import io.github.librebuds.R

/** The user, not the app, owns notification channel visibility. Never stop the Bluetooth service
 * or recreate a channel with a different ID to override the user's notification preference. */
internal object ConnectionNotificationSettings {
    const val CHANNEL_ID = "connection"
    const val NOTIFICATION_ID = 1

    /** An enabled channel alone is not proof that a foreground notification is posted. */
    fun isPosted(context: Context): Boolean {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return false
        return isVisible(context) && manager.activeNotifications.any {
            it.id == NOTIFICATION_ID && it.notification.channelId == CHANNEL_ID
        }
    }

    fun ensureChannel(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        if (manager.getNotificationChannel(CHANNEL_ID) != null) return
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, context.getString(R.string.notification_channel_connection), NotificationManager.IMPORTANCE_LOW).apply {
                description = context.getString(R.string.notification_channel_connection_description)
                setShowBadge(false)
            }
        )
    }

    fun isVisible(context: Context): Boolean {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return false
        return manager.areNotificationsEnabled() &&
            manager.getNotificationChannel(CHANNEL_ID)?.importance != NotificationManager.IMPORTANCE_NONE
    }

    fun intent(context: Context): Intent = Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS)
        .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
        .putExtra(Settings.EXTRA_CHANNEL_ID, CHANNEL_ID)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    fun open(context: Context) {
        ensureChannel(context)
        val manager = context.getSystemService(NotificationManager::class.java)
        val appSettings = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
            .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        // When all notifications are denied, the app-level screen can restore permission.
        val candidates = if (manager?.areNotificationsEnabled() == false)
            listOf(appSettings, intent(context)) else listOf(intent(context), appSettings)
        for (candidate in candidates) {
            try {
                context.startActivity(candidate)
                return
            } catch (e: ActivityNotFoundException) {
                Log.w("NotificationSettings", "Settings activity unavailable", e)
            } catch (e: SecurityException) {
                Log.w("NotificationSettings", "Settings activity restricted", e)
            }
        }
        Toast.makeText(context, R.string.persistent_notification_settings_unavailable, Toast.LENGTH_SHORT).show()
    }
}
