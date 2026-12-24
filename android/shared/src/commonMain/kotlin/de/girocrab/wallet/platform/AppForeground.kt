package de.girocrab.wallet.platform

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first

/**
 * Whether the app is on screen. iOS cuts the network soon after the user switches to the
 * bank's app to approve a TAN, so the sync waits here instead of failing. Always true on
 * Android, which lets the app continue in the background.
 */
object AppForeground {
    val active = MutableStateFlow(true)
    suspend fun await() {
        active.first { it }
    }
}
