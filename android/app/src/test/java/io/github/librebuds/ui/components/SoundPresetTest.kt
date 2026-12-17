// LibreBuds - Copyright (C) 2026 LibreBuds contributors - SPDX-License-Identifier: GPL-3.0-or-later
package io.github.librebuds.ui.components

import io.github.librebuds.ui.model.NoiseControlMode
import org.junit.Assert.*
import org.junit.Test

class SoundPresetTest {
    @Test fun snapshotRoundTrip() {
        val preset = SoundPreset(NoiseControlMode.AWARENESS, false, 4, null)
        assertEquals(preset, SoundPreset.decode(preset.encode()))
        val empty = SoundPreset(null, null)
        assertEquals(empty, SoundPreset.decode(empty.encode()))
        assertNull(SoundPreset.decode("invalid"))
    }
}
