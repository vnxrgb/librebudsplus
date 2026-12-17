// LibreBuds - Copyright (C) 2026 LibreBuds contributors - SPDX-License-Identifier: GPL-3.0-or-later
package io.github.librebuds.popup

import io.github.librebuds.media.HuaweiMedia
import android.Manifest
import android.annotation.SuppressLint
import android.app.KeyguardManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.pm.PackageManager
import android.provider.Settings
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import io.github.librebuds.MainActivity
import io.github.librebuds.LibreBudsApp
import io.github.librebuds.state.BudsState
import io.github.librebuds.service.ConnectionNotificationSettings
import io.github.librebuds.state.LinkState
import io.github.librebuds.ui.model.toUiBatteries
import io.github.librebuds.R
import io.github.librebuds.overlay.ConnectionIslandSlot
import io.github.librebuds.protocol.command.BatteryState
import io.github.librebuds.state.AppPreferences
import io.github.librebuds.state.batterySummary
import io.github.librebuds.ui.model.Battery
import io.github.librebuds.ui.model.BatteryComponent
import io.github.librebuds.ui.model.BatteryStatus

/** How the case-open overlay looks: the LibrePods island at the top, or the card with artwork at the bottom. */
enum class PopupStyle { ISLAND, CARD }

/** How a case-open popup reaches the user. */
sealed interface PopupAction {
    /** The island at the top of the screen ([PopupStyle.ISLAND]). */
    data object Island : PopupAction
    /** The card with artwork at the bottom of the screen ([PopupStyle.CARD]). */
    data object Card : PopupAction
    data object Notification : PopupAction
    data object Nothing : PopupAction
}

/**
 * The overlay in the chosen [style] when allowed, else a notification; nothing when the popup is off
 * or neither is allowed. On a [locked] screen the overlay would not be seen (it stays behind the
 * keyguard), so only the notification is used.
 */
fun popupAction(
    enabled: Boolean,
    style: PopupStyle,
    canDrawOverlays: Boolean,
    notificationsAllowed: Boolean,
    locked: Boolean,
): PopupAction = when {
    !enabled -> PopupAction.Nothing
    canDrawOverlays && !locked -> if (style == PopupStyle.ISLAND) PopupAction.Island else PopupAction.Card
    notificationsAllowed -> PopupAction.Notification
    else -> PopupAction.Nothing
}

/** A case-open popup on screen, whichever [PopupStyle] draws it. */
interface CasePopup {
    /** False as soon as it starts closing. */
    val isOpen: Boolean

    /** The profile of the earbuds it shows, once opened. */
    val profileId: String?

    fun close()
}

/**
 * Whether [popup] keeps the connection island for [profileId] away: only one overlay is on screen at a
 * time, and an open popup for these earbuds already reports the connection. The style does not matter.
 */
fun popupBlocksIsland(popup: CasePopup?, profileId: String): Boolean =
    popup != null && popup.isOpen && popup.profileId == profileId

/**
 * Whether a case-open popup for [profileId] was shown [shownAt] (null: never) recently enough that
 * the connection island would only repeat it: opening the case raises the popup, and the earbuds
 * usually connect a few seconds later.
 */
fun popupRecentlyShown(shownAt: Pair<String, Long>?, profileId: String, now: Long, windowMillis: Long = ISLAND_AFTER_POPUP_MILLIS): Boolean =
    shownAt != null && shownAt.first == profileId && now - shownAt.second in 0 until windowMillis

const val ISLAND_AFTER_POPUP_MILLIS = 60_000L

/**
 * Whether the connection island has to go once the popup is up: only an overlay popup (either
 * style) that was actually [shown] would overlap it. A notification, no popup, or an overlay that
 * could not be added (the notification fallback) leaves it alone.
 */
fun popupClosesIsland(islandOpen: Boolean, action: PopupAction, shown: Boolean): Boolean =
    islandOpen && shown && (action == PopupAction.Island || action == PopupAction.Card)

/** How [PopupPresenter.show] delivered a popup, for the log. */
fun deliveryDescription(action: PopupAction, shown: Boolean, notified: Boolean): String = when {
    action == PopupAction.Nothing -> "not delivered (popup off, or no overlay or notification permission)"
    shown -> "overlay ${if (action == PopupAction.Island) "island" else "card"}"
    notified && action == PopupAction.Notification -> "notification (locked screen or no overlay permission)"
    notified -> "notification (overlay could not be added)"
    else -> "not delivered (overlay failed, notifications not allowed)"
}

