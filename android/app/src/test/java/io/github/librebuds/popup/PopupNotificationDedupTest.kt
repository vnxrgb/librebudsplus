// LibreBuds - Copyright (C) 2026 LibreBuds contributors - SPDX-License-Identifier: GPL-3.0-or-later
package io.github.librebuds.popup

import org.junit.Assert.*
import org.junit.Test

class PopupNotificationDedupTest {
    @Test fun fallbackOnlyWhenNeededAndNoPersistentNotification() {
        assertTrue(shouldPostPopupFallback(false, true, false))
        assertFalse(shouldPostPopupFallback(false, true, true))
        assertFalse(shouldPostPopupFallback(false, false, false))
        assertFalse(shouldPostPopupFallback(true, true, false))
        assertFalse(shouldPostPopupFallback(true, true, true))
    }
}
