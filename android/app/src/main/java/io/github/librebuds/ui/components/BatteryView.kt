// LibreBuds - Copyright (C) 2026 LibreBuds contributors - SPDX-License-Identifier: GPL-3.0-or-later
// Compact status presentation inspired by the GPL-3.0 QuickBuds battery panel.
// Independently implemented with LibreBuds' Compose state and model-specific artwork.
package io.github.librebuds.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.Alignment
import androidx.compose.ui.layout.ContentScale
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.Icon
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.vectorResource
import androidx.compose.runtime.Composable
import io.github.librebuds.R
import io.github.librebuds.ui.model.Battery
import io.github.librebuds.ui.model.BatteryPart
import io.github.librebuds.ui.model.BatteryPartUi
import io.github.librebuds.ui.model.batteryParts

/**
 * One compact three-slot battery status panel. The status remains based on the
 * real FreeBuds battery reports; unreported values display an empty track and dash.
 */
@Composable
fun BatteryView(
    batteryList: List<Battery>,
    art: String = "generic",
    profileId: String? = null,
    address: String? = null
) {
    val parts = batteryParts(batteryList)
    val ordered = listOf(BatteryPart.LEFT, BatteryPart.RIGHT, BatteryPart.CASE)
        .mapNotNull { kind -> parts.firstOrNull { it.part == kind } }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        ordered.forEach { part ->
            BatterySlot(part, art, profileId, address, Modifier.weight(1f))
        }
    }
}

@Composable
private fun BatterySlot(
    part: BatteryPartUi,
    art: String,
    profileId: String?,
    address: String?,
    modifier: Modifier = Modifier
) {
    val progress = animateFloatAsState(
        targetValue = ((part.level ?: 0).coerceIn(0, 100)) / 100f,
        animationSpec = tween(durationMillis = 420),
        label = "FreeBuds battery"
    )
    val colors = MaterialTheme.colorScheme
    val track = colors.outlineVariant.copy(alpha = 0.48f)
    val accent = if (part.level != null && part.level <= 20) colors.error else androidx.compose.ui.graphics.Color(0xFF44B87D)

    Column(
        modifier = modifier.padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            if (!ProductArt.useTextOnlyBatteryArt(profileId) || profileId in io.github.librebuds.media.HuaweiMedia.models) {
                OfficialArtwork(profileId,address,when(part.part) { BatteryPart.LEFT -> "left.png"; BatteryPart.RIGHT -> "right.png"; BatteryPart.CASE -> "case.png" },ProductArt.part(part.part,art,profileId).takeUnless { ProductArt.useTextOnlyBatteryArt(profileId) || (part.part==BatteryPart.CASE && profileId in io.github.librebuds.media.HuaweiMedia.models && (profileId!="freebuds-6i" || io.github.librebuds.media.HuaweiMedia.color(androidx.compose.ui.platform.LocalContext.current,profileId,address) !in listOf(null,2))) },
                    contentDescription = stringResource(part.imageLabel()),
                    alpha = if (part.missing) 0.35f else 1f,
                    modifier = Modifier.size(29.dp),
                    colorFilter = if (profileId?.startsWith("pairfree-") == true) ColorFilter.tint(colors.onSurface) else null)
            }
            Column {
                Text(stringResource(part.shortLabel()), style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant)
                Text(part.level?.let { "$it%" + if (part.charging) " ⚡" else "" } ?: "—",
                    style = MaterialTheme.typography.titleSmall, color = if (part.missing) colors.onSurfaceVariant else colors.onSurface)
            }
        }
        Canvas(Modifier.fillMaxWidth(0.88f).height(4.dp)) {
            val middle = size.height / 2
            drawLine(track, androidx.compose.ui.geometry.Offset(0f, middle), androidx.compose.ui.geometry.Offset(size.width, middle), strokeWidth = size.height, cap = StrokeCap.Round)
            if (!part.missing) drawLine(accent, androidx.compose.ui.geometry.Offset(0f, middle), androidx.compose.ui.geometry.Offset(size.width * progress.value, middle), strokeWidth = size.height, cap = StrokeCap.Round)
        }
    }
}

private fun BatteryPartUi.imageLabel(): Int = when (part) {
    BatteryPart.LEFT -> R.string.bud_left_alt
    BatteryPart.RIGHT -> R.string.bud_right_alt
    BatteryPart.CASE -> R.string.case_alt
}

private fun BatteryPartUi.shortLabel(): Int = when (part) {
    BatteryPart.LEFT -> R.string.left
    BatteryPart.RIGHT -> R.string.right
    BatteryPart.CASE -> R.string.case_short
}
