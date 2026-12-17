// LibreBuds - Copyright (C) 2026 LibreBuds contributors - SPDX-License-Identifier: GPL-3.0-or-later
package io.github.librebuds.ui.screens

import io.github.librebuds.ui.components.OfficialArtwork
import io.github.librebuds.ui.components.OfficialAudioSamples
import io.github.librebuds.media.HuaweiMedia
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Icon
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import io.github.librebuds.ui.components.EqualizerCurve
import io.github.librebuds.protocol.command.Equalizer
import androidx.compose.foundation.Image
import androidx.compose.ui.res.painterResource
import androidx.compose.foundation.layout.size
import io.github.librebuds.ui.components.ProductArt
import androidx.compose.material3.Surface
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Alignment
import androidx.compose.foundation.layout.height
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import io.github.librebuds.R
import io.github.librebuds.protocol.command.Feature
import io.github.librebuds.protocol.command.Gesture
import io.github.librebuds.protocol.command.Side
import io.github.librebuds.state.SettingChange
import io.github.librebuds.ui.SettingsUi
import io.github.librebuds.ui.components.StyledBottomSheet
import io.github.librebuds.ui.components.StyledList
import io.github.librebuds.ui.components.StyledListItem
import io.github.librebuds.ui.components.StyledListScope
import io.github.librebuds.ui.components.StyledToggle
import io.github.librebuds.ui.model.GestureControl
import io.github.librebuds.ui.model.OptionGroup
import io.github.librebuds.ui.model.Picker
import io.github.librebuds.ui.model.SettingsModel
import io.github.librebuds.ui.model.keyOf
import io.github.librebuds.ui.model.labelOf
import io.github.librebuds.ui.model.optionLabelRes

/**
 * An open picker sheet: its title, choices and what choosing one sends. [live] finds the same
 * picker in a newer model, so the open sheet's check follows the earbuds (null: the row is gone).
 */
internal class PickerRequest(
    val title: String,
    val picker: Picker,
    val onSelect: (Int) -> Unit,
    val live: (SettingsModel) -> Picker? = { picker },
)

