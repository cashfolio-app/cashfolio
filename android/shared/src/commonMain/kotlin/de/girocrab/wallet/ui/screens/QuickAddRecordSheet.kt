package de.girocrab.wallet.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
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
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import de.girocrab.wallet.core.Account
import de.girocrab.wallet.core.Category
import de.girocrab.wallet.core.Tag
import de.girocrab.wallet.model.RecordType
import de.girocrab.wallet.model.label
import de.girocrab.wallet.platform.SystemBackHandler
import de.girocrab.wallet.platform.minusDays
import de.girocrab.wallet.platform.toUtcMillis
import de.girocrab.wallet.platform.today
import de.girocrab.wallet.platform.tr
import de.girocrab.wallet.platform.utcMillisToDate
import de.girocrab.wallet.ui.components.DiscardChanges
import de.girocrab.wallet.ui.components.WalletSegmentedToggle
import de.girocrab.wallet.ui.components.accountKindIcon
import de.girocrab.wallet.ui.components.accountKindLabel
import de.girocrab.wallet.ui.components.accountTileColor
import de.girocrab.wallet.ui.components.categoryIcon
import de.girocrab.wallet.ui.components.formatMoney
import de.girocrab.wallet.ui.components.formatShortDate
import de.girocrab.wallet.ui.components.parseHexColor
import de.girocrab.wallet.ui.theme.WalletEmerald
import de.girocrab.wallet.ui.theme.WalletExpenseRed
import de.girocrab.wallet.ui.theme.WalletIncomeGreen
import de.girocrab.wallet.ui.theme.WalletTransferBlue
import kotlin.math.roundToLong
import kotlinx.datetime.LocalDate

