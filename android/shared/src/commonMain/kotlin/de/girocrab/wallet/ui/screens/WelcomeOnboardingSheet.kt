package de.girocrab.wallet.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import de.girocrab.wallet.ui.components.FullScreenPage
import de.girocrab.wallet.platform.rememberFilePicker
import de.girocrab.wallet.platform.tr
import de.girocrab.wallet.ui.theme.WalletAmber
import de.girocrab.wallet.ui.theme.WalletEmerald
import de.girocrab.wallet.ui.theme.WalletExpenseRed
import de.girocrab.wallet.ui.theme.WalletTransferBlue
import kotlinx.coroutines.launch

@Composable
fun WelcomeOnboardingDialog(
    onConnectBank: () -> Unit,
    onMigrateFromWallet: () -> Unit,
    onStartManually: () -> Unit,
    onRestoreBackup: (bytes: ByteArray, password: String, onDone: (Result<Unit>) -> Unit) -> Unit,
    onSkip: () -> Unit,
) {
    val scope = rememberCoroutineScope()

    var pendingRestoreBytes by remember { mutableStateOf<ByteArray?>(null) }
    var pendingRestoreName by remember { mutableStateOf<String?>(null) }
    var restorePassword by remember { mutableStateOf("") }
    var restoreBusy by remember { mutableStateOf(false) }
    var restoreError by remember { mutableStateOf<String?>(null) }

    val pickRestoreLauncher = rememberFilePicker { picked ->
        picked.onSuccess { file ->
            pendingRestoreBytes = file.bytes
            pendingRestoreName = file.name
            restorePassword = ""
            restoreError = null
        }.onFailure { e ->
            restoreError = e.message ?: tr("Could not read file", "Datei konnte nicht gelesen werden")
        }
    }

    FullScreenPage(onBack = onSkip) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .safeDrawingPadding()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Spacer(Modifier.height(16.dp))

                Box(
                    modifier = Modifier
                        .size(72.dp)
                        .clip(CircleShape)
                        .background(WalletEmerald.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Shield,
                        contentDescription = null,
                        tint = WalletEmerald,
                        modifier = Modifier.size(38.dp),
                    )
                }

                Spacer(Modifier.height(16.dp))

                Text(
                    text = tr("Welcome to CashFolio", "Willkommen bei CashFolio"),
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = tr("Private, encrypted personal finance — 100% on your device", "Deine Finanzen, privat und verschlüsselt auf deinem Gerät"),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )

                Spacer(Modifier.height(26.dp))

                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    OnboardingOptionCard(
                        icon = Icons.Rounded.AccountBalance,
                        iconTint = WalletEmerald,
                        title = tr("Connect your bank", "Bank verbinden"),
                        subtitle = tr("Balances and records arrive by themselves", "Kontostände und Buchungen kommen von selbst"),
                        onClick = onConnectBank,
                    )
                    OnboardingOptionCard(
                        icon = Icons.Rounded.SwapHoriz,
                        iconTint = WalletTransferBlue,
                        title = tr("Import from another app", "Aus anderer App importieren"),
                        subtitle = tr("Wallet by BudgetBakers or a CSV file", "Wallet von BudgetBakers oder CSV-Datei"),
                        onClick = onMigrateFromWallet,
                    )
                    OnboardingOptionCard(
                        icon = Icons.Rounded.AccountBalanceWallet,
                        iconTint = WalletAmber,
                        title = tr("Start by hand", "Selbst eintragen"),
                        subtitle = tr("Add accounts and records yourself", "Konten und Buchungen von Hand anlegen"),
                        onClick = onStartManually,
                    )
                    OnboardingOptionCard(
                        icon = Icons.Rounded.Backup,
                        iconTint = MaterialTheme.colorScheme.primary,
                        title = tr("Restore a backup", "Backup wiederherstellen"),
                        subtitle = tr("Continue with your CashFolio data", "Mit deinen CashFolio-Daten weitermachen"),
                        onClick = {
                            pickRestoreLauncher.launch()
                        },
                    )
                }

                restoreError?.let { err ->
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = err,
                        style = MaterialTheme.typography.labelMedium,
                        color = WalletExpenseRed,
                        textAlign = TextAlign.Center,
                    )
                }

                Spacer(Modifier.weight(1f))
                Spacer(Modifier.height(18.dp))

                TextButton(onClick = onSkip) {
                    Text(
                        text = tr("Skip for now", "Später"),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Spacer(Modifier.height(8.dp))
            }
        }
    }

    if (pendingRestoreBytes != null) {
        AlertDialog(
            onDismissRequest = {
                if (!restoreBusy) {
                    pendingRestoreBytes = null
                    restorePassword = ""
                    restoreError = null
                }
            },
            title = { Text(tr("Restore a backup", "Backup wiederherstellen"), fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = tr("Enter the password for ${pendingRestoreName ?: "backup.sqlite"}.", "Gib das Passwort für ${pendingRestoreName ?: "backup.sqlite"} ein."),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    OutlinedTextField(
                        value = restorePassword,
                        onValueChange = { restorePassword = it },
                        label = { Text(tr("Backup Password", "Passwort des Backups")) },
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                            keyboardType = androidx.compose.ui.text.input.KeyboardType.Password,
                            autoCorrectEnabled = false,
                        ),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp),
                    )
                    restoreError?.let { err ->
                        Text(
                            text = err,
                            style = MaterialTheme.typography.labelSmall,
                            color = WalletExpenseRed,
                        )
                    }
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        pendingRestoreBytes = null
                        restorePassword = ""
                        restoreError = null
                    },
                    enabled = !restoreBusy,
                ) { Text(tr("Cancel", "Abbrechen")) }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val bytes = pendingRestoreBytes ?: return@Button
                        restoreBusy = true
                        restoreError = null
                        onRestoreBackup(bytes, restorePassword) { res ->
                            restoreBusy = false
                            res.onSuccess {
                                pendingRestoreBytes = null
                                restorePassword = ""
                                onSkip()
                            }.onFailure { e ->
                                restoreError = e.message ?: tr("Restore failed", "Wiederherstellen fehlgeschlagen")
                            }
                        }
                    },
                    enabled = restorePassword.isNotBlank() && !restoreBusy,
                ) {
                    if (restoreBusy) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = Color.White,
                        )
                    } else {
                        Text(tr("Restore", "Wiederherstellen"))
                    }
                }
            },
        )
    }
}