/** How long a case-open popup stays on screen without interaction, in either style. */
const val POPUP_AUTO_CLOSE_MILLIS = 12_000L

/** The island closes after the same delay as the LibrePods island. */
const val ISLAND_AUTO_CLOSE_MILLIS = 4_500L

/** Shows the case-open popup, or its notification fallback. Main thread only. */
object PopupPresenter {
    private const val TAG = "PopupPresenter"
    private const val CHANNEL_ID = "popup"
    private const val NOTIFICATION_ID = 2
    private const val NOTIFICATION_TIMEOUT_MILLIS = 60_000L

    // Both popups keep only the application context, so holding one here leaks no activity.
    @SuppressLint("StaticFieldLeak")
    private var current: CasePopup? = null

    // Profile and time of the last overlay popup actually shown, for [isShowing].
    private var lastShown: Pair<String, Long>? = null
    private var lastFallback: Pair<String, Long>? = null

    private fun event(context: Context, message: String) {
        Log.i(TAG, message)
        LibreBudsApp.from(context).eventLog.record(TAG, message)
    }

    /** Real connection is a fallback for models/phones which miss the lid beacon. */
    fun onConnected(context: Context, state: BudsState, previous: LinkState?): Boolean {
        val preferences = AppPreferences(context)
        if (!preferences.popupEnabled ||
            !connectionCardFallback(previous, state.link, isShowing(state.profileId))) return false
        val profile = LibreBudsApp.from(context).profile(state.profileId)
        val model = PopupModel(state.name ?: profile.name, profile.art, state.battery.toUiBatteries(), true, profile.id,HuaweiMedia.color(context,profile.id,state.address))
        val delivered = show(context, model, artFor(profile.id, profile.art), source = "connection")
        if (delivered) lastFallback = profile.id to System.currentTimeMillis()
        return delivered
    }

    /** Preview the real window, not a screenshot or an in-app imitation. */
    fun preview(context: Context): Boolean {
        val app = LibreBudsApp.from(context)
        val state = app.controller.state.value
        val profile = app.profile(state.profileId)
        val model = if (state.isConnected) PopupModel(state.name ?: profile.name, profile.art,
            state.battery.toUiBatteries(), true, profile.id,HuaweiMedia.color(context,profile.id,state.address)) else demoPopupModel(app.registry) ?: return false
        return show(context, model, artFor(model.profileId, model.art), source = "preview")
    }

    /** Shows the popup in the style chosen in Settings; [art] is only used by the card. */
    fun show(context: Context, model: PopupModel, art: PopupArt, source: String = "beacon"): Boolean {
        val preferences = AppPreferences(context)
        val locked = context.getSystemService(KeyguardManager::class.java)?.isKeyguardLocked == true
        if (preferences.hidePopupOnLockScreen && locked) {
            event(context, "popup suppressed: locked ($source)")
            return false
        }
        if (source != "preview" && preferences.hidePopupInLandscape &&
            context.resources.configuration.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE) {
            event(context, "popup suppressed: landscape ($source)")
            return false
        }
        if (source != "preview" && popupBlocksIsland(current, model.profileId)) {
            cancelFallbackNotification(context)
            event(context, "popup already visible; keeping the same card ($source)")
            return true
        }
        if (source == "beacon" && popupRecentlyShown(lastFallback, model.profileId, System.currentTimeMillis(), 20_000L)) {
            event(context, "popup suppressed: recent connection fallback")
            return true
        }
        val action = popupAction(
            enabled = source == "preview" || preferences.popupEnabled,
            style = PopupStyle.CARD,
            canDrawOverlays = Settings.canDrawOverlays(context),
            notificationsAllowed = notificationsAllowed(context),
            locked = locked,
        )
        val shown = try {
            when (action) {
                PopupAction.Island, PopupAction.Card -> showCard(context, model, art)
                PopupAction.Notification, PopupAction.Nothing -> false
            }
        } catch (e: RuntimeException) {
            event(context, "popup overlay construction failed: ${e.javaClass.simpleName}")
            false
        }
        if (shown && source != "preview") lastShown = model.profileId to System.currentTimeMillis()
        // Closed at once in the same main-thread turn the popup was added, so no frame shows both.
        if (popupClosesIsland(ConnectionIslandSlot.isOpen(), action, shown)) ConnectionIslandSlot.close()
        val overlayFailed = !shown && (action == PopupAction.Island || action == PopupAction.Card)
        val wantsNotification = action == PopupAction.Notification || overlayFailed && notificationsAllowed(context)
        val connectionPosted = wantsNotification && ConnectionNotificationSettings.isPosted(context)
        if (shown || connectionPosted) cancelFallbackNotification(context)
        val notified = shouldPostPopupFallback(source == "preview", wantsNotification, connectionPosted) && notify(context, model)
        if (connectionPosted) {
            event(context, "popup fallback suppressed: connection notification already posted ($source)")
        } else {
            event(context, "popup for ${model.profileId} ($source): ${deliveryDescription(action, shown, notified)}")
        }
        // Preview must report actual overlay success, not a notification or suppressed fallback.
        return shown || notified
    }

