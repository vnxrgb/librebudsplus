// LibreBuds - Copyright (C) 2026 LibreBuds contributors - SPDX-License-Identifier: GPL-3.0-or-later
package io.github.librebuds.popup
import io.github.librebuds.state.LinkState
import org.junit.Assert.*
import org.junit.Test
class ConnectionCardFallbackTest {
    @Test fun onlyFreshConnectionWithoutPriorPopup() {
        assertTrue(connectionCardFallback(LinkState.CONNECTING, LinkState.CONNECTED, false))
        assertTrue(connectionCardFallback(LinkState.DISCONNECTED, LinkState.CONNECTED, false))
        assertFalse(connectionCardFallback(null, LinkState.CONNECTED, false))
        assertFalse(connectionCardFallback(LinkState.CONNECTED, LinkState.CONNECTED, false))
        assertFalse(connectionCardFallback(LinkState.TAKEN_OVER, LinkState.CONNECTED, false))
        assertFalse(connectionCardFallback(LinkState.CONNECTING, LinkState.CONNECTED, true))
        assertFalse(connectionCardFallback(LinkState.DISCONNECTED, LinkState.CONNECTING, false))
    }
}
