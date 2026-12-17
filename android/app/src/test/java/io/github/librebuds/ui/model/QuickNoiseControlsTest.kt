// LibreBuds - Copyright (C) 2026 LibreBuds contributors - SPDX-License-Identifier: GPL-3.0-or-later
package io.github.librebuds.ui.model

import io.github.librebuds.state.BudsState
import io.github.librebuds.state.LinkState
import org.junit.Assert.*
import org.junit.Test

class QuickNoiseControlsTest {
    @Test fun onlyMatchingLiveConnectionIsEligible() {
        val state = BudsState(link = LinkState.CONNECTED, address = "AA:BB:CC:DD:EE:FF", profileId = "test")
        assertTrue(matchesNoiseTarget(state, state.address, "test"))
        assertFalse(matchesNoiseTarget(state, "11:22:33:44:55:66", "test"))
        assertFalse(matchesNoiseTarget(state, state.address, "another"))
        assertFalse(matchesNoiseTarget(state.copy(link = LinkState.CONNECTING), state.address, "test"))
        assertFalse(matchesNoiseTarget(state.copy(link = LinkState.TAKEN_OVER), state.address, "test"))
        assertFalse(matchesNoiseTarget(state.copy(link = LinkState.DISCONNECTED), state.address, "test"))
        assertFalse(matchesNoiseTarget(state, null, "test"))
    }
}
