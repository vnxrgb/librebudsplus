// LibreBuds - Copyright (C) 2026 LibreBuds contributors - SPDX-License-Identifier: GPL-3.0-or-later
package io.github.librebuds.ui.screens

import io.github.librebuds.ui.components.OfficialArtwork
import io.github.librebuds.media.HuaweiMedia
import android.content.Context
import android.text.format.DateUtils
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Surface
import androidx.compose.foundation.layout.Row
import androidx.compose.ui.Alignment
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.remember
import androidx.compose.material3.FilterChip
import androidx.compose.foundation.horizontalScroll
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.foundation.clickable
import androidx.compose.ui.draw.clip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import io.github.librebuds.R
import io.github.librebuds.state.LinkState
import io.github.librebuds.state.PairHistory
import io.github.librebuds.state.AppPreferences
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import io.github.librebuds.ui.components.SoundProfilesPanel
import io.github.librebuds.ui.DeviceViewModel
import io.github.librebuds.ui.PairRow
import io.github.librebuds.ui.SettingsViewModel
import io.github.librebuds.ui.components.BatteryView
import io.github.librebuds.ui.components.NoiseControlSettings
import io.github.librebuds.ui.components.QuickActionsPanel
import io.github.librebuds.ui.components.EliteNavigation
import io.github.librebuds.ui.components.ProductArt
import androidx.compose.foundation.Image
import androidx.compose.ui.res.painterResource
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.runtime.key
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.foundation.BorderStroke
import io.github.librebuds.ui.components.StyledButton
import io.github.librebuds.ui.components.StyledIconButton
import io.github.librebuds.ui.components.StyledScaffold
import io.github.librebuds.ui.messageRes
import io.github.librebuds.ui.model.offeredModes
import io.github.librebuds.ui.model.toUiBatteries
import io.github.librebuds.ui.theme.DesignSystem
import io.github.librebuds.ui.theme.LocalDesignSystem

/** Padding that keeps screen content clear of the Apple-style floating header and the system bars. */
@Composable
internal fun screenContentPadding(): PaddingValues {
    val apple = LocalDesignSystem.current == DesignSystem.Apple
    val top = if (apple) WindowInsets.statusBars.asPaddingValues().calculateTopPadding() + 84.dp else 8.dp
    val bottom = (if (apple) WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() else 0.dp) + 12.dp
    return PaddingValues(start = 16.dp, end = 16.dp, top = top, bottom = bottom)
}

/** What the device screen says about the link above the values, if anything. */
enum class LinkNotice { NONE, CONNECTING, PHONE_ONLY, NOT_CONNECTED, TAKEN_OVER }

/**
 * The notice for a pair: [current] is whether the controller holds this pair, [phoneConnected] its
 * real Bluetooth state toward the phone (ACL, A2DP or headset), [link] the controller's link. A pair
 * the phone has but the controller does not (yet) gets [LinkNotice.PHONE_ONLY], never "Not connected".
 */
fun linkNotice(current: Boolean, phoneConnected: Boolean, link: LinkState): LinkNotice {
    if (!current) return if (phoneConnected) LinkNotice.PHONE_ONLY else LinkNotice.NOT_CONNECTED
    return when (link) {
        LinkState.CONNECTED -> LinkNotice.NONE
        LinkState.CONNECTING -> LinkNotice.CONNECTING
        LinkState.TAKEN_OVER -> LinkNotice.TAKEN_OVER
        LinkState.DISCONNECTED -> if (phoneConnected) LinkNotice.PHONE_ONLY else LinkNotice.NOT_CONNECTED
    }
}

/**
 * One pair of earbuds, [pair], opened from the list. The back button (labelled [backLabel], the
 * list's title) and the system Back return to the list. [onShown] runs once per pair shown and again
 * when the phone connects it, so the service may switch the controller to it when it is connected to
 * the phone. The controller holds one pair at a time: for a pair it does not hold, this screen only
 * shows its connection state toward the phone.
 */
