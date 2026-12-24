package de.girocrab.wallet.platform

import androidx.compose.runtime.staticCompositionLocalOf
import de.girocrab.wallet.core.WalletCore

/** Null in previews and screenshot tests, which run without the Rust library. */
val LocalWalletCore = staticCompositionLocalOf<WalletCore?> { null }

/** Set by debug builds only, so release builds never write to the system log. */
object DebugLog {
    var sink: ((tag: String, message: String) -> Unit)? = null
}
