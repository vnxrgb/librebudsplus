// LibreBuds - Copyright (C) 2026 LibreBuds contributors - SPDX-License-Identifier: GPL-3.0-or-later
package io.github.librebuds.ui.components

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.material3.Surface
import androidx.compose.ui.Alignment
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.librebuds.LibreBudsApp
import io.github.librebuds.R
import io.github.librebuds.state.BudsState
import io.github.librebuds.state.SettingChange
import io.github.librebuds.ui.model.NoiseControlMode
import io.github.librebuds.ui.model.SettingsModel
import io.github.librebuds.ui.model.listedModes
import io.github.librebuds.ui.model.settingsModel
import io.github.librebuds.ui.model.cancellationLevelPicker
import io.github.librebuds.ui.model.matchesNoiseTarget
import kotlinx.coroutines.launch

internal data class SoundPreset(val mode: NoiseControlMode?, val latency: Boolean?, val eq: Int? = null, val level: Int? = null) {
    fun encode(): String = listOf(mode?.name ?: "-", latency?.toString() ?: "-", eq?.toString() ?: "-", level?.toString() ?: "-").joinToString("|")
    companion object {
        fun decode(value: String?): SoundPreset? {
            val p = value?.split('|') ?: return null
            if (p.size != 4) return null
            return SoundPreset(NoiseControlMode.entries.firstOrNull { it.name == p[0] }, p[1].toBooleanStrictOrNull(), p[2].toIntOrNull(), p[3].toIntOrNull())
        }
    }
}