/**
 * The per-model settings below noise control, generated from the profile and the device's values
 * (see [io.github.librebuds.ui.model.settingsModel]). A section is marked experimental when any
 * capability it shows has no verified date in the profile.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DeviceSettingsSections(
    ui: SettingsUi,
    onChange: (SettingChange) -> Unit,
    onOpenMultipoint: () -> Unit,
    onRing: (Side, Boolean) -> Unit = { _, _ -> },
    audioOnly: Boolean = true,
    productShape: String = "generic",
    profileId: String? = null,
    address: String? = null,
) {
    val model = ui.model
    var request by remember { mutableStateOf<PickerRequest?>(null) }
    val open: (PickerRequest) -> Unit = { request = it }
    // Keep hardware verification metadata in the model, not repeated in every settings card.
    fun note(vararg capabilities: String): String? = null

    if (audioOnly) {
            NoiseExtrasSection(model, note("anc", "singleBudAnc"), open, onChange)
            AdaptiveAudioSection(model, note("adaptiveVolume", "aiConversation"), onChange)
    model.equalizer?.let { picker ->
        val custom = model.customEqualizer
        Surface(shape = RoundedCornerShape(30.dp), color = MaterialTheme.colorScheme.surfaceContainerLow, modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Icon(painterResource(R.drawable.elite_audio), null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(25.dp))
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(R.string.section_equalizer), style = MaterialTheme.typography.titleMedium)
                        Text(picker.current?.let { optionLabel(picker, it) } ?: stringResource(R.string.not_reported), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                val active = custom?.presets?.firstOrNull { it.id == picker.current }
                if (active != null) {
                    EqualizerCurve(active.gains, Equalizer.MIN_GAIN, Equalizer.MAX_GAIN)
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    picker.options.forEach { option ->
                        FilterChip(selected = picker.current == option.code,
                            shape = RoundedCornerShape(50),
                            onClick = { onChange(SettingChange.EqualizerPreset(option.code)) },
                            label = { Text(optionLabel(picker, option.code)) })
                    }
                }
                custom?.let { CustomEqualizerCard(it, picker.current, onChange) }
            }
        }
    }
    if (model.hasSound) {
        // The sound controls come from different capabilities, so each one carries its own note.
        val experimentalShort = stringResource(R.string.experimental_short)
        val withExperimental = stringResource(R.string.with_experimental)
        fun described(capability: String, value: String?): String? = when {
            capability !in model.experimental -> value
            value == null -> experimentalShort
            else -> withExperimental.format(value)
        }
        if (model.lowLatency != null || model.language != null || model.hdCall != null || model.pickupMode != null) {
            StyledList(title = stringResource(R.string.section_sound)) {
                model.lowLatency?.let { enabled ->
                    StyledToggle(
                        label = stringResource(if (model.dynamicLatency) R.string.dynamic_latency else R.string.low_latency),
                        description = described("lowLatency", null),
                        checked = enabled,
                        onCheckedChange = { onChange(SettingChange.LowLatencyChange(it)) }
                    )
                }
                model.hdCall?.let { enabled ->
                    StyledToggle(
                        label = stringResource(R.string.hd_call),
                        description = described("hdCall", null),
                        checked = enabled,
                        onCheckedChange = { onChange(SettingChange.HdCallChange(it)) }
                    )
                }
                model.pickupMode?.let { picker ->
                    PickerRow(stringResource(R.string.pickup_mode), picker, open, live = { it.pickupMode }, describe = { described("pickupMode", it) }) {
                        onChange(SettingChange.PickupModeChange(it))
                    }
                }
                // Read-only: language writes are out of scope.
                model.language?.takeIf { it.current != null }?.let { language ->
                    StyledListItem(
                        name = stringResource(R.string.voice_language),
                        description = described("language", language.current ?: stringResource(R.string.not_reported))
                    )
                }
            }
        }
        // Its own group so the note about switching sits right under it.
        model.soundQuality?.let { picker ->
            StyledList(title = stringResource(R.string.section_sound).takeIf { model.lowLatency == null && model.language == null && model.hdCall == null && model.pickupMode == null }) {
                PickerRow(stringResource(R.string.audio_priority), picker, open, live = { it.soundQuality }, describe = { described("soundQuality", it) }) {
                    onChange(SettingChange.SoundQualityChange(it))
                }
            }
            // Below the row in both design systems (a list description sits above the items in Material).
            Text(
                text = stringResource(R.string.sound_quality_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f),
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
            )
        }
    }
    } else {
    if (model.gestures.isNotEmpty()) {
        Text(stringResource(R.string.section_gestures), style = MaterialTheme.typography.titleMedium)
        var side by remember { mutableStateOf(0) }
        if (model.gestures.any { it.right != null }) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            listOf(R.string.left, R.string.right).forEachIndexed { index, label ->
                Surface(shape = RoundedCornerShape(26.dp), color = if (side == index) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.weight(1f).clickable { side = index }) {
                    Column(Modifier.padding(10.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        OfficialArtwork(profileId,address,if (index == 0) "left.png" else "right.png",ProductArt.bud(index == 0, productShape, profileId).takeUnless { ProductArt.useTextOnlyBatteryArt(profileId) },Modifier.size(78.dp))
                        Text(stringResource(label), color = if (side == index) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface)
                    }
                }
            }
        }
        StyledList {
            model.gestures.filter { it.right != null }.forEach { control ->
                val selectedSide = side
                val picker = if (selectedSide == 0) control.left else control.right
                picker?.let {
                    PickerRow(stringResource(control.gesture.nameRes()), it, open,
                        live = { m -> m.gesture(control.subKey)?.let { c -> if (selectedSide == 0) c.left else c.right } }) { value ->
                        onChange(SettingChange.GestureChange(control.gesture, left = value.takeIf { selectedSide == 0 }, right = value.takeIf { selectedSide == 1 }, inCall = null))
                    }
                }
            }
        }
        }
        if (model.gestures.any { it.right == null || it.inCall != null }) StyledList(title = stringResource(R.string.elite_shared_gestures)) {
            model.gestures.forEach { control ->
                if (control.right == null) GestureRows(control, onChange, open)
                else control.inCall?.let { picker ->
                    PickerRow(stringResource(R.string.gesture_side, stringResource(control.gesture.nameRes()), stringResource(R.string.in_call)), picker, open,
                        live = { m -> m.gesture(control.subKey)?.inCall }) { onChange(SettingChange.GestureChange(control.gesture, left = null, right = null, inCall = it)) }
                }
            }
        }
    }
    if (model.gestures.isNotEmpty() && profileId in HuaweiMedia.models) {
        var guide by remember { mutableStateOf<Gesture?>(null) }
        OutlinedButton(onClick = { guide = model.gestures.first().gesture }) { Text(stringResource(R.string.huawei_gesture_guide)) }
        if (guide != null) {
            StyledBottomSheet(visible = true,onDismiss = { guide = null },backdrop = rememberLayerBackdrop()) { _, _ ->
                Column(Modifier.padding(16.dp).windowInsetsPadding(WindowInsets.navigationBars),verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        model.gestures.map { it.gesture }.distinct().forEach { g -> FilterChip(selected = guide == g,onClick = { guide = g },label = { Text(stringResource(g.nameRes())) }) }
                    }
                    val asset = when(guide) { Gesture.DOUBLE_TAP -> "double.png"; Gesture.TRIPLE_TAP -> "triple.png"; Gesture.LONG_PRESS,Gesture.NOISE_CYCLE -> "hold.png"; Gesture.SWIPE -> "swipe.png"; else -> "left.png" }
                    OfficialArtwork(profileId,address,asset,ProductArt.hero(productShape,profileId),Modifier.fillMaxWidth().height(180.dp))
                    OfficialAudioSamples(profileId,address)
                }
            }
        }
    }
    PinchSection(model, note("pinch"), open, onChange)
    HeadControlSection(model, note("headControl"), open, onChange)
    val wearExtras = model.earTip != null || Feature.DROP_DETECTION in model.switches || model.restReminder != null
    if (model.wear != null || wearExtras) {
        StyledList(title = stringResource(R.string.section_wear), description = note("wear", "earTip", "dropDetection", "restReminder")) {
            model.wear?.let { wear ->
                StyledToggle(
                    label = stringResource(R.string.wear_detection),
                    checked = wear,
                    onCheckedChange = { onChange(SettingChange.Wear(it)) }
                )
            }
            WearExtraRows(model, open, onChange)
        }
    }
    if (model.earTip != null && profileId in HuaweiMedia.models) {
        Row(Modifier.fillMaxWidth(),horizontalArrangement = Arrangement.Center) {
            OfficialArtwork(profileId,address,"fit_left.png",null,Modifier.size(80.dp))
            OfficialArtwork(profileId,address,"fit_right.png",null,Modifier.size(80.dp))
        }
    }
    model.findEarbuds?.let { ringing -> FindEarbudsSection(ringing, note("findEarbuds"), onRing, profileId,address) }
    model.multipointEnabled?.let { enabled ->
        StyledList(title = stringResource(R.string.section_multipoint), description = note("multipoint")) {
            StyledListItem(
                name = stringResource(R.string.multipoint),
                description = stringResource(if (enabled) R.string.on else R.string.off),
                onClick = onOpenMultipoint
            )
        }
    }

    }

    // Rebuilt from the live model on every recomposition, like [CancellationLevelList]'s sheet.
    val shown = request?.let { open -> open.live(model)?.let { PickerRequest(open.title, it, open.onSelect) } }
    PickerSheet(shown) { request = null }
}

/**
 * The noise cancellation level row shown under the noise-control modes, with its own picker
 * sheet. [picker] comes from [io.github.librebuds.ui.model.cancellationLevelPicker].
 */
