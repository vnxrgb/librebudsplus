// LibreBuds - Copyright (C) 2026 LibreBuds contributors - SPDX-License-Identifier: GPL-3.0-or-later
package io.github.librebuds.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Icon
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.res.painterResource
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Alignment
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import io.github.librebuds.R
import io.github.librebuds.state.SettingChange
import io.github.librebuds.ui.model.SettingsModel
import io.github.librebuds.ui.screens.optionLabel

private data class Shortcut(
    val name: String,
    val detail: String,
    val active: Boolean,
    val icon: Int,
    val toggle: Boolean = false,
    val onClick: () -> Unit
)

/** Everyday controls only. Other toggles remain available in the Controls screen. */
@Composable
fun QuickActionsPanel(
    model: SettingsModel,
    onChange: (SettingChange) -> Unit,
    onOpenMultipoint: () -> Unit
) {
    var audioPickerOpen by remember { mutableStateOf(false) }
    val entries = buildList {
        model.wear?.let { enabled ->
            add(Shortcut(
                name = stringResource(R.string.quick_wear_detection),
                detail = stringResource(if (enabled) R.string.on else R.string.off),
                active = enabled,
                icon = R.drawable.elite_wear,
                toggle = true,
                onClick = { onChange(SettingChange.Wear(!enabled)) }
            ))
        }
        model.lowLatency?.let { enabled ->
            add(Shortcut(
                name = stringResource(if (model.dynamicLatency) R.string.dynamic_latency else R.string.low_latency),
                detail = stringResource(if (enabled) R.string.on else R.string.off),
                active = enabled,
                icon = R.drawable.elite_latency,
                toggle = true,
                onClick = { onChange(SettingChange.LowLatencyChange(!enabled)) }
            ))
        }
        model.soundQuality?.let { picker ->
            add(Shortcut(
                name = stringResource(R.string.audio_priority),
                detail = picker.current?.let { optionLabel(picker, it) } ?: stringResource(R.string.not_reported),
                active = false,
                icon = R.drawable.elite_priority,
                onClick = { audioPickerOpen = true }
            ))
        }
        model.multipointEnabled?.let {
            add(Shortcut(
                name = stringResource(R.string.quick_multipoint),
                detail = stringResource(R.string.quick_manage),
                active = false,
                icon = R.drawable.elite_multipoint,
                onClick = onOpenMultipoint
            ))
        }
    }
    if (entries.isEmpty()) return

    val colors = MaterialTheme.colorScheme
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            text = stringResource(R.string.device_quick_actions),
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.padding(horizontal = 4.dp)
        )
        entries.chunked(2).forEach { rowEntries ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                rowEntries.forEach { item ->
                    Surface(
                        modifier = Modifier.weight(1f).heightIn(min = 68.dp).then(
                            if (item.toggle) Modifier.toggleable(value = item.active, role = Role.Switch, onValueChange = { item.onClick() })
                            else Modifier.clickable(onClick = item.onClick)),
                        shape = RoundedCornerShape(26.dp),
                        color = if (item.active) colors.primaryContainer else colors.surfaceContainerLow,
                        contentColor = if (item.active) colors.onPrimaryContainer else colors.onSurface
                    ) {
                        Row(Modifier.padding(horizontal = 10.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Icon(painterResource(item.icon), null, modifier = Modifier.size(20.dp), tint = if (item.active) colors.primary else colors.onSurfaceVariant)
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Text(item.name, style = MaterialTheme.typography.labelMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                Text(item.detail, style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            if (item.toggle) {
                                Box(
                                    Modifier.size(width = 30.dp, height = 18.dp)
                                        .background(if (item.active) colors.primary else colors.outlineVariant, CircleShape)
                                        .padding(3.dp),
                                    contentAlignment = if (item.active) Alignment.CenterEnd else Alignment.CenterStart
                                ) {
                                    Box(Modifier.size(12.dp).background(if (item.active) colors.onPrimary else colors.onSurfaceVariant, CircleShape))
                                }
                            } else {
                                Text("›", style = MaterialTheme.typography.titleMedium, color = colors.onSurfaceVariant)
                            }
                        }
                    }
                }
                if (rowEntries.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }

    val soundQuality = model.soundQuality
    StyledBottomSheet(
        visible = audioPickerOpen && soundQuality != null,
        onDismiss = { audioPickerOpen = false },
        backdrop = rememberLayerBackdrop()
    ) { _, _ ->
        val picker = soundQuality ?: return@StyledBottomSheet
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
                text = stringResource(R.string.audio_priority),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(horizontal = 12.dp)
            )
            StyledList {
                picker.options.forEach { option ->
                    StyledListItem(
                        name = optionLabel(picker, option.code),
                        selected = picker.current == option.code,
                        onClick = {
                            onChange(SettingChange.SoundQualityChange(option.code))
                            audioPickerOpen = false
                        }
                    )
                }
            }
        }
    }
}
