package de.girocrab.wallet.ui.screens

import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material3.IconButton
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import de.girocrab.wallet.ui.components.accountKindLabel
import de.girocrab.wallet.ui.components.parseHexColor
import de.girocrab.wallet.ui.theme.WalletAmber
import de.girocrab.wallet.ui.theme.WalletEmerald
import de.girocrab.wallet.ui.theme.WalletExpenseRed
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import uniffi.girocrab_core.Account
import uniffi.girocrab_core.AccountKind
import uniffi.girocrab_core.MoneyMoneyImportPreview
import uniffi.girocrab_core.PossibleDuplicate
import java.util.Locale
import kotlin.math.roundToLong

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
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var name by remember(account.id) { mutableStateOf(account.name) }
    var selectedKind by remember(account.id) { mutableStateOf(account.kind) }
    var selectedColor by remember(account.id) { mutableStateOf(account.colorHex.ifBlank { null }) }
    var includeInTotal by remember(account.id) { mutableStateOf(account.includeInTotal) }
    var note by remember(account.id) { mutableStateOf(account.note) }
    var openingBalanceText by remember(account.id) {
        mutableStateOf(
            account.openingBalanceCents?.let { String.format(Locale.US, "%.2f", it / 100.0) } ?: "",
        )
    }
    var balanceText by remember(account.id) {
        mutableStateOf(String.format(Locale.US, "%.2f", account.balanceCents / 100.0))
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
                .onFailure { importError = it.message ?: "Unsupported file format" }
        }
    }

    val filePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        importError = null
        importPreview = null
        isPreviewing = true
        scope.launch {
            val loaded = withContext(Dispatchers.IO) {
                runCatching {
                    val displayName = context.contentResolver.query(
                        uri,
                        arrayOf(OpenableColumns.DISPLAY_NAME),
                        null,
                        null,
                        null,
                    )?.use { c -> if (c.moveToFirst()) c.getString(0) else null }
                        ?: uri.lastPathSegment?.substringAfterLast('/')
                        ?: "import.csv"

                    val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                        ?: error("Document provider returned an empty stream")
                    if (bytes.isEmpty()) error("Selected file is empty")
                    displayName to bytes
                }
            }
            loaded.onFailure { e ->
                isPreviewing = false
                importError = "Could not read file: ${e.message ?: e.javaClass.simpleName}"
            }.onSuccess { (displayName, bytes) ->
                rawFileBytes = bytes
                pendingFileName = displayName
                runPreview(bytes, displayName, onlyBeforeExisting)
            }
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

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = "Edit Account",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
            )

            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Account Name") },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
            )

            Text("Account Type", style = MaterialTheme.typography.labelLarge)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(kinds) { kind ->
                    FilterChip(
                        selected = selectedKind == kind,
                        onClick = { selectedKind = kind },
                        label = { Text(accountKindLabel(kind)) },
                    )
                }
            }

            Text("Tile Color", style = MaterialTheme.typography.labelLarge)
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
                                contentDescription = "Selected",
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
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Initial Amount (${account.currency})") },
                placeholder = { Text("0.00") },
                supportingText = { Text("Starting balance before any records (no Saldokorrektur created)") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
            )

            if (isManualAccount) {
                OutlinedTextField(
                    value = balanceText,
                    onValueChange = { balanceText = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Adjust Current Balance (${account.currency})") },
                    supportingText = { Text("Optional: inserts a balance adjustment booking to match this total") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                )
            }

            OutlinedTextField(
                value = note,
                onValueChange = { note = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Note") },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Include in Totals & Stats", style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                    Text(
                        text = "Turn off to exclude this account from totals, cash flow & statistics",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(checked = includeInTotal, onCheckedChange = { includeInTotal = it })
            }

            Button(
                onClick = {
                    val parsedOpening = openingBalanceText.trim().replace(',', '.').toDoubleOrNull()?.let { (it * 100.0).roundToLong() }
                    val newOpeningCents = if (parsedOpening != null && parsedOpening != account.openingBalanceCents) {
                        parsedOpening
                    } else {
                        null
                    }
                    val targetCents = if (isManualAccount) {
                        val parsed = balanceText.replace(',', '.').toDoubleOrNull()
                        val cents = parsed?.let { (it * 100.0).roundToLong() }
                        if (cents != null && cents != account.balanceCents) cents else null
                    } else {
                        null
                    }
                    onSave(account.id, name, selectedKind, selectedColor, includeInTotal, note, newOpeningCents, targetCents)
                    onDismiss()
                },
                enabled = name.isNotBlank(),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
                shape = RoundedCornerShape(12.dp),
            ) {
                Text("Save Changes", fontWeight = FontWeight.Bold)
            }

            if (onOpenPortfolio != null && (selectedKind == AccountKind.TIME_DEPOSIT || selectedKind == AccountKind.BROKERAGE)) {
                OutlinedButton(
                    onClick = {
                        onDismiss()
                        onOpenPortfolio(account)
                    },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                ) {
                    Text("Track ETFs & Stocks (Live Prices)", fontWeight = FontWeight.SemiBold, color = WalletEmerald)
                }
            }

            HorizontalDivider()

            // CSV / CAMT / MT940 Import into this account
            Text("Import Transactions", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            earliestExistingDate?.let { cutoff ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Only import before $cutoff",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium,
                        )
                        Text(
                            text = "Skips CSV rows overlapping with synced PSD2 dates",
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
                onClick = { filePicker.launch(arrayOf("*/*")) },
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
                Text("Import CSV / CAMT / MT940 File")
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
                            text = pendingFileName ?: "Import Preview",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = "${prev.newBookings} new · ${prev.duplicatesSkippedOrEnriched} duplicates · ${prev.totalRows} total rows",
                            style = MaterialTheme.typography.bodySmall,
                        )
                        if (prev.dateRangeStart != null && prev.dateRangeEnd != null) {
                            Text(
                                text = "Period: ${prev.dateRangeStart} → ${prev.dateRangeEnd}",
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
                            Text(if (isImporting) "Importing..." else "Import ${prev.newBookings} Transactions")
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
                        Text("Reopen Account", fontWeight = FontWeight.SemiBold)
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
                        Text("Close Account")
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
                    Text("Delete")
                }
            }

            Spacer(Modifier.height(16.dp))
        }
    }

    if (confirmArchive) {
        AlertDialog(
            onDismissRequest = { confirmArchive = false },
            title = { Text("Close Account?") },
            text = { Text("\"${account.name}\" will be archived and hidden from your active accounts list, while keeping its historical records.") },
            dismissButton = { TextButton(onClick = { confirmArchive = false }) { Text("Cancel") } },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmArchive = false
                        onArchive(account.id)
                        onDismiss()
                    },
                ) { Text("Close Account", color = WalletAmber) }
            },
        )
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete Account Permanently?") },
            text = { Text("This permanently deletes \"${account.name}\" and all its transactions from your encrypted vault.") },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmDelete = false
                        onDelete(account.id)
                        onDismiss()
                    },
                ) { Text("Delete", color = WalletExpenseRed) }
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
                Column {
                    Text(
                        text = "All Accounts",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = "${activeAccounts.size} active · ${archivedAccounts.size} closed",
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
                    Text("+ Add Account")
                }
            }

            if (activeAccounts.isNotEmpty()) {
                Text(
                    text = "Active (${activeAccounts.size})",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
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
                                    contentDescription = "Move up",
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
                                    contentDescription = "Move down",
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        }
                    }
                }
            }

            HorizontalDivider()
            Text(
                text = "Closed / Archived (${archivedAccounts.size})",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (archivedAccounts.isNotEmpty()) {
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
                                Text("Reopen", color = WalletEmerald, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            } else {
                Text(
                    text = "No closed accounts.",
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
                        text = "Possible Duplicates (${duplicates.size})",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = "Merging keeps the bank record and preserves your CSV category, note & tags.",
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
                    Text("Merge All (${duplicates.size})", fontWeight = FontWeight.Bold)
                }
            }

            if (duplicates.isEmpty()) {
                Text(
                    text = "No duplicate bookings detected.",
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
                                text = "CSV:  ${dup.imported.bookingDate} · ${dup.imported.counterparty.ifBlank { dup.imported.purpose }}" +
                                    if (dup.imported.categoryName.isNotBlank()) " (${dup.imported.categoryName})" else "",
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
                                    Text("Keep Both")
                                }
                                Button(
                                    onClick = { onMerge(dup) },
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Text("Merge")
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
    val text = raw.toString(Charsets.UTF_8)
    val records = de.girocrab.wallet.model.WalletCategoryCatalog.splitCsvRecords(text)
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
    return out.joinToString("\n").toByteArray(Charsets.UTF_8)
}
