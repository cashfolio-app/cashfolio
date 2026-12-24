package de.girocrab.wallet.platform

import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalUriHandler

/** Set on iOS, where only an in-app page can catch the bank's redirect to localhost. */
val LocalBankPageOpener = staticCompositionLocalOf<((String) -> Unit)?> { null }

@Composable
fun rememberBankPageOpener(): (String) -> Unit {
    val browser = LocalUriHandler.current
    return LocalBankPageOpener.current ?: browser::openUri
}
