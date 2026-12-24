package de.girocrab.wallet.ui.components

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import de.girocrab.wallet.platform.SystemBackHandler

/**
 * A page over the whole app, also behind the system bars: [content] has to keep its text and buttons clear of them.
 * Not a dialog, as Android paints black bars around those. Close sheets while it is open, they would cover it.
 */
@Composable
fun FullScreenPage(onBack: () -> Unit, content: @Composable () -> Unit) {
    SystemBackHandler(onBack = onBack)
    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background, content = content)
}