    /**
     * Whether a case-open popup for [profileId] is on screen or was shown in the last minute; the
     * connection island then stays away, so opening the case does not raise two islands.
     */
    fun isShowing(profileId: String): Boolean =
        popupBlocksIsland(current, profileId) || popupRecentlyShown(lastShown, profileId, System.currentTimeMillis())

    /** Closes the popup and its notification fallback, for example when the user turned the popup off. */
    fun dismiss(context: Context) {
        current?.close()
        current = null
        cancelFallbackNotification(context)
    }

    /** Remove the obsolete battery-only notification without closing a visible card. */
    fun cancelFallbackNotification(context: Context) {
        context.getSystemService(NotificationManager::class.java)?.cancel(NOTIFICATION_ID)
    }

    /** Replaces any popup still on screen (another pair of earbuds, say) with the card. */
    private fun showCard(context: Context, model: PopupModel, art: PopupArt): Boolean {
        current?.close()
        lateinit var created: PopupWindow
        created = PopupWindow(context) { if (current === created) current = null }
        current = created
        return created.open(model, art)
    }

    private fun notificationsAllowed(context: Context): Boolean =
        context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED &&
            NotificationManagerCompat.from(context).areNotificationsEnabled()

    private fun notify(context: Context, model: PopupModel): Boolean {
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, context.getString(R.string.notification_channel_popup), NotificationManager.IMPORTANCE_DEFAULT)
        )
        if (manager.getNotificationChannel(CHANNEL_ID)?.importance == NotificationManager.IMPORTANCE_NONE) return false
        val open = PendingIntent.getActivity(
            context, 0,
            MainActivity.openIntent(context),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_buds)
            .setColor(ContextCompat.getColor(context, R.color.notification_accent))
            .setLargeIcon(HuaweiMedia.peek(model.profileId,model.subModelId))
            .setContentTitle(model.title)
            .setContentText(batterySummary(model.batteries.toBatteryState()))
            .setContentIntent(open)
            .setAutoCancel(true)
            // A repeat for the same earbuds updates the notification quietly instead of alerting again.
            .setOnlyAlertOnce(true)
            .setTimeoutAfter(NOTIFICATION_TIMEOUT_MILLIS)
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .build()
        return try {
            manager.notify(NOTIFICATION_ID, notification)
            true
        } catch (e: SecurityException) {
            Log.w(TAG, "Notification permission revoked", e)
            false
        }
    }

    private fun List<Battery>.toBatteryState(): BatteryState {
        fun of(component: Int) = find { it.component == component && it.status != BatteryStatus.DISCONNECTED }
        val left = of(BatteryComponent.LEFT)
        val right = of(BatteryComponent.RIGHT)
        val case = of(BatteryComponent.CASE)
        return BatteryState(
            overall = null,
            left = left?.level,
            right = right?.level,
            case = case?.level,
            leftCharging = left?.let { it.status == BatteryStatus.CHARGING },
            rightCharging = right?.let { it.status == BatteryStatus.CHARGING },
            caseCharging = case?.let { it.status == BatteryStatus.CHARGING },
        )
    }
}

/** Do not raise a card on service restart or takeover; only a new control connection. */
internal fun connectionCardFallback(previous: LinkState?, current: LinkState, alreadyShown: Boolean): Boolean =
    !alreadyShown && current == LinkState.CONNECTED && (previous == LinkState.CONNECTING || previous == LinkState.DISCONNECTED)

/** A preview checks the overlay itself; never create a second notification alongside the service. */
internal fun shouldPostPopupFallback(preview: Boolean, wanted: Boolean, connectionPosted: Boolean): Boolean =
    !preview && wanted && !connectionPosted