@Composable
fun CancellationLevelList(picker: Picker, onSelect: (Int) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val title = stringResource(R.string.cancellation_level)
    StyledList {
        PickerRow(title, picker, { open = true }, onSelect = onSelect)
    }
    // Built from the live picker on every recomposition, so the check follows the earbuds' level
    // (a request captured when the row was tapped would keep showing the old one).
    PickerSheet(if (open) PickerRequest(title, picker, onSelect) else null) { open = false }
}

@Composable
private fun StyledListScope.GestureRows(
    control: GestureControl,
    onChange: (SettingChange) -> Unit,
    open: (PickerRequest) -> Unit,
) {
    val name = stringResource(control.gesture.nameRes())
    val g = control.gesture
    val sided = control.right != null
    control.left?.let { picker ->
        val title = if (sided) stringResource(R.string.gesture_side, name, stringResource(R.string.left)) else name
        PickerRow(title, picker, open, live = { m -> m.gesture(control.subKey)?.left }) { onChange(SettingChange.GestureChange(g, left = it, right = null, inCall = null)) }
    }
    control.right?.let { picker ->
        val title = stringResource(R.string.gesture_side, name, stringResource(R.string.right))
        PickerRow(title, picker, open, live = { m -> m.gesture(control.subKey)?.right }) { onChange(SettingChange.GestureChange(g, left = null, right = it, inCall = null)) }
    }
    control.inCall?.let { picker ->
        val title = stringResource(R.string.gesture_side, name, stringResource(R.string.in_call))
        PickerRow(title, picker, open, live = { m -> m.gesture(control.subKey)?.inCall }) { onChange(SettingChange.GestureChange(g, left = null, right = null, inCall = it)) }
    }
}