@Composable
fun DeviceScreen(
    viewModel: DeviceViewModel,
    settingsViewModel: SettingsViewModel,
    showOffMode: Boolean,
    pair: PairRow,
    backLabel: String,
    onShown: () -> Unit,
    onNavigateBack: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenMultipoint: () -> Unit
) {
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    val ui by viewModel.ui.collectAsStateWithLifecycle()
    val settings by settingsViewModel.ui.collectAsStateWithLifecycle()
    val batteries = ui.state.battery.toUiBatteries()
    var selectedPage by rememberSaveable(pair.address) { mutableIntStateOf(0) }
    val address = pair.address
    // Again once the phone has the pair: picked while still in its case, it then becomes the service's choice.
    LaunchedEffect(address, pair.connected) { onShown(); HuaweiMedia.request(context,pair.profileId,HuaweiMedia.color(context,pair.profileId,address)) }
    val current = address.equals(ui.state.address, ignoreCase = true)
    val mediaRevision by HuaweiMedia.revisions.collectAsState()
    val mediaColor = remember(address,pair.profileId,mediaRevision) { HuaweiMedia.color(context,pair.profileId,address) }
    val notice = linkNotice(current, pair.connected, ui.state.link)

    StyledScaffold(
        title = pair.label,
        showBackButton = true,
        onNavigateBack = onNavigateBack,
        backLabel = backLabel,
        actionButtons = if (current) emptyList() else listOf { backdrop ->
            StyledIconButton(
                icon = Icons.Filled.Settings,
                backdrop = backdrop,
                onClick = onOpenSettings
            )
        }
    ) {
        Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
        Column(
            modifier = Modifier
                .weight(1f)
                .widthIn(max = 600.dp)
                .fillMaxWidth()
                .verticalScroll(key(selectedPage) { rememberScrollState() })
                .padding(screenContentPadding()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (notice != LinkNotice.NONE) {
                LinkBanner(
                    notice = notice,
                    // Only the controller's own pair has last known values to date.
                    lastSeenMillis = ui.state.updatedAtMillis?.takeIf { current && batteries.isNotEmpty() },
                    onTakeOver = viewModel::takeOver
                )
            }
            val lastConnection = PairHistory(context).all()[address.uppercase()]
            if (lastConnection != null && !(current && ui.state.isConnected)) {
                Text(
                    stringResource(R.string.everyday_last_connected, DateUtils.getRelativeTimeSpanString(lastConnection).toString()),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (!current) return@Column
            Crossfade(targetState = selectedPage, label = "device page") { page ->
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            when (page) {
                0 -> {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        shape = RoundedCornerShape(32.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Box(Modifier.size(7.dp).clip(CircleShape).background(
                                    if (ui.state.isConnected) Color(0xFF48BD80) else MaterialTheme.colorScheme.onSurfaceVariant))
                                Text(stringResource(if (ui.state.isConnected) R.string.buds_connected else R.string.not_connected),
                                    style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            if (!ProductArt.useTextOnlyBatteryArt(pair.profileId) || pair.profileId in HuaweiMedia.models) {
                                Box(Modifier.fillMaxWidth().height(122.dp)
                                    .clip(RoundedCornerShape(26.dp))
                                    .background(Brush.radialGradient(listOf(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f), Color.Transparent))),
                                    contentAlignment = Alignment.Center) {
                                    OfficialArtwork(pair.profileId, address, if (context.resources.configuration.smallestScreenWidthDp >= 600) "tablet.png" else "product.png", ProductArt.hero(pair.art, pair.profileId).takeUnless { ProductArt.useTextOnlyBatteryArt(pair.profileId) }, Modifier.size(150.dp))
                                }
                            }
                            if (batteries.isNotEmpty()) BatteryView(batteries, pair.art, pair.profileId, address)
                            val profile = pair.profileId
                            if (profile != null && profile in HuaweiMedia.models) {
                                val choices = remember(profile,mediaRevision) { HuaweiMedia.colors(context,profile) }
                                if (choices.isNotEmpty()) {
                                    Text(stringResource(R.string.huawei_color),style = MaterialTheme.typography.labelSmall,color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        FilterChip(selected = !HuaweiMedia.manual(context,profile,address),onClick = { HuaweiMedia.chooseColor(context,profile,address,null) },label = { Text(stringResource(R.string.huawei_color_auto)) })
                                        choices.forEach { id ->
                                            val label = if(profile=="freebuds-6i") when(id) { 1 -> stringResource(R.string.huawei_color_white); 2 -> stringResource(R.string.huawei_color_black); 7 -> stringResource(R.string.huawei_color_purple); else -> "%02X".format(id) } else "%02X".format(id)
                                            FilterChip(selected = HuaweiMedia.manual(context,profile,address) && mediaColor==id,onClick = { HuaweiMedia.chooseColor(context,profile,address,id) },label = { Text(label) })
                                        }
                                    }
                                }
                            }
                        }
                    }
                    if (ui.state.isConnected && "anc" in ui.state.capabilities) {
                        Surface(
                            shape = RoundedCornerShape(30.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(Modifier.padding(12.dp)) {
                                NoiseControlSettings(
                                    selected = ui.selectedNoiseMode,
                                    modes = offeredModes(ui.listedModes, showOffMode),
                                    onSelected = { mode ->
                                        if (AppPreferences(context).noiseHaptics) haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                        viewModel.selectNoiseMode(mode)
                                    }
                                )
                            }
                        }
                        ui.cancellationLevel?.let { picker ->
                            CancellationLevelList(picker, onSelect = viewModel::selectCancellationLevel)
                        }
                    }
                    if (ui.state.isConnected) {
                        SoundProfilesPanel(ui.state, settings.model, ui.listedModes)
                        QuickActionsPanel(settings.model, onChange = settingsViewModel::apply, onOpenMultipoint = onOpenMultipoint)
                    }
                    ui.error?.let { error ->
                        Text(
                            text = stringResource(error.messageRes()),
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
                1, 2 -> {
                    if (ui.state.isConnected) {
                        DeviceSettingsSections(
                            settings, audioOnly = page == 1, productShape = pair.art, profileId = pair.profileId, address = address, onChange = settingsViewModel::apply,
                            onOpenMultipoint = onOpenMultipoint, onRing = settingsViewModel::ring
                        )
                        settings.error?.let { error ->
                            Text(
                                text = stringResource(error.messageRes()),
                                color = MaterialTheme.colorScheme.error,
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    } else {
                        Text(
                            text = stringResource(R.string.multipoint_not_connected),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                }
                else -> Unit
            }
            }
            }
        }
        if (current) EliteNavigation(selectedPage, { selectedPage = it }, onOpenSettings)
        }
    }
}

/**
 * Shown while the controller has no live link to this pair. [lastSeenMillis] marks the last known
 * values below it as such; the take-over button shows only while another device holds the earbuds.
 */
@Composable
private fun LinkBanner(notice: LinkNotice, lastSeenMillis: Long?, onTakeOver: () -> Unit) {
    val context = LocalContext.current
    val calm = notice == LinkNotice.CONNECTING || notice == LinkNotice.PHONE_ONLY
    val container = if (calm) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.errorContainer
    val onContainer = if (calm) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onErrorContainer
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(container, RoundedCornerShape(16.dp))
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(
            text = stringResource(
                when (notice) {
                    LinkNotice.TAKEN_OVER -> R.string.controlled_by_other
                    LinkNotice.CONNECTING -> R.string.connecting
                    LinkNotice.PHONE_ONLY -> R.string.phone_connected_waiting
                    LinkNotice.NOT_CONNECTED, LinkNotice.NONE -> R.string.not_connected_take_out
                }
            ),
            color = onContainer,
            style = MaterialTheme.typography.bodyMedium
        )
        lastSeenMillis?.let { millis ->
            Text(
                text = stringResource(R.string.last_seen_line, formatUpdatedAt(context, millis)),
                color = onContainer,
                style = MaterialTheme.typography.bodySmall
            )
        }
        if (notice == LinkNotice.TAKEN_OVER) {
            StyledButton(
                onClick = onTakeOver,
                backdrop = rememberLayerBackdrop(),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp)
            ) {
                Text(text = stringResource(R.string.take_over), style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

/** Localized short time, with the date added when it was not today. */
internal fun formatUpdatedAt(context: Context, millis: Long): String {
    val dateFlags = if (DateUtils.isToday(millis)) 0 else DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_ABBREV_MONTH
    return DateUtils.formatDateTime(context, millis, DateUtils.FORMAT_SHOW_TIME or dateFlags)
}
