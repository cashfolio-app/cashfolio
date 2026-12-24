package de.girocrab.wallet.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Archive
import androidx.compose.material.icons.rounded.CallMerge
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ModalBottomSheetProperties
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import de.girocrab.wallet.core.Account
import de.girocrab.wallet.core.AccountKind
import de.girocrab.wallet.core.MoneyMoneyImportPreview
import de.girocrab.wallet.core.PossibleDuplicate
import de.girocrab.wallet.model.categoryLabel
import de.girocrab.wallet.platform.formatNumber
import de.girocrab.wallet.platform.inSentence
import de.girocrab.wallet.platform.rememberFilePicker
import de.girocrab.wallet.platform.toCentsOrNull
import de.girocrab.wallet.platform.tr
import de.girocrab.wallet.ui.components.DiscardChanges
import de.girocrab.wallet.ui.components.Switch
import de.girocrab.wallet.ui.components.accountKindLabel
import de.girocrab.wallet.ui.components.formatDateWithYear
import de.girocrab.wallet.ui.components.parseHexColor
import de.girocrab.wallet.ui.theme.WalletAmber
import de.girocrab.wallet.ui.theme.WalletEmerald
import de.girocrab.wallet.ui.theme.WalletExpenseRed
import kotlinx.coroutines.launch

