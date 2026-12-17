// LibreBuds - Copyright (C) 2026 LibreBuds contributors - SPDX-License-Identifier: GPL-3.0-or-later
package io.github.librebuds.ui.theme

import android.content.Context
import android.content.res.Configuration
import androidx.compose.ui.graphics.toArgb
import io.github.librebuds.R
import io.github.librebuds.state.AppPreferences

/** One persisted palette for Compose, overlay windows, widgets and RemoteViews. */
internal class SurfacePalette(context: Context) {
    private val prefs = AppPreferences(context)
    private val dark = context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
    val accent = (if (dark) prefs.accentPreset.dark else prefs.accentPreset.light).toArgb()
    val onAccent = if (dark) 0xFF14141A.toInt() else 0xFFFFFFFF.toInt()
    val surface = if (dark) if (prefs.amoledBlack) 0xFF121318.toInt() else 0xFF1A1B22.toInt() else 0xFFFFFFFF.toInt()
    val text = if (dark) 0xFFF4F4F7.toInt() else 0xFF18191E.toInt()
    val secondary = if (dark) 0xFFB9BBC6.toInt() else 0xFF555862.toInt()
    val track = if (dark) 0xFF353742.toInt() else 0xFFE2E3E8.toInt()
    val selectedDrawable = when (prefs.accentPreset) {
        AccentPreset.MINT -> R.drawable.elite_selected_mint
        AccentPreset.BLUE -> R.drawable.elite_selected_blue
        AccentPreset.VIOLET -> R.drawable.elite_selected_violet
        AccentPreset.CORAL -> R.drawable.elite_selected_coral
    }
}
