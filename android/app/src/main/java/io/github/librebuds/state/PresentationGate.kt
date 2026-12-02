// LibreBuds - Copyright (C) 2026 LibreBuds contributors - SPDX-License-Identifier: GPL-3.0-or-later
package io.github.librebuds.state

/**
 * Avoid repeated system/UI work for identical visible values. Main-thread confined.
 * A failed publication is never recorded, so the next state can retry it.
 */
internal class PresentationGate<T> {
    private var last: T? = null
    private var published = false

    fun publish(value: T, action: () -> Unit): Boolean {
        if (published && last == value) return false
        action()
        remember(value)
        return true
    }

    fun remember(value: T) {
        last = value
        published = true
    }
}