private enum class Slot(val label: Int, val defaults: SoundPreset) {
    MUSIC(R.string.everyday_music, SoundPreset(NoiseControlMode.NOISE_CANCELLATION, false)),
    GAMING(R.string.everyday_gaming, SoundPreset(NoiseControlMode.NOISE_CANCELLATION, true)),
    TRAVEL(R.string.everyday_travel, SoundPreset(NoiseControlMode.NOISE_CANCELLATION, false)),
    WORK(R.string.everyday_work, SoundPreset(NoiseControlMode.AWARENESS, false)),
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun SoundProfilesPanel(state: BudsState, model: SettingsModel, modes: List<NoiseControlMode>) {
    if (modes.isEmpty() && model.lowLatency == null && model.equalizer == null) return
    val context = LocalContext.current
    val app = LibreBudsApp.from(context)
    val prefs = remember(context) { context.getSharedPreferences("sound_profiles", Context.MODE_PRIVATE) }
    val profileId = state.profileId
    fun key(slot: Slot) = profileId + ":" + slot.name
    var saved by remember(profileId) { mutableStateOf(Slot.entries.associateWith { SoundPreset.decode(prefs.getString(key(it), null)) }) }
    var edit by remember(profileId) { mutableStateOf<Slot?>(null) }
    var chooseProfile by remember(profileId) { mutableStateOf(false) }
    var running by remember(profileId) { mutableStateOf(false) }
    var lastApplied by remember(profileId) { mutableStateOf<Slot?>(null) }
    var message by remember(profileId) { mutableStateOf<Int?>(null) }
    fun apply(slot: Slot) {
        if (running) return
        val target = state.address
        val preset = saved[slot] ?: slot.defaults
        running = true
        message = null
        app.appScope.launch {
            var failed = false
            var attempted = false
            val repository = app.repository
            fun current() = repository.state.value
            fun valid() = matchesNoiseTarget(current(), target, profileId)
            try {
                if (!valid()) { message = R.string.everyday_profile_failed; return@launch }
                val profile = app.profile(profileId)
                val mode = preset.mode?.takeIf { it in listedModes(profile) }
                if (mode != null) {
                    attempted = true
                    val level = preset.level ?: if (slot == Slot.TRAVEL && saved[slot] == null)
                        cancellationLevelPicker(profile, null)?.options?.lastOrNull { it.key == "ultra" }?.code else null
                    val result = if (mode == NoiseControlMode.NOISE_CANCELLATION && level != null &&
                        cancellationLevelPicker(profile, null)?.options?.any { it.code == level } == true)
                        repository.setAncLevel(level) else repository.setAnc(mode.anc)
                    failed = result.isFailure
                }
                if (valid() && preset.latency != null && settingsModel(profile, current()).lowLatency != null) {
                    attempted = true
                    if (current().settings.lowLatency != preset.latency)
                        failed = repository.apply(SettingChange.LowLatencyChange(preset.latency)).isFailure || failed
                }
                if (valid() && preset.eq != null && settingsModel(profile, current()).equalizer?.options?.any { it.code == preset.eq } == true) {
                    attempted = true
                    if (current().settings.equalizer?.active != preset.eq)
                        failed = repository.apply(SettingChange.EqualizerPreset(preset.eq)).isFailure || failed
                }
                if (valid() && !failed && attempted) lastApplied = slot
                message = if (!valid() || failed || !attempted) R.string.everyday_profile_failed else R.string.everyday_profile_applied
            } finally { running = false }
        }
    }
    val candidates = Slot.entries.filter { slot ->
        val p = saved[slot] ?: slot.defaults
        val requiredLevel = p.level ?: if (slot == Slot.TRAVEL && saved[slot] == null) cancellationLevelPicker(app.profile(profileId), null)?.options?.lastOrNull { it.key == "ultra" }?.code else null
        (p.mode == null || p.mode == NoiseControlMode.of(state.anc)) &&
            (p.latency == null || model.lowLatency == null || p.latency == model.lowLatency) &&
            (p.eq == null || p.eq == model.equalizer?.current) && (requiredLevel == null || requiredLevel == state.anc?.level)
    }
    val selectedSlot = lastApplied?.takeIf { it in candidates } ?: candidates.singleOrNull()
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.everyday_sound_profiles), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            TextButton(onClick = { chooseProfile = true }) { Text(stringResource(R.string.elite_edit_profiles)) }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Slot.entries.forEach { slot ->
                val matches = selectedSlot == slot
                val icon = when(slot) {
                    Slot.MUSIC -> R.drawable.elite_music
                    Slot.GAMING -> R.drawable.elite_gaming
                    Slot.TRAVEL -> R.drawable.elite_travel
                    Slot.WORK -> R.drawable.elite_work
                }
                Surface(shape = RoundedCornerShape(16.dp),
                    color = if (matches) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.weight(1f).combinedClickable(enabled = !running, onClick = { apply(slot) }, onLongClick = { edit = slot })) {
                    Column(Modifier.heightIn(min = 68.dp).padding(vertical = 9.dp, horizontal = 2.dp),
                        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(painterResource(icon), null, tint = if (matches) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(24.dp))
                        Text(stringResource(slot.label), style = MaterialTheme.typography.labelSmall, textAlign = TextAlign.Center)
                    }
                }
            }
        }
        if (running) Text(stringResource(R.string.everyday_applying), style = MaterialTheme.typography.bodySmall)
        message?.let { Text(stringResource(it), style = MaterialTheme.typography.bodySmall) }
    }
    if (chooseProfile) {
        AlertDialog(
            onDismissRequest = { chooseProfile = false },
            title = { Text(stringResource(R.string.elite_choose_profile)) },
            text = {
                Column {
                    Slot.entries.forEach { slot ->
                        TextButton(onClick = { chooseProfile = false; edit = slot }, modifier = Modifier.fillMaxWidth()) {
                            Text(stringResource(slot.label), modifier = Modifier.weight(1f))
                            Text("›")
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { chooseProfile = false }) { Text(stringResource(R.string.cancel)) } }
        )
    }
    edit?.let { slot ->
        AlertDialog(
            onDismissRequest = { edit = null },
            title = { Text(stringResource(slot.label)) },
            text = { Text(stringResource(R.string.everyday_profile_save_description)) },
            confirmButton = {
                TextButton(onClick = {
                    val live = app.repository.state.value
                    if (matchesNoiseTarget(live, state.address, profileId)) {
                        val actual = settingsModel(app.profile(profileId), live)
                        val mode = NoiseControlMode.of(live.anc)
                        val snapshot = SoundPreset(mode, actual.lowLatency, actual.equalizer?.current,
                            live.anc?.level?.takeIf { mode == NoiseControlMode.NOISE_CANCELLATION })
                        prefs.edit().putString(key(slot), snapshot.encode()).apply()
                        saved = saved + (slot to snapshot)
                    }
                    edit = null
                }) { Text(stringResource(R.string.everyday_save_current)) }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = {
                        prefs.edit().remove(key(slot)).apply()
                        saved = saved + (slot to null)
                        edit = null
                    }) { Text(stringResource(R.string.everyday_reset)) }
                    TextButton(onClick = { edit = null }) { Text(stringResource(R.string.cancel)) }
                }
            }
        )
    }
}