@Composable
internal fun StyledListScope.PickerRow(
    title: String,
    picker: Picker,
    open: (PickerRequest) -> Unit,
    live: (SettingsModel) -> Picker? = { picker },
    describe: (String?) -> String? = { it },
    onSelect: (Int) -> Unit,
) {
    StyledListItem(
        name = title,
        description = describe(picker.current?.let { optionLabel(picker, it) }),
        onClick = { open(PickerRequest(title, picker, onSelect, live)) }
    )
}

/** Bottom sheet listing a picker's options with the current one checked. */
@Composable
private fun PickerSheet(request: PickerRequest?, onDismiss: () -> Unit) {
    StyledBottomSheet(visible = request != null, onDismiss = onDismiss, backdrop = rememberLayerBackdrop()) { _, _ ->
        val current = request ?: return@StyledBottomSheet
        Column(modifier = Modifier.windowInsetsPadding(WindowInsets.navigationBars).padding(bottom = 16.dp)) {
            Text(
                text = current.title,
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(start = 16.dp, bottom = 12.dp)
            )
            StyledList {
                current.picker.options.forEach { option ->
                    StyledListItem(
                        name = optionLabel(current.picker, option.code),
                        selected = option.code == current.picker.current,
                        onClick = {
                            current.onSelect(option.code)
                            onDismiss()
                        }
                    )
                }
            }
        }
    }
}

/**
 * The localized name of [code]'s semantic key, or "Option <code>" ("Level <code>" for a
 * cancellation level) when the profile or this app does not name it.
 */
@Composable
internal fun optionLabel(picker: Picker, code: Int): String =
    picker.labelOf(code)
        ?: optionLabelRes(picker.group, picker.keyOf(code))?.let { stringResource(it) }
        ?: stringResource(if (picker.group == OptionGroup.CANCELLATION_LEVEL) R.string.level_code else if (picker.group == OptionGroup.EQUALIZER) R.string.elite_unknown_preset else R.string.option_code, code)

private fun SettingsModel.gesture(subKey: String): GestureControl? = gestures.firstOrNull { it.subKey == subKey }

@StringRes
private fun Gesture.nameRes(): Int = when (this) {
    Gesture.DOUBLE_TAP -> R.string.gesture_double_tap
    Gesture.TRIPLE_TAP -> R.string.gesture_triple_tap
    Gesture.LONG_PRESS -> R.string.gesture_long_press
    Gesture.NOISE_CYCLE -> R.string.gesture_noise_cycle
    Gesture.SWIPE -> R.string.gesture_swipe
}