private enum class AccountPickerTarget { FROM, TO }

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun QuickAddRecordSheet(
    accounts: List<Account>,
    allAccounts: List<Account> = accounts,
    manualAccountIds: Set<Long> = accounts.map { it.id }.toSet(),
    categories: List<Category>,
    tags: List<Tag>,
    recentPayees: List<String>,
    categoryByPayee: Map<String, Long> = emptyMap(),
    defaultAccountId: Long?,
    currency: String,
    privacyMode: Boolean,
    onDismiss: () -> Unit,
    onCreateAccountClick: () -> Unit,
    onCreateTag: (name: String, onCreated: (Long) -> Unit) -> Unit,
    onSave: (
        type: RecordType,
        accountId: Long,
        toAccountId: Long?,
        amountCents: Long,
        categoryId: Long?,
        counterparty: String,
        purpose: String,
        note: String,
        date: String,
        tagIds: List<Long>,
        checked: Boolean,
    ) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var type by remember { mutableStateOf(RecordType.EXPENSE) }
    var amountText by remember { mutableStateOf("") }
    var fromAccountId by remember(accounts, allAccounts) {
        mutableStateOf(defaultAccountId ?: accounts.firstOrNull()?.id ?: allAccounts.firstOrNull()?.id ?: 0L)
    }
    var toAccountId by remember(allAccounts, fromAccountId) {
        mutableStateOf(allAccounts.firstOrNull { it.id != fromAccountId }?.id)
    }
    var selectedCategoryId by remember { mutableStateOf<Long?>(null) }
    var categoryChosen by remember { mutableStateOf(false) }
    var showCategoryPicker by remember { mutableStateOf(false) }
    var showAllLabels by remember { mutableStateOf(false) }
    var counterparty by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    var selectedTagIds by remember { mutableStateOf<Set<Long>>(emptySet()) }
    var showNewTagInput by remember { mutableStateOf(false) }
    var newTagName by remember { mutableStateOf("") }
    var pickerTarget by remember { mutableStateOf<AccountPickerTarget?>(null) }
    var date by remember { mutableStateOf(today().toString()) }
    var showDatePicker by remember { mutableStateOf(false) }

    // A known payee brings its usual category until the user picks one
    LaunchedEffect(counterparty) {
        if (!categoryChosen) selectedCategoryId = categoryByPayee[counterparty.trim().lowercase()]
    }

    val transferAccounts = if (allAccounts.isNotEmpty()) allAccounts else accounts
    val fromAccount = (if (type == RecordType.TRANSFER) transferAccounts else accounts).firstOrNull { it.id == fromAccountId }
        ?: accounts.firstOrNull()
    val toAccount = transferAccounts.firstOrNull { it.id == toAccountId }
    val transferHasManualSide = (fromAccount?.id in manualAccountIds) || (toAccount?.id in manualAccountIds)
    val transferHasSyncedSide = (fromAccount != null && fromAccount.id !in manualAccountIds) ||
        (toAccount != null && toAccount.id !in manualAccountIds)

    val amountColor = when (type) {
        RecordType.EXPENSE -> WalletExpenseRed
        RecordType.INCOME -> WalletIncomeGreen
        RecordType.TRANSFER -> WalletTransferBlue
    }
    val parsedAmount = remember(amountText) {
        amountText.trim().replace(',', '.').toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
    }
    val amountCents = (parsedAmount * 100.0).roundToLong().coerceAtLeast(0L)
    val canSave = amountCents > 0L && fromAccount != null &&
        (type != RecordType.TRANSFER || (toAccount != null && toAccount.id != fromAccount.id && transferHasManualSide))

    fun doSave() {
        if (!canSave) return
        onSave(
            type,
            fromAccountId,
            if (type == RecordType.TRANSFER) toAccountId else null,
            amountCents,
            if (type == RecordType.TRANSFER) null else selectedCategoryId,
            counterparty,
            "",
            note,
            date,
            selectedTagIds.toList(),
            true,
        )
        onDismiss()
    }

    val changed = amountText.isNotEmpty() || counterparty.isNotBlank() || note.isNotBlank() || selectedTagIds.isNotEmpty()
    var askDiscard by remember { mutableStateOf(false) }
    val close = { if (changed) askDiscard = true else onDismiss() }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        dragHandle = null,
        properties = ModalBottomSheetProperties(shouldDismissOnBackPress = !changed),
    ) {
        DiscardChanges(changed, askDiscard, { askDiscard = it }, onDismiss)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .imePadding(),
        ) {
            Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = close, modifier = Modifier.size(40.dp)) {
                        Icon(Icons.Rounded.Close, contentDescription = tr("Close", "Schließen"))
                    }
                    Spacer(Modifier.width(4.dp))
                    Text(tr("New record", "Neue Buchung"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                }
                Spacer(Modifier.height(6.dp))
                WalletSegmentedToggle(
                    options = RecordType.entries.map { it.label },
                    selectedIndex = type.ordinal,
                    onSelect = { type = RecordType.entries[it] },
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    BasicTextField(
                        value = amountText,
                        onValueChange = { raw ->
                            val cleaned = raw.filter { it.isDigit() || it == '.' || it == ',' }
                            val sepCount = cleaned.count { it == '.' || it == ',' }
                            if (sepCount <= 1) amountText = cleaned
                        },
                        modifier = Modifier.weight(1f),
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        cursorBrush = SolidColor(WalletEmerald),
                        textStyle = TextStyle(
                            color = amountColor,
                            fontSize = 38.sp,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center,
                        ),
                        decorationBox = { inner ->
                            Box(
                                modifier = Modifier.fillMaxWidth(),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (amountText.isEmpty()) {
                                    Text(
                                        text = tr("0.00", "0,00"),
                                        fontSize = 38.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                                    )
                                }
                                inner()
                            }
                        },
                    )
                    Text(
                        text = fromAccount?.currency ?: currency,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            // Scrollable middle body: Account & Category + details
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (accounts.isEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = tr("No manual accounts yet", "Noch kein eigenes Konto"),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                            )
                            Text(
                                text = tr("Synced bank accounts update automatically from your bank. Create a Cash or manual account to record manual entries.", "Verbundene Bankkonten bekommen ihre Buchungen direkt von der Bank. Leg ein Bargeldkonto oder ein eigenes Konto an, um selbst etwas einzutragen."),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            OutlinedButton(
                                onClick = onCreateAccountClick,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(tr("Create Cash / Manual Account", "Konto anlegen"))
                            }
                        }
                    }
                } else if (type == RecordType.TRANSFER) {
                    if (transferAccounts.size < 2) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = tr("Add a 2nd account for transfers", "Für Umbuchungen brauchst du ein zweites Konto"),
                                    style = MaterialTheme.typography.bodySmall,
                                    modifier = Modifier.weight(1f),
                                )
                                TextButton(onClick = onCreateAccountClick) {
                                    Text(tr("+ Add", "+ Hinzufügen"))
                                }
                            }
                        }
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                AccountSelectorCard(
                                    label = tr("From", "Von"),
                                    account = fromAccount,
                                    accountIndex = transferAccounts.indexOfFirst { it.id == fromAccount?.id }.coerceAtLeast(0),
                                    privacyMode = privacyMode,
                                    onClick = { pickerTarget = AccountPickerTarget.FROM },
                                    modifier = Modifier.weight(1f),
                                )
                                IconButton(
                                    onClick = {
                                        val prevFrom = fromAccount?.id ?: fromAccountId
                                        val prevTo = toAccount?.id
                                        if (prevTo != null) {
                                            fromAccountId = prevTo
                                            toAccountId = prevFrom
                                        }
                                    },
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.surfaceVariant),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.SwapHoriz,
                                        contentDescription = tr("Swap accounts", "Konten tauschen"),
                                        tint = WalletTransferBlue,
                                        modifier = Modifier.size(20.dp),
                                    )
                                }
                                AccountSelectorCard(
                                    label = tr("To", "Nach"),
                                    account = toAccount,
                                    accountIndex = transferAccounts.indexOfFirst { it.id == toAccount?.id }.coerceAtLeast(0),
                                    privacyMode = privacyMode,
                                    onClick = { pickerTarget = AccountPickerTarget.TO },
                                    modifier = Modifier.weight(1f),
                                )
                            }
                            if (!transferHasManualSide) {
                                Text(
                                    text = tr("Both accounts sync with your bank, so this transfer will appear by itself. To mark one that is already there, open its record.", "Beide Konten sind mit der Bank verbunden, die Umbuchung erscheint also von selbst. Ist sie schon da, öffne die Buchung und markiere sie als Umbuchung."),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = WalletExpenseRed,
                                )
                            } else if (transferHasSyncedSide) {
                                Text(
                                    text = tr("The synced account gets its record from the bank. Only the other one is added here.", "Beim verbundenen Konto kommt die Buchung von der Bank. Hier wird nur die Gegenbuchung angelegt."),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                } else {
                    val chosenCat = categories.firstOrNull { it.id == selectedCategoryId }
                    val catColor = parseHexColor(chosenCat?.colorHex, WalletEmerald)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(androidx.compose.foundation.layout.IntrinsicSize.Min),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        AccountSelectorCard(
                            label = tr("Account", "Konto"),
                            account = fromAccount,
                            accountIndex = accounts.indexOfFirst { it.id == fromAccountId }.coerceAtLeast(0),
                            privacyMode = privacyMode,
                            onClick = { pickerTarget = AccountPickerTarget.FROM },
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight(),
                        )
                        Surface(
                            onClick = { showCategoryPicker = true },
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight(),
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(horizontal = 10.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(32.dp)
                                        .clip(CircleShape)
                                        .background(catColor),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = categoryIcon(chosenCat?.sfSymbol, chosenCat?.name ?: ""),
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(17.dp),
                                    )
                                }
                                Spacer(Modifier.width(8.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = tr("Category", "Kategorie"),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    Text(
                                        text = chosenCat?.name ?: tr("Choose", "Auswählen"),
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                Icon(
                                    imageVector = Icons.Rounded.KeyboardArrowDown,
                                    contentDescription = tr("Choose category", "Kategorie wählen"),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                    }
                }

                // Payee with quick recent suggestions
                OutlinedTextField(
                    value = counterparty,
                    onValueChange = { counterparty = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(if (type == RecordType.TRANSFER) tr("Title", "Titel") else tr("Payee", "Empfänger/Absender")) },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                )
                val payeeSuggestions = remember(counterparty, recentPayees) {
                    val q = counterparty.trim().lowercase()
                    if (q.isEmpty()) recentPayees.take(5)
                    else recentPayees.filter { it.lowercase().contains(q) && !it.equals(counterparty, ignoreCase = true) }.take(5)
                }
                if (type != RecordType.TRANSFER && payeeSuggestions.isNotEmpty()) {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(payeeSuggestions) { suggestion ->
                            FilterChip(
                                selected = false,
                                onClick = { counterparty = suggestion },
                                label = {
                                    Text(
                                        text = suggestion,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.widthIn(max = 160.dp),
                                    )
                                },
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(tr("Note", "Notiz")) },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                )

                // Quick Date Row: Today | Yesterday | Pick Date
                val todayStr = remember { today().toString() }
                val yesterdayStr = remember { today().minusDays(1).toString() }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    FilterChip(
                        selected = date == todayStr,
                        onClick = { date = todayStr },
                        label = { Text(tr("Today", "Heute")) },
                    )
                    FilterChip(
                        selected = date == yesterdayStr,
                        onClick = { date = yesterdayStr },
                        label = { Text(tr("Yesterday", "Gestern")) },
                    )
                    OutlinedButton(
                        onClick = { showDatePicker = true },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(10.dp),
                    ) {
                        Icon(Icons.Rounded.CalendarMonth, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(if (date == todayStr || date == yesterdayStr) tr("Other day", "Anderer Tag") else formatShortDate(date), maxLines = 1)
                    }
                }

                // Labels / Tags
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        TextButton(onClick = { showAllLabels = !showAllLabels; showNewTagInput = false }) {
                            Text(if (showAllLabels) tr("Done", "Fertig") else if (selectedTagIds.isEmpty()) tr("Add label", "Label hinzufügen") else tr("Change labels", "Labels ändern"))
                        }
                        if (showAllLabels) {
                            TextButton(onClick = { showNewTagInput = !showNewTagInput }) {
                                Text(if (showNewTagInput) tr("Cancel", "Abbrechen") else tr("New label", "Neues Label"))
                            }
                        }
                    }
                    if (showNewTagInput) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            OutlinedTextField(
                                value = newTagName,
                                onValueChange = { newTagName = it },
                                modifier = Modifier.weight(1f),
                                label = { Text(tr("Label name", "Name des Labels")) },
                                singleLine = true,
                                shape = RoundedCornerShape(10.dp),
                            )
                            Button(
                                onClick = {
                                    val nm = newTagName.trim()
                                    if (nm.isNotBlank()) {
                                        onCreateTag(nm) { id -> selectedTagIds = selectedTagIds + id }
                                        newTagName = ""
                                        showNewTagInput = false
                                    }
                                },
                                enabled = newTagName.isNotBlank(),
                            ) { Text(tr("Add", "Hinzufügen")) }
                        }
                    }
                    if (tags.isNotEmpty()) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(0.dp),
                        ) {
                            tags.filter { showAllLabels || it.id in selectedTagIds }.forEach { tag ->
                                val chosen = tag.id in selectedTagIds
                                FilterChip(
                                    selected = chosen,
                                    onClick = {
                                        selectedTagIds = if (chosen) selectedTagIds - tag.id else selectedTagIds + tag.id
                                    },
                                    label = { Text(tag.name) },
                                )
                            }
                        }
                    }
                }

                Spacer(Modifier.height(4.dp))
            }

            // Pinned bottom Save CTA — always visible without scrolling
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .windowInsetsPadding(WindowInsets.navigationBars.only(WindowInsetsSides.Bottom)),
            ) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                Button(
                    onClick = { doSave() },
                    enabled = canSave,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp)
                        .height(50.dp),
                    shape = RoundedCornerShape(14.dp),
                ) {
                    Text(tr("Save", "Speichern"), fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }

    if (showDatePicker) {
        val initialMillis = runCatching {
            LocalDate.parse(date).toUtcMillis()
        }.getOrNull()
        val pickerState = rememberDatePickerState(initialSelectedDateMillis = initialMillis)
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        pickerState.selectedDateMillis?.let { ms ->
                            date = utcMillisToDate(ms)
                                .toString()
                        }
                        showDatePicker = false
                    },
                ) { Text("OK") }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) { Text(tr("Cancel", "Abbrechen")) }
            },
        ) {
            DatePicker(state = pickerState)
        }
    }

    if (showCategoryPicker) {
        CategoryPickerDialog(
            categories = categories,
            selectedId = selectedCategoryId,
            onDismiss = { showCategoryPicker = false },
            onSelect = { catId ->
                selectedCategoryId = catId
                categoryChosen = true
                showCategoryPicker = false
            },
        )
    }

    pickerTarget?.let { target ->
        val pool = if (type == RecordType.TRANSFER) transferAccounts else accounts
        val options = when (target) {
            AccountPickerTarget.FROM -> pool
            AccountPickerTarget.TO -> pool.filter { it.id != fromAccountId }
        }
        val selectedId = if (target == AccountPickerTarget.FROM) fromAccountId else toAccountId
        AccountPickerDialog(
            title = if (target == AccountPickerTarget.FROM) tr("Choose account", "Konto wählen") else tr("To which account?", "Auf welches Konto?"),
            accounts = options,
            selectedId = selectedId,
            privacyMode = privacyMode,
            onDismiss = { pickerTarget = null },
            onSelect = { chosen ->
                if (target == AccountPickerTarget.FROM) {
                    fromAccountId = chosen.id
                    if (toAccountId == chosen.id) {
                        toAccountId = pool.firstOrNull { it.id != chosen.id }?.id
                    }
                } else {
                    toAccountId = chosen.id
                }
                pickerTarget = null
            },
            onCreateAccountClick = {
                pickerTarget = null
                onCreateAccountClick()
            },
        )
    }
}

