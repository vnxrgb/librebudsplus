// LibreBuds - Copyright (C) 2026 LibreBuds contributors - SPDX-License-Identifier: GPL-3.0-or-later
package io.github.librebuds.service
import org.junit.Assert.*
import org.junit.Test
class BatteryAlertsTest {
    @Test fun thresholdCrossingsOnly() {
        assertEquals(20, crossedLowThreshold(25, 20, false))
        assertEquals(10, crossedLowThreshold(21, 9, false))
        assertEquals(5, crossedLowThreshold(10, 4, false))
        assertNull(crossedLowThreshold(20, 19, false))
        assertNull(crossedLowThreshold(25, 20, true))
        assertNull(crossedLowThreshold(null, 5, false))
    }
    @Test fun chargeTransitionOnly() {
        assertTrue(chargeCompleted(99, 100, true))
        assertFalse(chargeCompleted(100, 100, true))
        assertFalse(chargeCompleted(99, 100, false))
    }
}
