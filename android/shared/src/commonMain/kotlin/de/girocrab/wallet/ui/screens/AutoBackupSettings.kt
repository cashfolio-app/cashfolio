package de.girocrab.wallet.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import de.girocrab.wallet.platform.DatePattern
import de.girocrab.wallet.platform.format
import de.girocrab.wallet.platform.localDateTime
import de.girocrab.wallet.platform.rememberFolderPicker
import de.girocrab.wallet.platform.tr
import de.girocrab.wallet.sync.AutoBackup
import de.girocrab.wallet.sync.AutoBackupInfo
import de.girocrab.wallet.ui.theme.WalletEmerald
import de.girocrab.wallet.ui.theme.WalletExpenseRed

@Composable
internal fun AutoBackupSettings(
    info: AutoBackupInfo?,
    onStart: (folder: String, password: String, onDone: (String?) -> Unit) -> Unit,
    onStop: () -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    var password by remember { mutableStateOf("") }
    var repeated by remember { mutableStateOf("") }
    var working by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    val folderPicker = rememberFolderPicker { folder ->
        working = true
        error = null
        onStart(folder, password) { failure ->
            working = false
            error = failure
            if (failure == null) {
                password = ""
                repeated = ""
                open = false
            }
        }
    }

    SettingsNavRow(
        icon = Icons.Rounded.CloudSync,
        iconTint = if (info?.failing == true) WalletExpenseRed else WalletEmerald,
        title = tr("Daily backup", "Tägliches Backup"),
        subtitle = when {
            info == null -> tr("Off. Works with Nextcloud too", "Aus. Geht auch mit Nextcloud")
            info.failing -> tr("Last try failed. Choose the folder again", "Zuletzt fehlgeschlagen. Ordner neu wählen")
            else -> {
                val time = localDateTime(info.lastUnix).format(DatePattern("d MMM, HH:mm"))
                if (info.folderName.isEmpty()) tr("Last: $time", "Zuletzt: $time") else tr("Last: $time in ${info.folderName}", "Zuletzt: $time in ${info.folderName}")
            }
        },
        onClick = { if (!working) open = !open },
    )
    if (!open) return

    Column(
        modifier = Modifier.showWhenOpened().padding(horizontal = 14.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = tr(
                "Saves an encrypted copy to your folder once a day and keeps the last 7. Without the password nobody can open it, not even you. Keep it somewhere other than this phone.",
                "Speichert einmal am Tag eine verschlüsselte Kopie in deinem Ordner und behält die letzten 7. Ohne das Passwort kann sie niemand öffnen, auch du nicht. Bewahre es nicht nur auf diesem Handy auf.",
            ),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        PasswordField(password, { password = it }, tr("Password, at least 8 characters", "Passwort, mindestens 8 Zeichen"))
        PasswordField(repeated, { repeated = it }, tr("Repeat the password", "Passwort wiederholen"))
        if (repeated.isNotEmpty() && repeated != password) {
            Text(tr("The passwords are different", "Die Passwörter sind verschieden"), style = MaterialTheme.typography.labelMedium, color = WalletExpenseRed)
        }
        error?.let {
            Text(tr("Backup failed: $it", "Backup fehlgeschlagen: $it"), style = MaterialTheme.typography.labelMedium, color = WalletExpenseRed)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            if (info != null) {
                TextButton(
                    onClick = {
                        onStop()
                        open = false
                    },
                    enabled = !working,
                ) { Text(tr("Turn off", "Ausschalten")) }
            }
            Button(
                onClick = { folderPicker.launch() },
                enabled = password.length >= AutoBackup.MIN_PASSWORD && password == repeated && !working,
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(10.dp),
            ) {
                Text(if (working) tr("Saving…", "Wird gespeichert …") else tr("Choose a folder", "Ordner wählen"), fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun PasswordField(value: String, onChange: (String) -> Unit, label: String) = OutlinedTextField(
    value = value,
    onValueChange = onChange,
    modifier = Modifier.fillMaxWidth(),
    label = { Text(label) },
    visualTransformation = PasswordVisualTransformation(),
    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false),
    singleLine = true,
    shape = RoundedCornerShape(10.dp),
)