private val AccountColorSwatches = listOf(
    "#00897B",
    "#00A86B",
    "#1E88E5",
    "#3949AB",
    "#5E35B1",
    "#D81B60",
    "#F4511E",
    "#00ACC1",
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AccountEditSheet(
    account: Account,
    isManualAccount: Boolean,
    onDismiss: () -> Unit,
    onSave: (
        accountId: Long,
        name: String,
        kind: AccountKind,
        colorHex: String?,
        includeInTotal: Boolean,
        note: String,
        openingBalanceCents: Long?,
        targetBalanceCents: Long?,
    ) -> Unit,
    onArchive: (Long) -> Unit,
    onReopen: (Long) -> Unit = {},
    onDelete: (Long) -> Unit,
    onOpenPortfolio: ((Account) -> Unit)? = null,
    onLoadEarliestDate: suspend (Long) -> String?,
    onPreviewImport: suspend (bytes: ByteArray, fileName: String, accountId: Long) -> Result<MoneyMoneyImportPreview>,
    onCommitImport: (bytes: ByteArray, fileName: String, accountId: Long, onDone: (String) -> Unit) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var name by remember(account.id) { mutableStateOf(account.name) }
    var selectedKind by remember(account.id) { mutableStateOf(account.kind) }
    var selectedColor by remember(account.id) { mutableStateOf(account.colorHex.ifBlank { null }) }
    var includeInTotal by remember(account.id) { mutableStateOf(account.includeInTotal) }
    var note by remember(account.id) { mutableStateOf(account.note) }
    var openingBalanceText by remember(account.id) {
        mutableStateOf(
            account.openingBalanceCents?.let { formatNumber(it / 100.0, 2) } ?: "",
        )
    }
    var balanceText by remember(account.id) {
        mutableStateOf(formatNumber(account.balanceCents / 100.0, 2))
    }

    var confirmArchive by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }

    // CSV / CAMT / MT940 file import state
    var earliestExistingDate by remember(account.id) { mutableStateOf<String?>(null) }
    var onlyBeforeExisting by remember(account.id) { mutableStateOf(true) }
    var rawFileBytes by remember { mutableStateOf<ByteArray?>(null) }
    var pendingFileBytes by remember { mutableStateOf<ByteArray?>(null) }
    var pendingFileName by remember { mutableStateOf<String?>(null) }
    var importPreview by remember { mutableStateOf<MoneyMoneyImportPreview?>(null) }
    var importError by remember { mutableStateOf<String?>(null) }
    var isPreviewing by remember { mutableStateOf(false) }
    var isImporting by remember { mutableStateOf(false) }

    LaunchedEffect(account.id) {
        earliestExistingDate = onLoadEarliestDate(account.id)
    }

    fun runPreview(raw: ByteArray, fileName: String, applyCutoff: Boolean) {
        val cutoff = earliestExistingDate
        val effectiveBytes = if (applyCutoff && cutoff != null && fileName.lowercase().endsWith(".csv")) {
            filterCsvBeforeDate(raw, cutoff)
        } else {
            raw
        }
        pendingFileBytes = effectiveBytes
        importError = null
        importPreview = null
        isPreviewing = true
        scope.launch {
            val res = onPreviewImport(effectiveBytes, fileName, account.id)
            isPreviewing = false
            res.onSuccess { importPreview = it }
                .onFailure { importError = it.message ?: tr("Unsupported file format", "Dieses Dateiformat wird nicht unterstützt") }
        }
    }

    val filePicker = rememberFilePicker(
        onPicking = {
            importError = null
            importPreview = null
            isPreviewing = true
        },
    ) { picked ->
        picked.onFailure { e ->
            isPreviewing = false
            importError = tr("Could not read file: ${e.message ?: e::class.simpleName}", "Datei konnte nicht gelesen werden: ${e.message ?: e::class.simpleName}")
        }.onSuccess { file ->
            rawFileBytes = file.bytes
            pendingFileName = file.name
            runPreview(file.bytes, file.name, onlyBeforeExisting)
        }
    }

    val kinds = listOf(
        AccountKind.CHECKING,
        AccountKind.CASH,
        AccountKind.SAVINGS,
        AccountKind.CREDIT_CARD,
        AccountKind.PAYMENT_SERVICE,
        AccountKind.BROKERAGE,
        AccountKind.LOAN,
    )

    val input = listOf(name, selectedKind, selectedColor, includeInTotal, note, openingBalanceText, balanceText)
    val savedInput = remember(account.id) { input }
    val changed = input != savedInput
    // Only what was typed counts: the balance itself may change while the form is open
    val savedOpeningText = remember(account.id) { openingBalanceText }
    val savedBalanceText = remember(account.id) { balanceText }
    val openingCents = if (openingBalanceText == savedOpeningText) null else openingBalanceText.toCentsOrNull()
    val targetCents = if (balanceText == savedBalanceText) null else balanceText.toCentsOrNull()
    val openingInvalid = openingBalanceText.isNotBlank() && openingBalanceText.toCentsOrNull() == null
    val balanceInvalid = balanceText != savedBalanceText && targetCents == null
    var askDiscard by remember { mutableStateOf(false) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        properties = ModalBottomSheetProperties(shouldDismissOnBackPress = !changed),
    ) {
        DiscardChanges(changed, askDiscard, { askDiscard = it }, onDismiss)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = tr("Edit account", "Konto bearbeiten"),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
            )

            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Name") },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
            )

            Text(tr("Type", "Art"), style = MaterialTheme.typography.labelLarge)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(kinds) { kind ->
                    FilterChip(
                        selected = selectedKind == kind,
                        onClick = { selectedKind = kind },
                        label = { Text(accountKindLabel(kind)) },
                    )
                }
            }

            Text(tr("Color", "Farbe"), style = MaterialTheme.typography.labelLarge)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                items(AccountColorSwatches) { hex ->
                    val c = parseHexColor(hex)
                    val isSelected = selectedColor.equals(hex, ignoreCase = true)
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(c)
                            .clickable { selectedColor = hex },
                        contentAlignment = Alignment.Center,
                    ) {
                        if (isSelected) {
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = tr("Selected", "Ausgewählt"),
                                tint = Color.White,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }
            }

            OutlinedTextField(
                value = openingBalanceText,
                onValueChange = { openingBalanceText = it },
                isError = openingInvalid,
                modifier = Modifier.fillMaxWidth(),
                label = { Text(tr("Starting balance (${account.currency})", "Anfangssaldo (${account.currency})")) },
                placeholder = { Text(tr("0.00", "0,00")) },
                supportingText = { Text(if (openingInvalid) tr("Not a valid amount", "Kein gültiger Betrag") else tr("What was in the account before the first record", "So viel war vor der ersten Buchung auf dem Konto")) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
            )

            if (isManualAccount) {
                OutlinedTextField(
                    value = balanceText,
                    onValueChange = { balanceText = it },
                    isError = balanceInvalid,
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(tr("Balance today (${account.currency})", "Aktueller Kontostand (${account.currency})")) },
                    supportingText = { Text(if (balanceInvalid) tr("Not a valid amount", "Kein gültiger Betrag") else tr("If you change it, a correction is added to your records", "Bei einer Änderung wird eine Korrekturbuchung angelegt")) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                )
            }

            OutlinedTextField(
                value = note,
                onValueChange = { note = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text(tr("Note", "Notiz")) },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(tr("Count in totals", "In Summen mitzählen"), style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                    Text(
                        text = tr("Also in budgets and statistics", "Auch in Budgets und Statistiken"),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(checked = includeInTotal, onCheckedChange = { includeInTotal = it })
            }

            Button(
                onClick = {
                    onSave(account.id, name, selectedKind, selectedColor, includeInTotal, note, openingCents, if (isManualAccount) targetCents else null)
                    onDismiss()
                },
                enabled = name.isNotBlank() && !openingInvalid && !(isManualAccount && balanceInvalid),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
                shape = RoundedCornerShape(12.dp),
            ) {
                Text(tr("Save", "Speichern"), fontWeight = FontWeight.Bold)
            }

            if (onOpenPortfolio != null && (selectedKind == AccountKind.TIME_DEPOSIT || selectedKind == AccountKind.BROKERAGE)) {
                OutlinedButton(
                    onClick = { onOpenPortfolio(account) },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                ) {
                    Text(tr("ETFs and stocks", "ETFs und Aktien"), fontWeight = FontWeight.SemiBold, color = WalletEmerald)
                }
            }

            HorizontalDivider()

            // CSV / CAMT / MT940 Import into this account
            Text(tr("Import records", "Buchungen importieren"), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            earliestExistingDate?.let { cutoff ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = tr("Only before ${formatDateWithYear(cutoff)}", "Nur Buchungen vor ${inSentence(formatDateWithYear(cutoff))}"),
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium,
                        )
                        Text(
                            text = tr("Skips days that already have records", "Lässt Tage aus, für die es schon Buchungen gibt"),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(
                        checked = onlyBeforeExisting,
                        onCheckedChange = { checked ->
                            onlyBeforeExisting = checked
                            val raw = rawFileBytes
                            val fn = pendingFileName
                            if (raw != null && fn != null) {
                                runPreview(raw, fn, checked)
                            }
                        },
                    )
                }
            }
            OutlinedButton(
                onClick = { filePicker.launch() },
                enabled = !isPreviewing && !isImporting,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
            ) {
                if (isPreviewing) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                } else {
                    Icon(Icons.Rounded.UploadFile, contentDescription = null, modifier = Modifier.size(18.dp))
                }
                Spacer(Modifier.width(8.dp))
                Text(tr("Choose a CSV, CAMT or MT940 file", "CSV-, CAMT- oder MT940-Datei wählen"))
            }

            importError?.let { err ->
                Text(err, style = MaterialTheme.typography.bodySmall, color = WalletExpenseRed)
            }

            importPreview?.let { prev ->
                Card(
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = WalletEmerald.copy(alpha = 0.12f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = pendingFileName ?: tr("Import Preview", "Vorschau"),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = tr("${prev.newBookings} new · ${prev.duplicatesSkippedOrEnriched} duplicates · ${prev.totalRows} total rows", "${prev.newBookings} neu · ${prev.duplicatesSkippedOrEnriched} schon vorhanden · ${prev.totalRows} Zeilen insgesamt"),
                            style = MaterialTheme.typography.bodySmall,
                        )
                        if (prev.dateRangeStart != null && prev.dateRangeEnd != null) {
                            Text(
                                text = tr("Period: ${prev.dateRangeStart} → ${prev.dateRangeEnd}", "Zeitraum: ${prev.dateRangeStart} → ${prev.dateRangeEnd}"),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Button(
                            onClick = {
                                val bytes = pendingFileBytes ?: return@Button
                                val fileName = pendingFileName ?: "import.csv"
                                isImporting = true
                                onCommitImport(bytes, fileName, account.id) {
                                    isImporting = false
                                    importPreview = null
                                    onDismiss()
                                }
                            },
                            enabled = !isImporting,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(if (isImporting) tr("Importing...", "Wird importiert …") else tr("Import ${prev.newBookings} records", "${prev.newBookings} Buchungen importieren"))
                        }
                    }
                }
            }

            HorizontalDivider()

            // Close / Reopen & Delete actions
            val isArchived = account.archivedUnix != null
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (isArchived) {
                    OutlinedButton(
                        onClick = {
                            onReopen(account.id)
                            onDismiss()
                        },
                        modifier = Modifier.weight(1f),
                        border = BorderStroke(1.dp, WalletEmerald),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = WalletEmerald),
                    ) {
                        Icon(Icons.Rounded.Archive, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(tr("Reopen Account", "Konto wieder öffnen"), fontWeight = FontWeight.SemiBold)
                    }
                } else {
                    OutlinedButton(
                        onClick = { confirmArchive = true },
                        modifier = Modifier.weight(1f),
                        border = BorderStroke(1.dp, WalletAmber),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = WalletAmber),
                    ) {
                        Icon(Icons.Rounded.Archive, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(tr("Close account", "Schließen"))
                    }
                }
                OutlinedButton(
                    onClick = { confirmDelete = true },
                    modifier = Modifier.weight(1f),
                    border = BorderStroke(1.dp, WalletExpenseRed),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = WalletExpenseRed),
                ) {
                    Icon(Icons.Rounded.Delete, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(tr("Delete", "Löschen"))
                }
            }

            Spacer(Modifier.height(16.dp))
        }
    }

    if (confirmArchive) {
        AlertDialog(
            onDismissRequest = { confirmArchive = false },
            title = { Text(tr("Close Account?", "Konto schließen?")) },
            text = { Text(tr("\"${account.name}\" will be archived and hidden from your active accounts list, while keeping its historical records.", "„${account.name}“ wird aus deiner Kontenliste ausgeblendet. Die Buchungen bleiben erhalten.")) },
            dismissButton = { TextButton(onClick = { confirmArchive = false }) { Text(tr("Cancel", "Abbrechen")) } },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmArchive = false
                        onArchive(account.id)
                        onDismiss()
                    },
                ) { Text(tr("Close account", "Konto schließen"), color = WalletAmber) }
            },
        )
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text(tr("Delete Account Permanently?", "Konto endgültig löschen?")) },
            text = { Text(tr("This permanently deletes \"${account.name}\" and all its transactions from your encrypted vault.", "„${account.name}“ und alle Buchungen darauf werden endgültig gelöscht.")) },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text(tr("Cancel", "Abbrechen")) } },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmDelete = false
                        onDelete(account.id)
                        onDismiss()
                    },
                ) { Text(tr("Delete", "Löschen"), color = WalletExpenseRed) }
            },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AllAccountsSheet(
    activeAccounts: List<Account>,
    archivedAccounts: List<Account>,
    privacyMode: Boolean,
    onDismiss: () -> Unit,
    onAddAccount: () -> Unit,
    onEditAccount: (Account) -> Unit,
    onReopenAccount: (Long) -> Unit,
    onMoveAccount: (accountId: Long, moveUp: Boolean) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        text = tr("Accounts", "Konten"),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = tr("Tap one to edit it, use the arrows to sort", "Zum Bearbeiten antippen, mit den Pfeilen sortieren"),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                TextButton(
                    onClick = {
                        onDismiss()
                        onAddAccount()
                    },
                ) {
                    Text(tr("Add account", "Neues Konto"))
                }
            }

            if (activeAccounts.isNotEmpty()) {
                activeAccounts.forEachIndexed { idx, acc ->
                    val color = de.girocrab.wallet.ui.components.accountTileColor(acc, idx)
                    androidx.compose.material3.Surface(
                        onClick = {
                            onDismiss()
                            onEditAccount(acc)
                        },
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .background(color),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = de.girocrab.wallet.ui.components.accountKindIcon(acc.kind),
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = acc.name,
                                    style = MaterialTheme.typography.bodyLarge,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                Text(
                                    text = accountKindLabel(acc.kind),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Text(
                                text = de.girocrab.wallet.ui.components.formatMoney(acc.balanceCents, acc.currency, privacyMode),
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Bold,
                            )
                            Spacer(Modifier.width(4.dp))
                            IconButton(
                                onClick = { onMoveAccount(acc.id, true) },
                                enabled = idx > 0,
                                modifier = Modifier.size(32.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.KeyboardArrowUp,
                                    contentDescription = tr("Move up", "Nach oben"),
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                            IconButton(
                                onClick = { onMoveAccount(acc.id, false) },
                                enabled = idx < activeAccounts.lastIndex,
                                modifier = Modifier.size(32.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.KeyboardArrowDown,
                                    contentDescription = tr("Move down", "Nach unten"),
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        }
                    }
                }
            }

            if (archivedAccounts.isNotEmpty()) {
                HorizontalDivider()
                Text(
                    text = tr("Closed (${archivedAccounts.size})", "Geschlossen (${archivedAccounts.size})"),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                archivedAccounts.forEach { acc ->
                    androidx.compose.material3.Surface(
                        onClick = {
                            onDismiss()
                            onEditAccount(acc)
                        },
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.outline),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Archive,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = acc.name,
                                    style = MaterialTheme.typography.bodyLarge,
                                    fontWeight = FontWeight.Medium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Text(
                                    text = "${accountKindLabel(acc.kind)} · ${de.girocrab.wallet.ui.components.formatMoney(acc.balanceCents, acc.currency, privacyMode)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            TextButton(onClick = { onReopenAccount(acc.id) }) {
                                Text(tr("Reopen", "Wieder öffnen"), color = WalletEmerald, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            } else {
                Text(
                    text = tr("No closed accounts.", "Keine geschlossenen Konten."),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Spacer(Modifier.height(16.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DuplicatesSheet(
    duplicates: List<PossibleDuplicate>,
    privacyMode: Boolean,
    onDismiss: () -> Unit,
    onMerge: (PossibleDuplicate) -> Unit,
    onDismissDuplicate: (PossibleDuplicate) -> Unit,
    onMergeAll: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = tr("Possible duplicates (${duplicates.size})", "Mögliche Duplikate (${duplicates.size})"),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = tr("Merging keeps the record from the bank, with the category, note and labels of the imported one.", "Beim Zusammenführen bleibt die Buchung der Bank, mit Kategorie, Notiz und Labels aus dem Import."),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            if (duplicates.size > 1) {
                Button(
                    onClick = {
                        onMergeAll()
                        onDismiss()
                    },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                ) {
                    Icon(Icons.Rounded.CallMerge, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(tr("Merge all (${duplicates.size})", "Alle zusammenführen (${duplicates.size})"), fontWeight = FontWeight.Bold)
                }
            }

            if (duplicates.isEmpty()) {
                Text(
                    text = tr("No duplicates found.", "Keine Duplikate gefunden."),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                duplicates.forEach { dup ->
                    Card(
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = dup.accountName,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Text(
                                    text = de.girocrab.wallet.ui.components.formatMoney(dup.amountCents, dup.currency, privacyMode, showPlus = true),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                            Text(
                                text = "Bank: ${dup.bank.bookingDate} · ${dup.bank.counterparty.ifBlank { dup.bank.purpose }}",
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Medium,
                            )
                            Text(
                                text = tr("Imported: ${dup.imported.bookingDate} · ${dup.imported.counterparty.ifBlank { dup.imported.purpose }}", "Import: ${dup.imported.bookingDate} · ${dup.imported.counterparty.ifBlank { dup.imported.purpose }}") +
                                    if (dup.imported.categoryName.isNotBlank()) " (${categoryLabel(dup.imported.categoryName)})" else "",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                OutlinedButton(
                                    onClick = { onDismissDuplicate(dup) },
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Text(tr("Keep both", "Beide behalten"))
                                }
                                Button(
                                    onClick = { onMerge(dup) },
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Text(tr("Merge", "Zusammenführen"))
                                }
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

private val ISO_DATE_RE = Regex("""(\d{4}-\d{2}-\d{2})(?:[T\s;,"]|$)""")
private val DE_DATE_RE = Regex("""\b(\d{2})\.(\d{2})\.(\d{4})\b""")

/**
 * Filters CSV rows to keep only rows strictly before [cutoffIsoDate] (`YYYY-MM-DD`),
 * preserving the header line so PSD2 overlap rows are skipped cleanly.
 */
private fun filterCsvBeforeDate(raw: ByteArray, cutoffIsoDate: String): ByteArray {
    val text = raw.decodeToString()
    val records = de.girocrab.wallet.model.CsvImport.splitCsvRecords(text)
    if (records.size <= 1) return raw
    val out = ArrayList<String>(records.size)
    out.add(records.first())
    for (i in 1 until records.size) {
        val record = records[i]
        if (record.isBlank()) continue
        val rowIso = ISO_DATE_RE.find(record)?.groupValues?.get(1)
            ?: DE_DATE_RE.find(record)?.let { m -> "${m.groupValues[3]}-${m.groupValues[2]}-${m.groupValues[1]}" }
        if (rowIso == null || rowIso < cutoffIsoDate) {
            out.add(record)
        }
    }
    return out.joinToString("\n").encodeToByteArray()
}
