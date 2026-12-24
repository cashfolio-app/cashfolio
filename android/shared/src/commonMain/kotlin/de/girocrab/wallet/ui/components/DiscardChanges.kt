package de.girocrab.wallet.ui.components

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import de.girocrab.wallet.platform.SystemBackHandler
import de.girocrab.wallet.platform.tr
import de.girocrab.wallet.ui.theme.WalletExpenseRed

/**
 * Asks before back throws away input. Use it inside the content of a sheet whose own back handling is off while
 * [changed] is true, as the sheet would otherwise close first.
 */
@Composable
fun DiscardChanges(changed: Boolean, asking: Boolean, onAsk: (Boolean) -> Unit, onDiscard: () -> Unit) {
    val density = LocalDensity.current
    val keyboard = WindowInsets.ime
    val keyboardController = LocalSoftwareKeyboardController.current
    SystemBackHandler(enabled = changed) {
        // This handler is newer than the keyboard's own and would skip it
        if (keyboard.getBottom(density) > 0) keyboardController?.hide() else onAsk(true)
    }
    if (!asking) return
    AlertDialog(
        onDismissRequest = { onAsk(false) },
        title = { Text(tr("Discard your changes?", "Änderungen verwerfen?")) },
        confirmButton = { TextButton(onClick = onDiscard) { Text(tr("Discard", "Verwerfen"), color = WalletExpenseRed) } },
        dismissButton = { TextButton(onClick = { onAsk(false) }) { Text(tr("Keep editing", "Weiter bearbeiten")) } },
    )
}