@Composable
private fun OnboardingOptionCard(
    icon: ImageVector,
    iconTint: Color,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface,
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(iconTint.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = iconTint,
                    modifier = Modifier.size(24.dp),
                )
            }
            Spacer(Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(22.dp),
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WalletMigrationSheet(
    onDismiss: () -> Unit,
    onImportApi: (token: String, onProgress: (String) -> Unit, onDone: (Result<String>) -> Unit) -> Unit,
    onImportCsv: (bytes: ByteArray, fileName: String, onDone: (String) -> Unit) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var apiToken by remember { mutableStateOf("") }
    var showToken by remember { mutableStateOf(false) }
    var isImportingApi by remember { mutableStateOf(false) }
    var apiProgressText by remember { mutableStateOf<String?>(null) }
    var apiResultSuccess by remember { mutableStateOf<String?>(null) }
    var apiResultError by remember { mutableStateOf<String?>(null) }

    var isImportingCsv by remember { mutableStateOf(false) }
    var csvStatus by remember { mutableStateOf<String?>(null) }
    var csvIsError by remember { mutableStateOf(false) }

    val pickCsvLauncher = rememberFilePicker(
        onPicking = {
            isImportingCsv = true
            csvStatus = tr("Reading CSV file…", "CSV-Datei wird gelesen …")
            csvIsError = false
        },
    ) { picked ->
        picked.onSuccess { file ->
            csvStatus = tr("Importing ${file.name}…", "${file.name} wird importiert …")
            onImportCsv(file.bytes, file.name) { summary ->
                isImportingCsv = false
                csvIsError = summary.startsWith(tr("Import failed", "Import fehlgeschlagen"), ignoreCase = true)
                csvStatus = summary
            }
        }.onFailure { e ->
            isImportingCsv = false
            csvIsError = true
            csvStatus = tr("Could not read CSV: ${e.message}", "CSV-Datei konnte nicht gelesen werden: ${e.message}")
        }
    }

    ModalBottomSheet(
        onDismissRequest = { if (!isImportingApi && !isImportingCsv) onDismiss() },
        sheetState = sheetState,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Row(verticalAlignment = Alignment.Top) {
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .clip(CircleShape)
                        .background(WalletTransferBlue.copy(alpha = 0.15f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.SwapHoriz,
                        contentDescription = null,
                        tint = WalletTransferBlue,
                    )
                }
                Spacer(Modifier.width(12.dp))
                Column {
                    Text(
                        text = tr("Import from another app", "Aus anderer App importieren"),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = NOT_AFFILIATED,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            // Section 1: 1-Click API Import (Wallet Premium)
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                ),
                elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.CloudDownload,
                            contentDescription = null,
                            tint = WalletEmerald,
                            modifier = Modifier.size(20.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = tr("Everything from Wallet (needs Wallet Premium)", "Alles aus Wallet (mit Wallet Premium)"),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                    Text(
                        text = tr("Brings accounts, balances, categories, labels and transfers. In the Wallet web app, open Settings, then API, create a token and paste it here.", "Übernimmt Konten, Kontostände, Kategorien, Labels und Umbuchungen. Öffne in der Web-App von Wallet die Einstellungen, dann „API“, erstelle einen Token und füge ihn hier ein."),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )

                    OutlinedTextField(
                        value = apiToken,
                        onValueChange = {
                            apiToken = it
                            apiResultError = null
                        },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("Token") },
                        leadingIcon = {
                            Icon(Icons.Rounded.Key, contentDescription = null, modifier = Modifier.size(18.dp))
                        },
                        trailingIcon = {
                            IconButton(onClick = { showToken = !showToken }) {
                                Icon(
                                    imageVector = if (showToken) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                    contentDescription = if (showToken) tr("Hide token", "Token ausblenden") else tr("Show token", "Token anzeigen"),
                                )
                            }
                        },
                        visualTransformation = if (showToken) VisualTransformation.None else PasswordVisualTransformation(),
                        keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                            keyboardType = androidx.compose.ui.text.input.KeyboardType.Password,
                            autoCorrectEnabled = false,
                        ),
                        singleLine = true,
                        enabled = !isImportingApi,
                        shape = RoundedCornerShape(12.dp),
                    )

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Lock,
                            contentDescription = null,
                            tint = WalletEmerald,
                            modifier = Modifier.size(14.dp),
                        )
                        Text(
                            text = tr("The token is not saved.", "Der Token wird nicht gespeichert."),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }

                    Button(
                        onClick = {
                            val tokenCopy = apiToken.trim()
                            isImportingApi = true
                            apiProgressText = tr("Connecting to BudgetBakers…", "Verbindung zu BudgetBakers …")
                            apiResultSuccess = null
                            apiResultError = null
                            onImportApi(
                                tokenCopy,
                                { progress -> apiProgressText = progress },
                                { result ->
                                    isImportingApi = false
                                    apiProgressText = null
                                    apiToken = ""
                                    result.onSuccess { summary ->
                                        apiResultSuccess = summary
                                    }.onFailure { err ->
                                        apiResultError = err.message ?: tr("Import failed", "Import fehlgeschlagen")
                                    }
                                },
                            )
                        },
                        enabled = apiToken.isNotBlank() && !isImportingApi && !isImportingCsv,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = WalletEmerald),
                    ) {
                        if (isImportingApi) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = Color.White,
                            )
                            Spacer(Modifier.width(10.dp))
                            Text(apiProgressText ?: tr("Importing…", "Wird importiert …"), fontWeight = FontWeight.SemiBold)
                        } else {
                            Text(tr("Import everything", "Alles importieren"), fontWeight = FontWeight.Bold)
                        }
                    }

                    apiResultSuccess?.let { msg ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = WalletEmerald, modifier = Modifier.size(18.dp))
                            Text(
                                text = msg,
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold,
                                color = WalletEmerald,
                            )
                        }
                    }

                    apiResultError?.let { err ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(Icons.Rounded.ErrorOutline, contentDescription = null, tint = WalletExpenseRed, modifier = Modifier.size(18.dp))
                            Text(
                                text = err,
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Medium,
                                color = WalletExpenseRed,
                            )
                        }
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

            // Section 2: Import Wallet CSV (Free & Premium)
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                ),
                elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.UploadFile,
                            contentDescription = null,
                            tint = WalletTransferBlue,
                            modifier = Modifier.size(20.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = tr("Records from a Wallet CSV file", "Buchungen aus einer CSV-Datei von Wallet"),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                    Text(
                        text = tr("Export your records in Wallet and choose the file here. This also works without Premium.", "Exportiere deine Buchungen in Wallet und wähl die Datei hier aus. Das geht auch ohne Premium."),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = tr("The file has no starting balances, budgets, planned payments or investments. You can set the starting balance when you edit an account.", "Anfangssalden, Budgets, geplante Zahlungen und Geldanlagen fehlen in der Datei. Den Anfangssaldo kannst du beim Bearbeiten eines Kontos eintragen."),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    OutlinedButton(
                        onClick = {
                            pickCsvLauncher.launch()
                        },
                        enabled = !isImportingApi && !isImportingCsv,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                    ) {
                        if (isImportingCsv) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                            Spacer(Modifier.width(8.dp))
                            Text(csvStatus ?: tr("Importing CSV…", "CSV-Datei wird importiert …"))
                        } else {
                            Icon(Icons.Rounded.UploadFile, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(tr("Choose the file", "Datei wählen"), fontWeight = FontWeight.SemiBold)
                        }
                    }
                    if (!isImportingCsv && csvStatus != null) {
                        Text(
                            text = csvStatus!!,
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold,
                            color = if (csvIsError) WalletExpenseRed else WalletEmerald,
                        )
                    }
                }
            }

            if (apiResultSuccess != null || (!csvIsError && !isImportingCsv && csvStatus != null)) {
                Button(
                    onClick = onDismiss,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                ) {
                    Text(tr("Done", "Fertig"), fontWeight = FontWeight.Bold)
                }
            }

            Spacer(Modifier.height(16.dp))
        }
    }
}

internal val NOT_AFFILIATED: String get() =
    tr("CashFolio is an independent app and not affiliated with BudgetBakers. \"Wallet\" is their product; the name is only used to describe the import.", "CashFolio ist eine unabhängige App und steht in keiner Verbindung zu BudgetBakers. „Wallet“ ist deren Produkt, der Name beschreibt hier nur den Import.")
