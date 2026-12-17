// LibreBuds - Copyright (C) 2026 LibreBuds contributors - SPDX-License-Identifier: GPL-3.0-or-later
package io.github.librebuds.ui.components
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import io.github.librebuds.R

@Composable
internal fun EliteNavigation(selected: Int, onSelect: (Int) -> Unit, onSettings: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val entries = listOf(R.string.device_tab_home to R.drawable.elite_home, R.string.device_section_audio to R.drawable.elite_audio,
        R.string.device_tab_controls to R.drawable.elite_controls, R.string.settings to R.drawable.elite_more)
    Surface(shape = RoundedCornerShape(26.dp), color = colors.surfaceContainerLow,
        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp).widthIn(max = 600.dp).fillMaxWidth()) {
        Row(Modifier.selectableGroup().padding(5.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            entries.forEachIndexed { index, item ->
                val active = selected == index
                val ink by animateColorAsState(if (active) colors.primary else colors.onSurfaceVariant, label = "navigation")
                Column(Modifier.weight(1f).heightIn(min = 54.dp)
                    .selectable(selected = active, role = Role.Tab, onClick = { if (index == 3) onSettings() else onSelect(index) })
                    .padding(vertical = 7.dp),
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Box(Modifier.size(width = 48.dp, height = 28.dp).clip(RoundedCornerShape(14.dp)).background(if (active) colors.primaryContainer else androidx.compose.ui.graphics.Color.Transparent), contentAlignment = Alignment.Center) {
                        Icon(painterResource(item.second), null, tint = ink, modifier = Modifier.size(21.dp))
                    }
                    Text(stringResource(item.first), color = ink, style = MaterialTheme.typography.labelSmall, maxLines = 1)
                }
            }
        }
    }
}
