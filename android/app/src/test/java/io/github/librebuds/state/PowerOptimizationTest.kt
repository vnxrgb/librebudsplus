// LibreBuds - Copyright (C) 2026 LibreBuds contributors - SPDX-License-Identifier: GPL-3.0-or-later
package io.github.librebuds.state

import org.junit.Assert.*
import org.junit.Test

class PowerOptimizationTest {
    @Test fun identicalPresentationDoesNotRepeatSystemWork() {
        val gate = PresentationGate<String?>()
        var calls = 0
        assertTrue(gate.publish(null) { calls++ })
        assertFalse(gate.publish(null) { calls++ })
        assertTrue(gate.publish("connected") { calls++ })
        assertFalse(gate.publish("connected") { calls++ })
        assertEquals(2, calls)
    }

    @Test fun failedPublicationCanBeRetried() {
        val gate = PresentationGate<String>()
        assertTrue(runCatching { gate.publish("connected") { error("failed") } }.isFailure)
        assertTrue(gate.publish("connected") {})
        assertFalse(gate.publish("connected") {})
    }

    @Test fun timestampOnlyUpdatesAreCoalescedButRealChangesAreNot() {
        val initial = PersistedState.from(BudsState(updatedAtMillis = 1000L), 1)
        assertTrue(samePersistedStateForPower(initial, initial.copy(updatedAtMillis = 60_999L)))
        assertFalse(samePersistedStateForPower(initial, initial.copy(updatedAtMillis = 61_000L)))
        assertFalse(samePersistedStateForPower(initial, initial.copy(updatedAtMillis = 500L)))
        assertFalse(samePersistedStateForPower(initial, initial.copy(updatedAtMillis = null)))
        assertFalse(samePersistedStateForPower(initial, initial.copy(link = LinkState.CONNECTED)))
        assertFalse(samePersistedStateForPower(initial, initial.copy(ancModeCode = 1)))
        assertFalse(samePersistedStateForPower(initial, initial.copy(battery = PersistedState.PersistedBattery(null, 50, null, null, null, null, null))))
    }
}