@Composable
fun AccountSelectorCard(
    label: String,
    account: Account?,
    accountIndex: Int,
    privacyMode: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val accent = if (account != null) accountTileColor(account, accountIndex) else WalletEmerald
    Surface(
        onClick = onClick,
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(accent),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = if (account != null) accountKindIcon(account.kind) else Icons.Rounded.Add,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(18.dp),
                )
            }
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = account?.name ?: tr("Select account", "Konto wählen"),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (account != null) {
                    Text(
                        text = formatMoney(account.balanceCents, account.currency, privacyMode),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Icon(
                imageVector = Icons.Rounded.KeyboardArrowDown,
                contentDescription = tr("Choose account", "Konto wählen"),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

@Composable
internal fun CategoryPickerDialog(
    categories: List<Category>,
    selectedId: Long?,
    title: String = tr("Choose category", "Kategorie wählen"),
    parentsOnly: Boolean = false,
    topLevelOptionLabel: String? = null,
    onDismiss: () -> Unit,
    onSelect: (Long?) -> Unit,
) {
    val visible = remember(categories) {
        categories.filter {
            it.role != de.girocrab.wallet.core.CategoryRole.NEUTRAL &&
                !it.editName.equals("Transfer", ignoreCase = true)
        }
    }
    val topCategories = remember(visible) {
        visible.filter { it.parentId == null }.ifEmpty { visible }
    }
    val subsByParent = remember(visible) {
        visible.filter { it.parentId != null }.groupBy { it.parentId!! }
    }
    var navStack by remember { mutableStateOf<List<Category>>(emptyList()) }
    val activeParent = navStack.lastOrNull()

    fun hasDescendant(catId: Long, targetId: Long?): Boolean {
        if (targetId == null) return false
        if (catId == targetId) return true
        return subsByParent[catId].orEmpty().any { hasDescendant(it.id, targetId) }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        SystemBackHandler(enabled = navStack.isNotEmpty()) { navStack = navStack.dropLast(1) }
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.surface,
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .heightIn(max = 600.dp),
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = if (navStack.isNotEmpty()) 4.dp else 16.dp, end = 6.dp, top = 8.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (navStack.isNotEmpty()) {
                        IconButton(onClick = { navStack = navStack.dropLast(1) }) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = tr("Back", "Zurück"))
                        }
                    }
                    Text(
                        text = activeParent?.label ?: title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, contentDescription = tr("Close", "Schließen"))
                    }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

                val parent = activeParent
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    if (parent == null) {
                        if (topLevelOptionLabel != null) {
                            item(key = "null_option") {
                                Surface(
                                    onClick = { onSelect(null) },
                                    shape = RoundedCornerShape(12.dp),
                                    color = if (selectedId == null) MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.5f) else Color.Transparent,
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 10.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(34.dp)
                                                .clip(CircleShape)
                                                .background(MaterialTheme.colorScheme.outlineVariant),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Icon(
                                                imageVector = categoryIcon("", topLevelOptionLabel),
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.size(18.dp),
                                            )
                                        }
                                        Spacer(Modifier.width(12.dp))
                                        Text(
                                            text = topLevelOptionLabel,
                                            style = MaterialTheme.typography.bodyLarge,
                                            fontWeight = FontWeight.Medium,
                                        )
                                    }
                                }
                            }
                        }
                        items(topCategories, key = { it.id }) { cat ->
                            val subs = if (parentsOnly) emptyList() else subsByParent[cat.id].orEmpty()
                            val isSelected = hasDescendant(cat.id, selectedId)
                            val c = parseHexColor(cat.colorHex)
                            Surface(
                                onClick = {
                                    if (subs.isNotEmpty()) navStack = navStack + cat else onSelect(cat.id)
                                },
                                shape = RoundedCornerShape(12.dp),
                                color = if (isSelected) c.copy(alpha = 0.14f) else Color.Transparent,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 10.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(34.dp)
                                            .clip(CircleShape)
                                            .background(c),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(
                                            imageVector = categoryIcon(cat.sfSymbol, cat.editName.ifBlank { cat.name }),
                                            contentDescription = null,
                                            tint = Color.White,
                                            modifier = Modifier.size(18.dp),
                                        )
                                    }
                                    Spacer(Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = cat.label,
                                            style = MaterialTheme.typography.bodyLarge,
                                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        if (subs.isNotEmpty()) {
                                            Text(
                                                text = tr("${subs.size} subcategor${if (subs.size == 1) "y" else "ies"}", "${subs.size} ${if (subs.size == 1) "Unterkategorie" else "Unterkategorien"}"),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                    }
                                    if (subs.isNotEmpty()) {
                                        Icon(
                                            Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(20.dp),
                                        )
                                    }
                                }
                            }
                        }
                    } else {
                        val subs = subsByParent[parent.id].orEmpty()
                        val c = parseHexColor(parent.colorHex)
                        val parentLabel = parent.label
                        item(key = "self_${parent.id}") {
                            val isSelected = selectedId == parent.id
                            Surface(
                                onClick = { onSelect(parent.id) },
                                shape = RoundedCornerShape(12.dp),
                                color = if (isSelected) c.copy(alpha = 0.14f) else Color.Transparent,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 10.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(34.dp)
                                            .clip(CircleShape)
                                            .background(c.copy(alpha = if (isSelected) 1f else 0.18f)),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(
                                            imageVector = categoryIcon(parent.sfSymbol, parentLabel),
                                            contentDescription = null,
                                            tint = if (isSelected) Color.White else c,
                                            modifier = Modifier.size(18.dp),
                                        )
                                    }
                                    Spacer(Modifier.width(12.dp))
                                    Text(
                                        text = tr("$parentLabel in general", "$parentLabel allgemein"),
                                        style = MaterialTheme.typography.bodyLarge,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                        items(subs, key = { it.id }) { cat ->
                            val grandSubs = subsByParent[cat.id].orEmpty()
                            val isSelected = hasDescendant(cat.id, selectedId)
                            val label = cat.label
                            Surface(
                                onClick = {
                                    if (grandSubs.isNotEmpty()) navStack = navStack + cat else onSelect(cat.id)
                                },
                                shape = RoundedCornerShape(12.dp),
                                color = if (isSelected) c.copy(alpha = 0.14f) else Color.Transparent,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 10.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(34.dp)
                                            .clip(CircleShape)
                                            .background(c.copy(alpha = if (isSelected) 1f else 0.18f)),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(
                                            imageVector = categoryIcon(cat.sfSymbol, label),
                                            contentDescription = null,
                                            tint = if (isSelected) Color.White else c,
                                            modifier = Modifier.size(18.dp),
                                        )
                                    }
                                    Spacer(Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = label,
                                            style = MaterialTheme.typography.bodyLarge,
                                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        if (grandSubs.isNotEmpty()) {
                                            Text(
                                                text = tr("${grandSubs.size} subcategor${if (grandSubs.size == 1) "y" else "ies"}", "${grandSubs.size} ${if (grandSubs.size == 1) "Unterkategorie" else "Unterkategorien"}"),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                    }
                                    if (grandSubs.isNotEmpty()) {
                                        Icon(
                                            Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(20.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun MultiCategoryPickerDialog(
    categories: List<Category>,
    selectedIds: Set<Long>,
    title: String = tr("Categories", "Kategorien"),
    onDismiss: () -> Unit,
    onChangeSelection: (Set<Long>) -> Unit,
) {
    val visible = remember(categories) {
        categories.filter {
            it.role != de.girocrab.wallet.core.CategoryRole.NEUTRAL &&
                !it.editName.equals("Transfer", ignoreCase = true)
        }
    }
    val topCategories = remember(visible) {
        visible.filter { it.parentId == null }.ifEmpty { visible }
    }
    val subsByParent = remember(visible) {
        visible.filter { it.parentId != null }.groupBy { it.parentId!! }
    }
    var navStack by remember { mutableStateOf<List<Category>>(emptyList()) }
    val activeParent = navStack.lastOrNull()

    fun subtreeIds(rootId: Long): Set<Long> {
        val res = mutableSetOf(rootId)
        val q = ArrayDeque<Long>()
        q.add(rootId)
        while (q.isNotEmpty()) {
            val cur = q.removeFirst()
            subsByParent[cur].orEmpty().forEach { ch ->
                if (res.add(ch.id)) q.add(ch.id)
            }
        }
        return res
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        SystemBackHandler(enabled = navStack.isNotEmpty()) { navStack = navStack.dropLast(1) }
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.surface,
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .heightIn(max = 600.dp),
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = if (navStack.isNotEmpty()) 4.dp else 16.dp, end = 6.dp, top = 8.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (navStack.isNotEmpty()) {
                        IconButton(onClick = { navStack = navStack.dropLast(1) }) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = tr("Back", "Zurück"))
                        }
                    }
                    Text(
                        text = activeParent?.label ?: title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = { onChangeSelection(emptySet()) }) {
                        Text(tr("All", "Alle"))
                    }
                    TextButton(onClick = onDismiss) {
                        Text(tr("Done", "Fertig"), fontWeight = FontWeight.Bold)
                    }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

                val parent = activeParent
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    if (parent == null) {
                        items(topCategories, key = { it.id }) { cat ->
                            val subs = subsByParent[cat.id].orEmpty()
                            val subIds = subtreeIds(cat.id)
                            val isChecked = subIds.any { it in selectedIds }
                            val c = parseHexColor(cat.colorHex)
                            val label = cat.label
                            Surface(
                                onClick = {
                                    if (subs.isNotEmpty()) {
                                        navStack = navStack + cat
                                    } else {
                                        onChangeSelection(if (isChecked) selectedIds - subIds else selectedIds + subIds)
                                    }
                                },
                                shape = RoundedCornerShape(12.dp),
                                color = if (isChecked) c.copy(alpha = 0.14f) else Color.Transparent,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 6.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Checkbox(
                                        checked = isChecked,
                                        onCheckedChange = { checked ->
                                            onChangeSelection(if (checked) selectedIds + subIds else selectedIds - subIds)
                                        },
                                    )
                                    Box(
                                        modifier = Modifier
                                            .size(34.dp)
                                            .clip(CircleShape)
                                            .background(c),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(
                                            imageVector = categoryIcon(cat.sfSymbol, label),
                                            contentDescription = null,
                                            tint = Color.White,
                                            modifier = Modifier.size(18.dp),
                                        )
                                    }
                                    Spacer(Modifier.width(10.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = label,
                                            style = MaterialTheme.typography.bodyLarge,
                                            fontWeight = if (isChecked) FontWeight.Bold else FontWeight.Medium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        if (subs.isNotEmpty()) {
                                            val chosenSubs = subs.count { it.id in selectedIds }
                                            Text(
                                                text = if (chosenSubs > 0) tr("$chosenSubs/${subs.size} selected", "$chosenSubs von ${subs.size} ausgewählt") else tr("${subs.size} subcategor${if (subs.size == 1) "y" else "ies"}", "${subs.size} ${if (subs.size == 1) "Unterkategorie" else "Unterkategorien"}"),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                    }
                                    if (subs.isNotEmpty()) {
                                        Icon(
                                            Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(20.dp),
                                        )
                                    }
                                }
                            }
                        }
                    } else {
                        val subs = subsByParent[parent.id].orEmpty()
                        val c = parseHexColor(parent.colorHex)
                        val parentLabel = parent.label
                        item(key = "self_${parent.id}") {
                            val isChecked = parent.id in selectedIds
                            Surface(
                                onClick = {
                                    onChangeSelection(if (isChecked) selectedIds - parent.id else selectedIds + parent.id)
                                },
                                shape = RoundedCornerShape(12.dp),
                                color = if (isChecked) c.copy(alpha = 0.14f) else Color.Transparent,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 6.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Checkbox(
                                        checked = isChecked,
                                        onCheckedChange = { checked ->
                                            onChangeSelection(if (checked) selectedIds + parent.id else selectedIds - parent.id)
                                        },
                                    )
                                    Box(
                                        modifier = Modifier
                                            .size(34.dp)
                                            .clip(CircleShape)
                                            .background(c.copy(alpha = if (isChecked) 1f else 0.18f)),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(
                                            imageVector = categoryIcon(parent.sfSymbol, parentLabel),
                                            contentDescription = null,
                                            tint = if (isChecked) Color.White else c,
                                            modifier = Modifier.size(18.dp),
                                        )
                                    }
                                    Spacer(Modifier.width(10.dp))
                                    Text(
                                        text = tr("$parentLabel in general", "$parentLabel allgemein"),
                                        style = MaterialTheme.typography.bodyLarge,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                        items(subs, key = { it.id }) { cat ->
                            val grandSubs = subsByParent[cat.id].orEmpty()
                            val subIds = subtreeIds(cat.id)
                            val isChecked = subIds.any { it in selectedIds }
                            val label = cat.label
                            Surface(
                                onClick = {
                                    if (grandSubs.isNotEmpty()) {
                                        navStack = navStack + cat
                                    } else {
                                        onChangeSelection(if (isChecked) selectedIds - subIds else selectedIds + subIds)
                                    }
                                },
                                shape = RoundedCornerShape(12.dp),
                                color = if (isChecked) c.copy(alpha = 0.14f) else Color.Transparent,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 6.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Checkbox(
                                        checked = isChecked,
                                        onCheckedChange = { checked ->
                                            onChangeSelection(if (checked) selectedIds + subIds else selectedIds - subIds)
                                        },
                                    )
                                    Box(
                                        modifier = Modifier
                                            .size(34.dp)
                                            .clip(CircleShape)
                                            .background(c.copy(alpha = if (isChecked) 1f else 0.18f)),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(
                                            imageVector = categoryIcon(cat.sfSymbol, label),
                                            contentDescription = null,
                                            tint = if (isChecked) Color.White else c,
                                            modifier = Modifier.size(18.dp),
                                        )
                                    }
                                    Spacer(Modifier.width(10.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = label,
                                            style = MaterialTheme.typography.bodyLarge,
                                            fontWeight = if (isChecked) FontWeight.SemiBold else FontWeight.Normal,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        if (grandSubs.isNotEmpty()) {
                                            Text(
                                                text = tr("${grandSubs.size} subcategor${if (grandSubs.size == 1) "y" else "ies"}", "${grandSubs.size} ${if (grandSubs.size == 1) "Unterkategorie" else "Unterkategorien"}"),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                    }
                                    if (grandSubs.isNotEmpty()) {
                                        Icon(
                                            Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(20.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun MultiAccountPickerDialog(
    title: String = tr("Accounts", "Konten"),
    accounts: List<Account>,
    selectedIds: Set<Long>,
    privacyMode: Boolean = false,
    onDismiss: () -> Unit,
    onChangeSelection: (Set<Long>) -> Unit,
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.surface,
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .heightIn(max = 560.dp),
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 6.dp, top = 8.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = { onChangeSelection(emptySet()) }) {
                        Text(tr("All", "Alle"))
                    }
                    TextButton(onClick = onDismiss) {
                        Text(tr("Done", "Fertig"), fontWeight = FontWeight.Bold)
                    }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    itemsIndexed(accounts, key = { _, acc -> acc.id }) { idx, acc ->
                        val isChecked = acc.id in selectedIds
                        val isClosed = acc.archivedUnix != null
                        val color = if (isClosed) MaterialTheme.colorScheme.outline else accountTileColor(acc, idx)
                        Surface(
                            onClick = {
                                onChangeSelection(if (isChecked) selectedIds - acc.id else selectedIds + acc.id)
                            },
                            shape = RoundedCornerShape(12.dp),
                            color = if (isChecked) color.copy(alpha = 0.14f) else Color.Transparent,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 6.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Checkbox(
                                    checked = isChecked,
                                    onCheckedChange = { checked ->
                                        onChangeSelection(if (checked) selectedIds + acc.id else selectedIds - acc.id)
                                    },
                                )
                                Box(
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clip(CircleShape)
                                        .background(color),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = accountKindIcon(acc.kind),
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                                Spacer(Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = acc.name,
                                        style = MaterialTheme.typography.bodyLarge,
                                        fontWeight = if (isChecked) FontWeight.Bold else FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = if (isClosed) tr("${accountKindLabel(acc.kind)} · Closed", "${accountKindLabel(acc.kind)} · Geschlossen") else accountKindLabel(acc.kind),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Text(
                                    text = formatMoney(acc.balanceCents, acc.currency, privacyMode),
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun AccountPickerDialog(
    title: String,
    accounts: List<Account>,
    selectedId: Long?,
    privacyMode: Boolean,
    subtitle: String? = null,
    onDismiss: () -> Unit,
    onSelect: (Account) -> Unit,
    onCreateAccountClick: (() -> Unit)? = null,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 320.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    itemsIndexed(accounts, key = { _, acc -> acc.id }) { idx, acc ->
                        val isSelected = acc.id == selectedId
                        val isClosed = acc.archivedUnix != null
                        val color = if (isClosed) MaterialTheme.colorScheme.outline else accountTileColor(acc, idx)
                        Surface(
                            onClick = { onSelect(acc) },
                            shape = RoundedCornerShape(12.dp),
                            color = if (isSelected) color.copy(alpha = 0.14f) else Color.Transparent,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 10.dp, vertical = 10.dp),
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
                                        imageVector = accountKindIcon(acc.kind),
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
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = if (isClosed) tr("${accountKindLabel(acc.kind)} · Closed", "${accountKindLabel(acc.kind)} · Geschlossen") else accountKindLabel(acc.kind),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Text(
                                    text = formatMoney(acc.balanceCents, acc.currency, privacyMode),
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                        }
                    }
                }
            }
        },
        dismissButton = if (onCreateAccountClick != null) {
            {
                TextButton(onClick = onCreateAccountClick) {
                    Text(tr("+ New account", "+ Neues Konto"))
                }
            }
        } else {
            null
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(tr("Close", "Schließen"))
            }
        },
    )
}
