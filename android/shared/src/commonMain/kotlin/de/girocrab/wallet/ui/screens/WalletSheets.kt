package de.girocrab.wallet.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Category
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Label
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ModalBottomSheetProperties
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import de.girocrab.wallet.core.Account
import de.girocrab.wallet.core.AccountKind
import de.girocrab.wallet.core.Booking
import de.girocrab.wallet.core.Category
import de.girocrab.wallet.core.MoneyMoneyImportPreview
import de.girocrab.wallet.core.RecurrenceInterval
import de.girocrab.wallet.core.Tag
import de.girocrab.wallet.core.TransactionSplit
import de.girocrab.wallet.core.TransactionSplitInput
import de.girocrab.wallet.investments.PortfolioTrade
import de.girocrab.wallet.model.BudgetPeriod
import de.girocrab.wallet.model.RecordType
import de.girocrab.wallet.model.SplitTransferLink
import de.girocrab.wallet.model.SplitTransferSpec
import de.girocrab.wallet.model.TransferLink
import de.girocrab.wallet.model.WalletBudgetStatus
import de.girocrab.wallet.model.WalletUiState
import de.girocrab.wallet.model.label
import de.girocrab.wallet.model.pathLabel
import de.girocrab.wallet.model.recordLabel
import de.girocrab.wallet.platform.formatNumber
import de.girocrab.wallet.platform.formatShares
import de.girocrab.wallet.platform.privacyScreenSubtitle
import de.girocrab.wallet.platform.privacyScreenTitle
import de.girocrab.wallet.platform.rememberFilePicker
import de.girocrab.wallet.platform.rememberFileSaver
import de.girocrab.wallet.platform.toCentsOrNull
import de.girocrab.wallet.platform.toUtcMillis
import de.girocrab.wallet.platform.today
import de.girocrab.wallet.platform.tr
import de.girocrab.wallet.platform.utcMillisToDate
import de.girocrab.wallet.ui.components.DiscardChanges
import de.girocrab.wallet.ui.components.Switch
import de.girocrab.wallet.ui.components.WalletSegmentedToggle
import de.girocrab.wallet.ui.components.accountKindLabel
import de.girocrab.wallet.ui.components.categoryIcon
import de.girocrab.wallet.ui.components.formatDateWithYear
import de.girocrab.wallet.ui.components.formatMoney
import de.girocrab.wallet.ui.components.formatShortDate
import de.girocrab.wallet.ui.components.parseHexColor
import de.girocrab.wallet.ui.theme.WalletEmerald
import de.girocrab.wallet.ui.theme.WalletExpenseRed
import de.girocrab.wallet.ui.theme.WalletIncomeGreen
import de.girocrab.wallet.ui.theme.WalletTransferBlue
import kotlin.math.abs
import kotlin.math.roundToLong
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDate
import kotlinx.datetime.Month

/**
 * The amounts of a split record: the first part takes what the typed ones leave over, so they always add up.
 * Null while an amount is missing or nothing is left for the first part.
 */
internal fun splitAmounts(totalCents: Long, typed: List<String>): List<Long>? {
    val amounts = typed.map { text -> text.toCentsOrNull()?.takeIf { it > 0L } ?: return null }
    val rest = totalCents - amounts.sum()
    return if (amounts.isEmpty() || rest <= 0L) null else listOf(rest) + amounts
}

private data class EditableSplitPart(
    val uuid: String? = null,
    val categoryId: Long? = null,
    val transferAccountId: Long? = null,
    val amountText: String = "",
    val note: String = "",
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun RecordDetailSheet(
    booking: Booking,
    isManualAccount: Boolean,
    allAccounts: List<Account> = emptyList(),
    manualAccounts: List<Account> = emptyList(),
    transferLink: TransferLink? = null,
    splitTransferLinks: List<SplitTransferLink> = emptyList(),
    linkedTrade: PortfolioTrade? = null,
    categories: List<Category>,
    tags: List<Tag>,
    privacyMode: Boolean,
    onDismiss: () -> Unit,
    onOpenPortfolio: (() -> Unit)? = null,
    onCreateTag: (name: String, onCreated: (Long) -> Unit) -> Unit,
    onLoadSplits: suspend (Long) -> List<TransactionSplit>,
    onSaveFull: (
        newSignedAmountCents: Long,
        newDate: String,
        newCategoryId: Long?,
        newCounterparty: String,
        newPurpose: String,
        newNote: String,
        newTagIds: List<Long>,
        newChecked: Boolean,
        splits: List<TransactionSplitInput>?,
        splitTransfers: List<SplitTransferSpec>,
    ) -> Unit,
    onSaveTransfer: (
        newFromAccountId: Long,
        newToAccountId: Long,
        absAmountCents: Long,
        newDate: String,
        newLabel: String,
        newPurpose: String,
        newNote: String,
        newTagIds: List<Long>,
        newChecked: Boolean,
    ) -> Unit = { _, _, _, _, _, _, _, _, _ -> },
    onMarkRecurring: (RecurrenceInterval) -> Unit,
    onDuplicate: () -> Unit,
    onDelete: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val manualAccountIds = remember(manualAccounts) { manualAccounts.map { it.id }.toSet() }
    val isSavedTransfer = remember(booking.id, booking.splitCount, transferLink, categories) {
        booking.splitCount == 0u && (
            transferLink != null ||
                categories.firstOrNull { it.id == booking.categoryId }?.role == de.girocrab.wallet.core.CategoryRole.NEUTRAL ||
                booking.counterparty.startsWith("Transfer → ") ||
                booking.counterparty.startsWith("Transfer ← ")
            )
    }
    // Bank-synced records can be turned into a transfer; amount and own account stay as the bank sent them
    var markAsTransfer by remember(booking.id, isSavedTransfer) { mutableStateOf(isSavedTransfer) }
    val otherLegId = transferLink?.let { if (it.outAccountId == booking.accountId) it.inAccountId else it.outAccountId }
    // A created manual counterpart has to be deleted first, so it is never left behind or removed unasked
    val canSwitchTransfer = linkedTrade == null && (!isSavedTransfer || !isManualAccount) && otherLegId !in manualAccountIds
    val isTransfer = if (canSwitchTransfer) markAsTransfer else isSavedTransfer
    val initialFromId = remember(booking.id, transferLink, allAccounts) {
        when {
            transferLink != null -> transferLink.outAccountId
            booking.amountCents < 0L -> booking.accountId
            else -> {
                val hint = booking.counterparty.removePrefix("Transfer ← ").substringBefore(" · ").trim()
                allAccounts.firstOrNull { hint.isNotBlank() && it.name.equals(hint, ignoreCase = true) && it.id != booking.accountId }?.id
                    ?: 0L
            }
        }
    }
    val initialToId = remember(booking.id, transferLink, allAccounts) {
        when {
            transferLink != null -> transferLink.inAccountId
            booking.amountCents >= 0L -> booking.accountId
            else -> {
                val hint = booking.counterparty.removePrefix("Transfer → ").substringBefore(" · ").trim()
                allAccounts.firstOrNull { hint.isNotBlank() && it.name.equals(hint, ignoreCase = true) && it.id != booking.accountId }?.id
                    ?: 0L
            }
        }
    }

    var transferFromId by remember(booking.id) { mutableStateOf(initialFromId) }
    var transferToId by remember(booking.id) { mutableStateOf(initialToId) }
    var transferPickerForFrom by remember { mutableStateOf<Boolean?>(null) }

    var isExpense by remember(booking.id) { mutableStateOf(booking.amountCents < 0L) }
    var amountText by remember(booking.id) {
        mutableStateOf(formatNumber(abs(booking.amountCents) / 100.0, 2))
    }
    var dateText by remember(booking.id) { mutableStateOf(booking.bookingDate.take(10)) }
    var selectedCategoryId by remember(booking.id) { mutableStateOf(booking.categoryId) }
    var counterpartyText by remember(booking.id) { mutableStateOf(recordLabel(booking.counterparty)) }
    var purposeText by remember(booking.id) { mutableStateOf(recordLabel(booking.purpose)) }
    var noteText by remember(booking.id) { mutableStateOf(booking.note) }
    var selectedTagIds by remember(booking.id) { mutableStateOf(booking.tags.map { it.id }.toSet()) }
    // Saving confirms the record; the list is the place to undo that
    val checked = true

    var showDatePicker by remember { mutableStateOf(false) }
    var showCategoryPicker by remember { mutableStateOf(false) }
    var showNewTagInput by remember { mutableStateOf(false) }
    var newTagName by remember { mutableStateOf("") }
    var showRecurringMenu by remember { mutableStateOf(false) }
    var showMore by remember(booking.id) { mutableStateOf(false) }
    var showAllLabels by remember(booking.id) { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }

    // Split transaction editor
    var splitsExpanded by remember(booking.id) { mutableStateOf(booking.splitCount > 0u) }
    var splitParts by remember(booking.id) { mutableStateOf<List<EditableSplitPart>>(emptyList()) }
    var splitPickerIndex by remember { mutableStateOf<Int?>(null) }
    var splitTransferPickerIndex by remember { mutableStateOf<Int?>(null) }
    var savedSplits by remember(booking.id) { mutableStateOf<List<EditableSplitPart>>(emptyList()) }

    LaunchedEffect(booking.id, splitTransferLinks) {
        if (booking.splitCount > 0u) {
            val loaded = onLoadSplits(booking.id)
            val linkByUuid = splitTransferLinks.associateBy { it.splitUuid }
            splitParts = loaded.map { s ->
                val explicitLink = linkByUuid[s.uuid]
                val legacyMatchedAcc = if (explicitLink == null && s.note.startsWith("⇄ ")) {
                    val accName = s.note.removePrefix("⇄ ").trim()
                    manualAccounts.firstOrNull { it.name.equals(accName, ignoreCase = true) }?.id
                } else {
                    null
                }
                val resolvedTransferAcc = explicitLink?.targetAccountId ?: legacyMatchedAcc
                EditableSplitPart(
                    uuid = s.uuid,
                    categoryId = if (resolvedTransferAcc != null) null else s.categoryId,
                    transferAccountId = resolvedTransferAcc,
                    amountText = formatNumber(abs(s.amountCents) / 100.0, 2),
                    note = if (legacyMatchedAcc != null && s.note.startsWith("⇄ ")) "" else s.note,
                )
            }
            savedSplits = splitParts
        }
    }

    val isTradeLocked = linkedTrade != null
    val absAmountCents = ((amountText.replace(',', '.').toDoubleOrNull() ?: 0.0) * 100.0).roundToLong().coerceAtLeast(0L)
    val signedAmountCents = if (isManualAccount && !isTradeLocked) {
        if (isExpense) -absAmountCents else absAmountCents
    } else {
        booking.amountCents
    }
    val headerColor = when {
        isTransfer -> WalletTransferBlue
        signedAmountCents < 0L -> WalletExpenseRed
        else -> WalletIncomeGreen
    }
    val chosenCategory = categories.firstOrNull { it.id == selectedCategoryId }
    val transferHasManual = (transferFromId in manualAccountIds) || (transferToId in manualAccountIds)

    val setType = { type: RecordType ->
        markAsTransfer = type == RecordType.TRANSFER
        if (isManualAccount && type != RecordType.TRANSFER) isExpense = type == RecordType.EXPENSE
        if (type == RecordType.TRANSFER) {
            splitsExpanded = false
        } else if (chosenCategory?.role == de.girocrab.wallet.core.CategoryRole.NEUTRAL) {
            selectedCategoryId = null
        }
    }
    val partCents = splitAmounts(abs(signedAmountCents), splitParts.drop(1).map { it.amountText })
    val canSave = if (isTransfer && !splitsExpanded) {
                            transferFromId != transferToId &&
                                (!isManualAccount || (transferFromId != 0L && transferToId != 0L && transferHasManual)) &&
                                (absAmountCents > 0L || abs(booking.amountCents) > 0L)
                        } else if (splitsExpanded) {
                            partCents != null
                        } else {
                            !isManualAccount || absAmountCents > 0L
                        }
    // Names CashFolio gave are saved in English, so an unchanged field keeps the saved text
    fun toSave(text: String, saved: String) = if (text == recordLabel(saved)) saved else text
    val save = save@{
                            if (isTradeLocked) {
                                onSaveFull(
                                    booking.amountCents,
                                    booking.bookingDate.take(10),
                                    selectedCategoryId,
                                    booking.counterparty,
                                    booking.purpose,
                                    noteText,
                                    selectedTagIds.toList(),
                                    checked,
                                    null,
                                    emptyList(),
                                )
                                onDismiss()
                                return@save
                            }
                            val sign = if (signedAmountCents < 0L) -1L else 1L
                            val finalSplitTransfers = mutableListOf<SplitTransferSpec>()
                            val finalSplits = if (splitsExpanded && partCents != null) {
                                splitParts.mapIndexed { idx, p ->
                                    val cents = partCents[idx] * sign
                                    val tAccId = p.transferAccountId
                                    if (tAccId != null) {
                                        finalSplitTransfers.add(
                                            SplitTransferSpec(
                                                partIndex = idx,
                                                targetAccountId = tAccId,
                                                signedPartCents = cents,
                                                note = p.note,
                                            ),
                                        )
                                        TransactionSplitInput(
                                            uuid = p.uuid,
                                            categoryId = null,
                                            amountCents = cents,
                                            note = p.note,
                                        )
                                    } else {
                                        TransactionSplitInput(
                                            uuid = p.uuid,
                                            categoryId = p.categoryId,
                                            amountCents = cents,
                                            note = p.note,
                                        )
                                    }
                                }
                            } else if (booking.splitCount > 0u && !splitsExpanded) {
                                emptyList()
                            } else {
                                null
                            }
                            if (isTransfer && !splitsExpanded && (allAccounts.size >= 2 || !isManualAccount)) {
                                onSaveTransfer(
                                    transferFromId,
                                    transferToId,
                                    absAmountCents.takeIf { it > 0L } ?: abs(booking.amountCents),
                                    dateText,
                                    toSave(counterpartyText, booking.counterparty),
                                    toSave(purposeText, booking.purpose),
                                    noteText,
                                    selectedTagIds.toList(),
                                    checked,
                                )
                            } else {
                                onSaveFull(
                                    signedAmountCents,
                                    dateText,
                                    selectedCategoryId,
                                    toSave(counterpartyText, booking.counterparty),
                                    toSave(purposeText, booking.purpose),
                                    noteText,
                                    selectedTagIds.toList(),
                                    checked,
                                    finalSplits,
                                    finalSplitTransfers,
                                )
                            }
                            onDismiss()
    }

    val input = listOf(
        isTransfer, transferFromId, transferToId, isExpense, amountText, dateText, selectedCategoryId,
        counterpartyText, purposeText, noteText, selectedTagIds, splitsExpanded,
    )
    val savedInput = remember(booking.id) { input }
    val changed = input != savedInput || splitParts != savedSplits
    var askDiscard by remember { mutableStateOf(false) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        dragHandle = null,
        properties = ModalBottomSheetProperties(shouldDismissOnBackPress = !changed),
    ) {
        DiscardChanges(changed, askDiscard, { askDiscard = it }, onDismiss)
        Column(modifier = Modifier.fillMaxWidth().statusBarsPadding()) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                androidx.compose.material3.IconButton(onClick = { if (changed) askDiscard = true else onDismiss() }) {
                    Icon(Icons.Rounded.Close, contentDescription = tr("Close", "Schließen"))
                }
                Text(
                    text = if (isTradeLocked) tr("ETF trade", "ETF-Order") else tr("Edit record", "Buchung bearbeiten"),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f),
                )
                if (!isTradeLocked) {
                    androidx.compose.material3.IconButton(onClick = { confirmDelete = true }) {
                        Icon(Icons.Rounded.Delete, contentDescription = tr("Delete", "Löschen"), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }

            Column(
                modifier = Modifier
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 18.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Column(modifier = Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = formatMoney(signedAmountCents, booking.currency, privacyMode, showPlus = true),
                        style = MaterialTheme.typography.displaySmall,
                        fontWeight = FontWeight.Bold,
                        color = headerColor,
                    )
                    Text(
                        text = "${formatShortDate(dateText)} · ${booking.accountName}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                if (!isTradeLocked && (canSwitchTransfer || !isSavedTransfer)) {
                    // The bank decides whether money came in or went out; only a manual record can switch that
                    val types = when {
                        booking.splitCount > 0u || splitsExpanded -> if (isManualAccount) listOf(RecordType.EXPENSE, RecordType.INCOME) else emptyList()
                        isManualAccount && allAccounts.size < 2 -> listOf(RecordType.EXPENSE, RecordType.INCOME)
                        isManualAccount -> RecordType.entries
                        else -> listOf(if (booking.amountCents < 0L) RecordType.EXPENSE else RecordType.INCOME, RecordType.TRANSFER)
                    }
                    if (types.isNotEmpty()) {
                        val current = if (isTransfer) RecordType.TRANSFER else if (signedAmountCents < 0L || (isManualAccount && isExpense)) RecordType.EXPENSE else RecordType.INCOME
                        WalletSegmentedToggle(
                            options = types.map { it.label },
                            selectedIndex = types.indexOf(current),
                            onSelect = { setType(types[it]) },
                        )
                    }
                }

                if (isTradeLocked) {
                    val trade = linkedTrade!!
                    val sharesLabel = formatShares(trade.shares)
                    androidx.compose.material3.Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            val side = if (trade.isBuy) tr("BUY", "KAUF") else tr("SELL", "VERKAUF")
                            Text(
                                text = tr("Linked ETF Trade ($side $sharesLabel ${trade.symbol})", "Zugehörige Order ($side $sharesLabel ${trade.symbol})"),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                            )
                            Text(
                                text = tr("Trade date: $dateText · Amount, date & deletion are locked here to keep your portfolio in sync. Manage or delete this trade in Investments & ETFs.", "Datum der Order: $dateText. Betrag und Datum änderst du bei deinen Anlagen, damit beides zusammenpasst. Dort kannst du die Order auch löschen."),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                            )
                            if (onOpenPortfolio != null) {
                                OutlinedButton(
                                    onClick = onOpenPortfolio,
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(10.dp),
                                ) {
                                    Text(tr("Open Investments & ETFs", "Zu deinen Anlagen"))
                                }
                            }
                        }
                    }
                }

                if (isManualAccount && !isTradeLocked) {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.Bottom) {
                        OutlinedTextField(
                            value = amountText,
                            onValueChange = { amountText = it },
                            modifier = Modifier.weight(1f),
                            label = { Text(tr("Amount (${booking.currency})", "Betrag (${booking.currency})")) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                        )
                        OutlinedButton(
                            onClick = { showDatePicker = true },
                            modifier = Modifier.weight(1f).height(56.dp),
                            shape = RoundedCornerShape(12.dp),
                        ) {
                            Icon(Icons.Rounded.CalendarMonth, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(formatShortDate(dateText))
                        }
                    }
                }

                if (isTransfer && (allAccounts.size >= 2 || !isManualAccount)) {
                    val ownIsFrom = booking.amountCents < 0L
                    val fromAcc = allAccounts.firstOrNull { it.id == transferFromId }
                    val toAcc = allAccounts.firstOrNull { it.id == transferToId }
                    if (!isManualAccount) {
                        val other = if (ownIsFrom) toAcc else fromAcc
                        AccountSelectorCard(
                            label = if (ownIsFrom) tr("Moved to", "Umgebucht auf") else tr("Came from", "Umgebucht von"),
                            account = other,
                            accountIndex = allAccounts.indexOfFirst { it.id == other?.id }.coerceAtLeast(0),
                            privacyMode = privacyMode,
                            onClick = { transferPickerForFrom = !ownIsFrom },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    } else Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        AccountSelectorCard(
                            label = tr("From", "Von"),
                            account = fromAcc,
                            accountIndex = allAccounts.indexOfFirst { it.id == fromAcc?.id }.coerceAtLeast(0),
                            privacyMode = privacyMode,
                            onClick = { transferPickerForFrom = true },
                            modifier = Modifier.weight(1f),
                        )
                        androidx.compose.material3.IconButton(
                            onClick = {
                                val prevFrom = transferFromId
                                transferFromId = transferToId
                                transferToId = prevFrom
                            },
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.surfaceVariant),
                        ) {
                            Icon(Icons.Rounded.SwapHoriz, contentDescription = tr("Swap accounts", "Konten tauschen"), tint = WalletTransferBlue, modifier = Modifier.size(20.dp))
                        }
                        AccountSelectorCard(
                            label = tr("To", "Nach"),
                            account = toAcc,
                            accountIndex = allAccounts.indexOfFirst { it.id == toAcc?.id }.coerceAtLeast(0),
                            privacyMode = privacyMode,
                            onClick = { transferPickerForFrom = false },
                            modifier = Modifier.weight(1f),
                        )
                    }
                    if (!isManualAccount) {
                        Text(
                            text = if (canSwitchTransfer) {
                                tr("Pick the other account, or leave it empty if it isn't in CashFolio. ", "Wähl das andere Konto aus oder lass das Feld leer, wenn es nicht in CashFolio ist. ") +
                                    tr("In a synced account, the matching record is linked. In a manual account, it is created.", "Bei verbundenen Konten wird die passende Buchung verknüpft, bei eigenen Konten wird sie angelegt.")
                            } else {
                                tr("To undo this transfer, first delete its record in the manual account.", "Um die Umbuchung aufzuheben, lösch zuerst die Gegenbuchung im eigenen Konto.")
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                } else if (!isTransfer && !splitsExpanded) {
                    val catColor = parseHexColor(chosenCategory?.colorHex, WalletEmerald)
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        androidx.compose.material3.Surface(
                            onClick = { showCategoryPicker = true },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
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
                                        .background(catColor),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = categoryIcon(chosenCategory?.sfSymbol, chosenCategory?.name ?: ""),
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                                Spacer(Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(tr("Category", "Kategorie"), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Text(
                                        text = chosenCategory?.pathLabel ?: tr("Uncategorized", "Ohne Kategorie"),
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                        if (!isTradeLocked && !booking.isPending && abs(signedAmountCents) > 1L) {
                            TextButton(onClick = {
                                splitParts = listOf(EditableSplitPart(categoryId = selectedCategoryId), EditableSplitPart())
                                splitsExpanded = true
                            }) { Text(tr("Split", "Aufteilen")) }
                        }
                    }
                    if (booking.isPending) {
                        Text(
                            text = tr("Not booked by the bank yet. You can split it after that.", "Von der Bank noch nicht gebucht. Danach kannst du sie aufteilen."),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                if (splitsExpanded) {
                    val otherManualAccounts = manualAccounts.filter { it.id != booking.accountId }
                    val typed = splitParts.drop(1).sumOf { it.amountText.toCentsOrNull()?.coerceAtLeast(0L) ?: 0L }
                    val rest = abs(signedAmountCents) - typed
                    val setPart = { idx: Int, part: EditableSplitPart ->
                        splitParts = splitParts.toMutableList().also { it[idx] = part }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(tr("Split", "Aufteilen"), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                        TextButton(onClick = {
                            selectedCategoryId = splitParts.firstOrNull()?.categoryId ?: selectedCategoryId
                            splitsExpanded = false
                            splitParts = emptyList()
                        }) { Text(tr("Undo split", "Nicht aufteilen")) }
                    }
                    splitParts.forEachIndexed { idx, part ->
                        SplitPartRow(
                            part = part,
                            category = categories.firstOrNull { it.id == part.categoryId },
                            transferAccount = manualAccounts.firstOrNull { it.id == part.transferAccountId },
                            canTransfer = otherManualAccounts.isNotEmpty(),
                            currency = booking.currency,
                            rest = if (idx == 0) formatMoney(rest, booking.currency, privacyMode) else null,
                            isError = if (idx == 0) rest <= 0L else part.amountText.isNotBlank() && (part.amountText.toCentsOrNull() ?: 0L) <= 0L,
                            onChange = { setPart(idx, it) },
                            onChoose = { if (part.transferAccountId != null) splitTransferPickerIndex = idx else splitPickerIndex = idx },
                            onChooseAccount = { splitTransferPickerIndex = idx },
                            onRemove = if (idx > 0 && splitParts.size > 2) {
                                { splitParts = splitParts.toMutableList().also { it.removeAt(idx) } }
                            } else {
                                null
                            },
                        )
                    }
                    if (rest <= 0L) {
                        Text(tr("The other parts are more than the record itself", "Die anderen Teile ergeben mehr als die ganze Buchung"), style = MaterialTheme.typography.bodySmall, color = WalletExpenseRed)
                    }
                    TextButton(onClick = { splitParts = splitParts + EditableSplitPart() }) { Text(tr("Add another part", "Weiterer Teil")) }
                }

                if (!isTradeLocked) {
                    OutlinedTextField(
                        value = counterpartyText,
                        onValueChange = { counterpartyText = it },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text(tr("Payee", "Empfänger/Absender")) },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                    )
                }
                OutlinedTextField(
                    value = noteText,
                    onValueChange = { noteText = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(tr("Note", "Notiz")) },
                    maxLines = 3,
                    shape = RoundedCornerShape(12.dp),
                )

                // Labels: the chosen ones, all of them while choosing
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    tags.filter { showAllLabels || it.id in selectedTagIds }.forEach { tag ->
                        val chosen = tag.id in selectedTagIds
                        FilterChip(
                            selected = chosen,
                            onClick = { selectedTagIds = if (chosen) selectedTagIds - tag.id else selectedTagIds + tag.id },
                            label = { Text(tag.name) },
                        )
                    }
                    if (showAllLabels) {
                        TextButton(onClick = { showNewTagInput = !showNewTagInput }) { Text(if (showNewTagInput) tr("Cancel", "Abbrechen") else tr("New label", "Neues Label")) }
                        TextButton(onClick = { showAllLabels = false; showNewTagInput = false }) { Text(tr("Done", "Fertig")) }
                    } else {
                        androidx.compose.material3.AssistChip(
                            onClick = { showAllLabels = true },
                            label = { Text(if (selectedTagIds.isEmpty()) tr("Add label", "Label hinzufügen") else tr("Change labels", "Labels ändern")) },
                        )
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

                if (!isTradeLocked) {
                    TextButton(onClick = { showMore = !showMore }, modifier = Modifier.fillMaxWidth()) {
                        Text(if (showMore) tr("Fewer options", "Weniger Optionen") else tr("More options", "Mehr Optionen"))
                        Icon(
                            if (showMore) Icons.Rounded.KeyboardArrowUp else Icons.Rounded.KeyboardArrowDown,
                            contentDescription = null,
                        )
                    }
                }
                if (showMore) {
                    OutlinedTextField(
                        value = purposeText,
                        onValueChange = { purposeText = it },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text(if (isManualAccount) tr("Description", "Beschreibung") else tr("Description from the bank", "Verwendungszweck")) },
                        maxLines = 4,
                        shape = RoundedCornerShape(12.dp),
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { showRecurringMenu = !showRecurringMenu }) { Text(tr("Repeats", "Wiederholt sich")) }
                        if (isManualAccount) {
                            OutlinedButton(onClick = {
                                onDuplicate()
                                onDismiss()
                            }) { Text(tr("Duplicate", "Duplizieren")) }
                        }
                    }
                if (showRecurringMenu) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(
                            RecurrenceInterval.MONTHLY to tr("Monthly", "Monatlich"),
                            RecurrenceInterval.QUARTERLY to tr("Quarterly", "Vierteljährlich"),
                            RecurrenceInterval.YEARLY to tr("Yearly", "Jährlich"),
                        ).forEach { (interval, lbl) ->
                            FilterChip(
                                selected = false,
                                onClick = {
                                    onMarkRecurring(interval)
                                    showRecurringMenu = false
                                },
                                label = { Text(lbl) },
                            )
                        }
                    }
                }
                }
                Spacer(Modifier.height(2.dp))
            }

            Button(
                onClick = save,
                enabled = canSave,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 12.dp).height(50.dp),
            ) { Text(tr("Save", "Speichern"), fontWeight = FontWeight.SemiBold) }
        }
    }

    transferPickerForFrom?.let { pickingFrom ->
        AccountPickerDialog(
            title = if (pickingFrom) tr("From which account?", "Von welchem Konto?") else tr("To which account?", "Auf welches Konto?"),
            accounts = if (isManualAccount) allAccounts else allAccounts.filter { it.id != booking.accountId },
            selectedId = if (pickingFrom) transferFromId else transferToId,
            privacyMode = privacyMode,
            onDismiss = { transferPickerForFrom = null },
            onSelect = { acc ->
                if (pickingFrom) {
                    if (acc.id == transferToId) transferToId = transferFromId
                    transferFromId = acc.id
                } else {
                    if (acc.id == transferFromId) transferFromId = transferToId
                    transferToId = acc.id
                }
                transferPickerForFrom = null
            },
        )
    }

    if (showCategoryPicker) {
        CategoryPickerDialog(
            categories = categories,
            selectedId = selectedCategoryId,
            onDismiss = { showCategoryPicker = false },
            onSelect = { catId ->
                selectedCategoryId = catId
                showCategoryPicker = false
            },
        )
    }

    splitTransferPickerIndex?.let { idx ->
        val otherManualAccounts = manualAccounts.filter { it.id != booking.accountId }
        AccountPickerDialog(
            title = tr("Transfer this part to", "Diesen Teil umbuchen auf"),
            subtitle = tr("It then counts as neither spending nor income", "Er zählt dann weder als Ausgabe noch als Einnahme"),
            accounts = otherManualAccounts,
            selectedId = splitParts.getOrNull(idx)?.transferAccountId,
            privacyMode = privacyMode,
            onDismiss = { splitTransferPickerIndex = null },
            onSelect = { acc ->
                splitParts = splitParts.toMutableList().also {
                    if (idx in it.indices) it[idx] = it[idx].copy(transferAccountId = acc.id, categoryId = null)
                }
                splitTransferPickerIndex = null
            },
        )
    }

    splitPickerIndex?.let { idx ->
        CategoryPickerDialog(
            categories = categories,
            selectedId = splitParts.getOrNull(idx)?.categoryId,
            onDismiss = { splitPickerIndex = null },
            onSelect = { catId ->
                splitParts = splitParts.toMutableList().also {
                    if (idx in it.indices) it[idx] = it[idx].copy(categoryId = catId)
                }
                splitPickerIndex = null
            },
        )
    }

    if (showDatePicker) {
        val initialMillis = runCatching {
            LocalDate.parse(dateText).toUtcMillis()
        }.getOrNull()
        val pickerState = rememberDatePickerState(initialSelectedDateMillis = initialMillis)
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        pickerState.selectedDateMillis?.let { ms ->
                            dateText = utcMillisToDate(ms)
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

    if (confirmDelete) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text(tr("Delete record?", "Buchung löschen?")) },
            text = { Text(tr("It cannot be brought back.", "Das lässt sich nicht rückgängig machen.")) },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text(tr("Cancel", "Abbrechen")) } },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmDelete = false
                        onDelete()
                        onDismiss()
                    },
                ) { Text(tr("Delete", "Löschen"), color = WalletExpenseRed) }
            },
        )
    }
}

/** One part of a split. The first one shows [rest], what the others leave over, instead of an amount to type. */
@Composable
private fun SplitPartRow(
    part: EditableSplitPart,
    category: Category?,
    transferAccount: Account?,
    canTransfer: Boolean,
    currency: String,
    rest: String?,
    isError: Boolean,
    onChange: (EditableSplitPart) -> Unit,
    onChoose: () -> Unit,
    onChooseAccount: () -> Unit,
    onRemove: (() -> Unit)?,
) {
    var showNote by remember { mutableStateOf(false) }
    val isTransfer = part.transferAccountId != null
    androidx.compose.material3.Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(start = 10.dp, end = 10.dp, top = 10.dp, bottom = 2.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedButton(
                    onClick = onChoose,
                    modifier = Modifier.weight(1.25f).height(52.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp),
                    shape = RoundedCornerShape(10.dp),
                ) {
                    Text(
                        text = when {
                            isTransfer -> tr("To ${transferAccount?.name ?: "account"}", "Auf ${transferAccount?.name ?: "Konto"}")
                            category != null -> category.label
                            else -> tr("Choose category", "Kategorie wählen")
                        },
                        color = if (isTransfer) WalletTransferBlue else MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (rest != null) {
                    Column(modifier = Modifier.weight(0.95f), horizontalAlignment = Alignment.End) {
                        Text(tr("What's left", "Rest"), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(
                            rest,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = if (isError) WalletExpenseRed else MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                        )
                    }
                } else {
                    OutlinedTextField(
                        value = part.amountText,
                        onValueChange = { onChange(part.copy(amountText = it)) },
                        modifier = Modifier.weight(0.95f),
                        label = { Text(tr("Amount", "Betrag"), maxLines = 1) },
                        isError = isError,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        shape = RoundedCornerShape(10.dp),
                    )
                }
            }
            if (showNote || part.note.isNotBlank()) {
                OutlinedTextField(
                    value = part.note,
                    onValueChange = {
                        showNote = true
                        onChange(part.copy(note = it))
                    },
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 4.dp),
                    label = { Text(tr("Note", "Notiz")) },
                    singleLine = true,
                    shape = RoundedCornerShape(10.dp),
                )
            }
            Row {
                if (!showNote && part.note.isBlank()) TextButton(onClick = { showNote = true }) { Text(tr("Add note", "Notiz hinzufügen")) }
                if (isTransfer) {
                    TextButton(onClick = { onChange(part.copy(transferAccountId = null)) }) { Text(tr("No transfer", "Keine Umbuchung")) }
                } else if (canTransfer) {
                    TextButton(onClick = onChooseAccount) { Text(tr("Transfer", "Umbuchung")) }
                }
                if (onRemove != null) TextButton(onClick = onRemove) { Text(tr("Remove", "Entfernen")) }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddAccountSheet(
    onDismiss: () -> Unit,
    onCreate: (name: String, kind: AccountKind, currency: String, openingCents: Long) -> Unit,
    onPreviewCsvImport: suspend (bytes: ByteArray, fileName: String) -> Result<MoneyMoneyImportPreview>,
    onCommitCsvImport: (bytes: ByteArray, fileName: String, customName: String?, onDone: (String) -> Unit) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var tabIndex by remember { mutableIntStateOf(0) } // 0 = Manual, 1 = Import CSV

    // Manual tab state
    var name by remember { mutableStateOf("") }
    var selectedKind by remember { mutableStateOf(AccountKind.CASH) }
    var balanceText by remember { mutableStateOf("0") }
    val kinds = listOf(
        AccountKind.CASH,
        AccountKind.CHECKING,
        AccountKind.SAVINGS,
        AccountKind.CREDIT_CARD,
        AccountKind.TIME_DEPOSIT,
    )

    // CSV import tab state
    var csvBytes by remember { mutableStateOf<ByteArray?>(null) }
    var csvFileName by remember { mutableStateOf<String?>(null) }
    var csvAccountName by remember { mutableStateOf("") }
    var csvPreview by remember { mutableStateOf<MoneyMoneyImportPreview?>(null) }
    var csvError by remember { mutableStateOf<String?>(null) }
    var isPreviewing by remember { mutableStateOf(false) }
    var isImporting by remember { mutableStateOf(false) }

    val csvPicker = rememberFilePicker(
        onPicking = {
            csvError = null
            csvPreview = null
            isPreviewing = true
        },
    ) { picked ->
        scope.launch {
            picked.onFailure { e ->
                isPreviewing = false
                csvError = tr("Could not read file: ${e.message ?: e::class.simpleName}", "Datei konnte nicht gelesen werden: ${e.message ?: e::class.simpleName}")
            }.onSuccess { file ->
                val displayName = file.name
                val bytes = file.bytes
                csvFileName = displayName
                csvBytes = bytes
                val previewRes = onPreviewCsvImport(bytes, displayName)
                isPreviewing = false
                previewRes.onSuccess { prev ->
                    csvPreview = prev
                    if (csvAccountName.isBlank()) {
                        csvAccountName = prev.suggestedAccountName.ifBlank {
                            displayName.substringBeforeLast('.')
                        }
                    }
                }.onFailure { e ->
                    csvError = e.message ?: tr("Unsupported CSV format", "Dieses CSV-Format wird nicht unterstützt")
                }
            }
        }
    }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = tr("Add account", "Konto hinzufügen"),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
            )

            TabRow(selectedTabIndex = tabIndex) {
                Tab(
                    selected = tabIndex == 0,
                    onClick = { tabIndex = 0 },
                    text = { Text(tr("Manual", "Selbst eintragen")) },
                )
                Tab(
                    selected = tabIndex == 1,
                    onClick = { tabIndex = 1 },
                    text = { Text(tr("From a file", "Aus einer Datei")) },
                )
            }

            if (tabIndex == 0) {
                val balanceCents = if (balanceText.isBlank()) 0L else balanceText.toCentsOrNull()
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
                OutlinedTextField(
                    value = balanceText,
                    onValueChange = { balanceText = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(tr("Starting balance (EUR)", "Anfangssaldo (EUR)")) },
                    isError = balanceCents == null,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                )
                Button(
                    onClick = {
                        onCreate(name, selectedKind, "EUR", balanceCents ?: 0L)
                        onDismiss()
                    },
                    enabled = name.isNotBlank() && balanceCents != null,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp),
                    shape = RoundedCornerShape(12.dp),
                ) {
                    Text(tr("Create account", "Konto anlegen"), fontWeight = FontWeight.Bold)
                }
            } else {
                Text(
                    text = tr("Creates the account and its records from a file, for example an export of your bank.", "Legt das Konto samt Buchungen aus einer Datei an, zum Beispiel aus einem Export deiner Bank."),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedButton(
                    onClick = { csvPicker.launch() },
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
                    Text(csvFileName ?: tr("Choose a CSV, CAMT or MT940 file", "CSV-, CAMT- oder MT940-Datei wählen"))
                }

                csvError?.let { err ->
                    Text(err, style = MaterialTheme.typography.bodySmall, color = WalletExpenseRed)
                }

                csvPreview?.let { prev ->
                    OutlinedTextField(
                        value = csvAccountName,
                        onValueChange = { csvAccountName = it },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("Name") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                    )
                    Card(
                        shape = RoundedCornerShape(12.dp),
                        colors = CardDefaults.cardColors(containerColor = WalletEmerald.copy(alpha = 0.12f)),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Text(
                                text = tr("${prev.newBookings} records found", "${prev.newBookings} Buchungen gefunden"),
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                            )
                            if (prev.dateRangeStart != null && prev.dateRangeEnd != null) {
                                Text(
                                    text = tr("${formatDateWithYear(prev.dateRangeStart)} to ${formatDateWithYear(prev.dateRangeEnd)}", "${formatDateWithYear(prev.dateRangeStart)} bis ${formatDateWithYear(prev.dateRangeEnd)}"),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            if (prev.detectedCategories.isNotEmpty()) {
                                Text(
                                    text = tr("${prev.detectedCategories.size} categories", "${prev.detectedCategories.size} Kategorien"),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                    Button(
                        onClick = {
                            val bytes = csvBytes ?: return@Button
                            val fn = csvFileName ?: "import.csv"
                            isImporting = true
                            onCommitCsvImport(bytes, fn, csvAccountName.takeIf { it.isNotBlank() }) {
                                isImporting = false
                                onDismiss()
                            }
                        },
                        enabled = !isImporting && csvBytes != null,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp),
                        shape = RoundedCornerShape(12.dp),
                    ) {
                        Text(
                            text = if (isImporting) tr("Importing...", "Wird importiert …") else tr("Create account with ${prev.newBookings} records", "Konto mit ${prev.newBookings} Buchungen anlegen"),
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun BudgetEditorSheet(
    categories: List<Category>,
    accounts: List<Account>,
    tags: List<Tag>,
    primaryCurrency: String,
    editingBudget: WalletBudgetStatus?,
    onDismiss: () -> Unit,
    onSaveBudget: (
        existingId: String?,
        name: String,
        period: BudgetPeriod,
        amountCents: Long,
        currency: String,
        categoryIds: Set<Long>,
        accountIds: Set<Long>,
        tagIds: Set<Long>,
        notifyTrendingOver: Boolean,
        notifyOverBudget: Boolean,
    ) -> Unit,
    onDeleteBudget: (String) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var name by remember(editingBudget?.id) { mutableStateOf(editingBudget?.name ?: "") }
    var period by remember(editingBudget?.id) { mutableStateOf(editingBudget?.period ?: BudgetPeriod.MONTHLY) }
    var amountText by remember(editingBudget?.id) {
        mutableStateOf(
            if (editingBudget != null) {
                formatNumber(editingBudget.amountCents / 100.0, 2)
            } else {
                ""
            },
        )
    }
    var currency by remember(editingBudget?.id) { mutableStateOf(editingBudget?.currency ?: primaryCurrency) }
    var selectedCategoryIds by remember(editingBudget?.id) { mutableStateOf(editingBudget?.categoryIds ?: emptySet()) }
    var selectedAccountIds by remember(editingBudget?.id) { mutableStateOf(editingBudget?.accountIds ?: emptySet()) }
    var selectedTagIds by remember(editingBudget?.id) { mutableStateOf(editingBudget?.tagIds ?: emptySet()) }
    var notifyTrendingOver by remember(editingBudget?.id) { mutableStateOf(editingBudget?.notifyTrendingOver ?: false) }
    var notifyOverBudget by remember(editingBudget?.id) { mutableStateOf(editingBudget?.notifyOverBudget ?: false) }

    var showPeriodMenu by remember { mutableStateOf(false) }
    var showCategoriesDialog by remember { mutableStateOf(false) }
    var showAccountsDialog by remember { mutableStateOf(false) }
    var showLabelsRow by remember { mutableStateOf(selectedTagIds.isNotEmpty()) }
    var confirmDelete by remember { mutableStateOf(false) }

    val amountCents = amountText.toCentsOrNull() ?: 0L

    val input = listOf(name, amountText, currency, period, selectedCategoryIds, selectedAccountIds, selectedTagIds, notifyTrendingOver, notifyOverBudget)
    val savedInput = remember(editingBudget?.id) { input }
    val changed = input != savedInput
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
                .padding(horizontal = 20.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = if (editingBudget == null) tr("New budget", "Neues Budget") else tr("Edit budget", "Budget bearbeiten"),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
            )

            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Name") },
                placeholder = { Text(tr("Groceries, holidays, …", "Lebensmittel, Urlaub, …")) },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
            )

            // Period selector dropdown
            Box(modifier = Modifier.fillMaxWidth()) {
                androidx.compose.material3.Surface(
                    onClick = { showPeriodMenu = true },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column {
                            Text(tr("Period", "Zeitraum"), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(period.label, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
                        }
                        Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = null)
                    }
                }
                androidx.compose.material3.DropdownMenu(
                    expanded = showPeriodMenu,
                    onDismissRequest = { showPeriodMenu = false },
                ) {
                    BudgetPeriod.entries.forEach { p ->
                        androidx.compose.material3.DropdownMenuItem(
                            text = { Text(p.label, fontWeight = if (p == period) FontWeight.Bold else FontWeight.Normal) },
                            onClick = {
                                period = p
                                showPeriodMenu = false
                            },
                        )
                    }
                }
            }

            Text("Limit", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, fontWeight = FontWeight.SemiBold)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = amountText,
                    onValueChange = { amountText = it },
                    modifier = Modifier.weight(1.4f),
                    label = { Text(tr("Amount", "Betrag")) },
                    placeholder = { Text(tr("0.00", "0,00")) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                )
                OutlinedTextField(
                    value = currency,
                    onValueChange = { currency = it.uppercase().take(3) },
                    modifier = Modifier.weight(0.7f),
                    label = { Text(tr("Currency", "Währung")) },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                )
            }

            HorizontalDivider()
            Text(tr("What counts", "Was zählt"), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, fontWeight = FontWeight.SemiBold)

            // Categories multi-select row
            androidx.compose.material3.Surface(
                onClick = { showCategoriesDialog = true },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column {
                        Text(tr("Categories", "Kategorien"), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(
                            text = if (selectedCategoryIds.isEmpty()) tr("All categories", "Alle Kategorien") else tr("${selectedCategoryIds.size} item${if (selectedCategoryIds.size == 1) "" else "s"}", "${selectedCategoryIds.size} ausgewählt"),
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                    Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = null)
                }
            }

            // Accounts multi-select row
            androidx.compose.material3.Surface(
                onClick = { showAccountsDialog = true },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column {
                        Text(tr("Accounts", "Konten"), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(
                            text = if (selectedAccountIds.isEmpty()) tr("All accounts", "Alle Konten") else tr("${selectedAccountIds.size} item${if (selectedAccountIds.size == 1) "" else "s"}", "${selectedAccountIds.size} ausgewählt"),
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                    Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = null)
                }
            }

            // Labels multi-select
            if (tags.isNotEmpty()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Labels", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    TextButton(onClick = { showLabelsRow = !showLabelsRow }) {
                        Text(if (showLabelsRow) tr("Hide", "Ausblenden") else tr("+ Add label", "+ Label hinzufügen"))
                    }
                }
                if (showLabelsRow) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(0.dp),
                    ) {
                        tags.forEach { t ->
                            val chosen = t.id in selectedTagIds
                            FilterChip(
                                selected = chosen,
                                onClick = { selectedTagIds = if (chosen) selectedTagIds - t.id else selectedTagIds + t.id },
                                label = { Text(t.name) },
                            )
                        }
                    }
                }
            }

            HorizontalDivider()
            Text(tr("Notifications", "Benachrichtigungen"), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, fontWeight = FontWeight.SemiBold)

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(tr("Spending fast", "Wird knapp"), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                    Text(tr("Tell me when I'll probably go over", "Bescheid geben, wenn das Budget voraussichtlich nicht reicht"), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Switch(checked = notifyTrendingOver, onCheckedChange = { notifyTrendingOver = it })
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(tr("Over budget", "Überschritten"), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                    Text(tr("Tell me when the limit is reached", "Bescheid geben, wenn das Limit erreicht ist"), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Switch(checked = notifyOverBudget, onCheckedChange = { notifyOverBudget = it })
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (editingBudget != null) {
                    OutlinedButton(
                        onClick = { confirmDelete = true },
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = WalletExpenseRed),
                        modifier = Modifier.weight(1f),
                    ) {
                        Text(tr("Delete", "Löschen"))
                    }
                }
                Button(
                    onClick = {
                        onSaveBudget(
                            editingBudget?.id,
                            name.trim(),
                            period,
                            amountCents,
                            currency.ifBlank { primaryCurrency },
                            selectedCategoryIds,
                            selectedAccountIds,
                            selectedTagIds,
                            notifyTrendingOver,
                            notifyOverBudget,
                        )
                        onDismiss()
                    },
                    enabled = name.isNotBlank() && amountCents > 0L,
                    modifier = Modifier.weight(1.3f),
                ) {
                    Text(tr("Save", "Speichern"), fontWeight = FontWeight.Bold)
                }
            }
            Spacer(Modifier.height(16.dp))
        }
    }

    if (showCategoriesDialog) {
        MultiCategoryPickerDialog(
            categories = categories,
            selectedIds = selectedCategoryIds,
            title = tr("Categories", "Kategorien"),
            onDismiss = { showCategoriesDialog = false },
            onChangeSelection = { selectedCategoryIds = it },
        )
    }

    if (showAccountsDialog) {
        MultiAccountPickerDialog(
            title = tr("Accounts", "Konten"),
            accounts = accounts,
            selectedIds = selectedAccountIds,
            onDismiss = { showAccountsDialog = false },
            onChangeSelection = { selectedAccountIds = it },
        )
    }

    if (confirmDelete && editingBudget != null) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text(tr("Delete \"${editingBudget.name}\"?", "„${editingBudget.name}“ löschen?"), fontWeight = FontWeight.Bold) },
            text = { Text(tr("Your records stay as they are.", "Deine Buchungen bleiben unverändert.")) },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text(tr("Cancel", "Abbrechen")) } },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteBudget(editingBudget.id)
                        confirmDelete = false
                        onDismiss()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = WalletExpenseRed),
                ) { Text(tr("Delete", "Löschen"), fontWeight = FontWeight.Bold) }
            },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PrivacySettingsSheet(
    state: WalletUiState,
    onDismiss: () -> Unit,
    onTogglePrivacyMode: () -> Unit,
    onToggleScreenshotProtection: (Boolean) -> Unit,
    onToggleBiometricLock: (Boolean) -> Unit,
    onSetMonthStartDay: (Int) -> Unit,
    onExportBackup: (password: String, onBytesReady: (ByteArray) -> Unit) -> Unit,
    onRestoreBackup: (bytes: ByteArray, password: String, onDone: (Result<Unit>) -> Unit) -> Unit,
    onStartAutoBackup: (folder: String, password: String, onDone: (String?) -> Unit) -> Unit,
    onStopAutoBackup: () -> Unit,
    onOpenBankSync: () -> Unit,
    onOpenWalletMigration: () -> Unit,
    onOpenCategoryManager: () -> Unit,
    onOpenTagManager: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var showBackupInput by remember { mutableStateOf(false) }
    var backupPassword by remember { mutableStateOf("") }
    var pendingExportBytes by remember { mutableStateOf<ByteArray?>(null) }
    var backupStatusMsg by remember { mutableStateOf<String?>(null) }
    var backupFailed by remember { mutableStateOf(false) }
    var showRestoreInput by remember { mutableStateOf(false) }
    var restorePassword by remember { mutableStateOf("") }
    var pendingRestoreBytes by remember { mutableStateOf<ByteArray?>(null) }
    var pendingRestoreName by remember { mutableStateOf<String?>(null) }
    var isWorkingBackup by remember { mutableStateOf(false) }

    val backupSaver = rememberFileSaver { result ->
        val size = pendingExportBytes?.size ?: 0
        pendingExportBytes = null
        isWorkingBackup = false
        if (result != null) {
            backupFailed = result.isFailure
            backupStatusMsg = result.fold(
                onSuccess = { tr("Encrypted backup saved (${size / 1024} KB)", "Verschlüsseltes Backup gespeichert (${size / 1024} KB)") },
                onFailure = { tr("Save failed: ${it.message}", "Speichern fehlgeschlagen: ${it.message}") },
            )
        }
    }

    val pickRestoreLauncher = rememberFilePicker(onPicking = { isWorkingBackup = true }) { picked ->
        isWorkingBackup = false
        picked.onSuccess { file ->
            pendingRestoreBytes = file.bytes
            pendingRestoreName = file.name
            showRestoreInput = true
            backupStatusMsg = null
        }.onFailure { e ->
            backupFailed = true
            backupStatusMsg = tr("Could not read file: ${e.message}", "Datei konnte nicht gelesen werden: ${e.message}")
        }
    }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // Header
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(horizontal = 4.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .clip(CircleShape)
                        .background(WalletEmerald.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Rounded.Security, contentDescription = null, tint = WalletEmerald)
                }
                Spacer(Modifier.width(12.dp))
                Column {
                    Text(
                        text = tr("Settings", "Einstellungen"),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = tr("Your data stays encrypted on this device", "Deine Daten bleiben verschlüsselt auf diesem Gerät"),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            // 1. ORGANIZE & SYNC
            SettingsSectionHeader(tr("Your data", "Deine Daten"))
            SettingsGroupCard {
                val bankSub = if (state.bankConnections.isEmpty()) {
                    tr("Connect a bank or track ETFs", "Bank verbinden oder ETFs eintragen")
                } else {
                    val names = state.bankConnections.take(2).joinToString(", ") { it.displayName }
                    val extra = if (state.bankConnections.size > 2) " +${state.bankConnections.size - 2}" else ""
                    "$names$extra"
                }
                SettingsNavRow(
                    icon = Icons.Rounded.AccountBalance,
                    iconTint = WalletEmerald,
                    title = tr("Banks and investments", "Banken und Depots"),
                    subtitle = bankSub,
                    onClick = onOpenBankSync,
                )
                HorizontalDivider(
                    modifier = Modifier.padding(start = 52.dp),
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                )
                SettingsNavRow(
                    icon = Icons.Rounded.SwapHoriz,
                    iconTint = WalletTransferBlue,
                    title = tr("Import from another app", "Aus anderer App importieren"),
                    subtitle = tr("Wallet by BudgetBakers or a CSV file", "Wallet von BudgetBakers oder CSV-Datei"),
                    onClick = onOpenWalletMigration,
                )
                HorizontalDivider(
                    modifier = Modifier.padding(start = 52.dp),
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                )
                SettingsNavRow(
                    icon = Icons.Rounded.Category,
                    iconTint = MaterialTheme.colorScheme.primary,
                    title = tr("Categories", "Kategorien"),
                    subtitle = tr("Rename, merge and tidy up", "Umbenennen, zusammenführen, aufräumen"),
                    onClick = onOpenCategoryManager,
                )
                HorizontalDivider(
                    modifier = Modifier.padding(start = 52.dp),
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                )
                SettingsNavRow(
                    icon = Icons.Rounded.Label,
                    iconTint = MaterialTheme.colorScheme.tertiary,
                    title = "Labels",
                    subtitle = tr("${state.tags.size} label${if (state.tags.size == 1) "" else "s"}", "${state.tags.size} ${if (state.tags.size == 1) "Label" else "Labels"}"),
                    onClick = onOpenTagManager,
                )
            }

            // 2. BILLING CYCLE
            SettingsSectionHeader(tr("Month", "Monat"))
            SettingsGroupCard {
                Column(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            Icons.Rounded.CalendarMonth,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp),
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = tr("Your month starts on day ${state.monthStartDay}", "Dein Monat beginnt am ${state.monthStartDay}."),
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.Medium,
                            )
                            Text(
                                text = tr("For example the day your salary arrives", "Zum Beispiel, wenn dein Gehalt kommt"),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        listOf(1, 15, 25).forEach { preset ->
                            FilterChip(
                                selected = state.monthStartDay == preset,
                                onClick = { onSetMonthStartDay(preset) },
                                label = { Text(if (preset == 1) tr("1st", "1.") else tr("${preset}th", "$preset.")) },
                            )
                        }
                        Spacer(Modifier.weight(1f))
                        OutlinedButton(
                            onClick = { onSetMonthStartDay((state.monthStartDay - 1).coerceAtLeast(1)) },
                            enabled = state.monthStartDay > 1,
                            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                            modifier = Modifier.height(34.dp),
                        ) { Text("−") }
                        OutlinedButton(
                            onClick = { onSetMonthStartDay((state.monthStartDay + 1).coerceAtMost(28)) },
                            enabled = state.monthStartDay < 28,
                            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                            modifier = Modifier.height(34.dp),
                        ) { Text("+") }
                    }
                }
            }

            // 3. PRIVACY & SECURITY
            SettingsSectionHeader(tr("Privacy", "Privatsphäre"))
            SettingsGroupCard {
                Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp)) {
                    PrivacyToggleRow(
                        icon = Icons.Rounded.VisibilityOff,
                        title = tr("Hide amounts", "Beträge ausblenden"),
                        subtitle = tr("Shows •••• instead of balances", "Zeigt •••• statt der Beträge"),
                        checked = state.privacyMode,
                        onCheckedChange = { onTogglePrivacyMode() },
                    )
                    HorizontalDivider(
                        modifier = Modifier.padding(start = 34.dp),
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                    )
                    PrivacyToggleRow(
                        icon = Icons.Rounded.Lock,
                        title = privacyScreenTitle,
                        subtitle = privacyScreenSubtitle,
                        checked = state.screenshotProtection,
                        onCheckedChange = onToggleScreenshotProtection,
                    )
                    HorizontalDivider(
                        modifier = Modifier.padding(start = 34.dp),
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                    )
                    PrivacyToggleRow(
                        icon = Icons.Rounded.Fingerprint,
                        title = tr("App lock", "App-Sperre"),
                        subtitle = tr("Ask for fingerprint or face when opening", "Beim Öffnen Fingerabdruck oder Gesicht prüfen"),
                        checked = state.biometricLockEnabled,
                        onCheckedChange = onToggleBiometricLock,
                    )
                }
            }

            // 4. ENCRYPTED BACKUPS
            SettingsSectionHeader("Backup")
            SettingsGroupCard {
                Column {
                    if (state.canBackUpAutomatically) {
                        AutoBackupSettings(state.autoBackup, onStartAutoBackup, onStopAutoBackup)
                        HorizontalDivider(
                            modifier = Modifier.padding(start = 52.dp),
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                        )
                    }
                    SettingsNavRow(
                        icon = Icons.Rounded.Backup,
                        iconTint = WalletEmerald,
                        title = tr("Save a backup", "Backup speichern"),
                        subtitle = tr("One file, protected by your password", "Eine Datei, geschützt mit deinem Passwort"),
                        onClick = { showBackupInput = !showBackupInput },
                    )

                    if (showBackupInput) {
                        Column(
                            modifier = Modifier.showWhenOpened().padding(horizontal = 14.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            OutlinedTextField(
                                value = backupPassword,
                                onValueChange = { backupPassword = it },
                                modifier = Modifier.fillMaxWidth(),
                                label = { Text(tr("Password, at least 8 characters", "Passwort, mindestens 8 Zeichen")) },
                                visualTransformation = PasswordVisualTransformation(),
                                keyboardOptions = KeyboardOptions(
                                    keyboardType = KeyboardType.Password,
                                    autoCorrectEnabled = false,
                                ),
                                singleLine = true,
                                shape = RoundedCornerShape(10.dp),
                            )
                            Button(
                                onClick = {
                                    isWorkingBackup = true
                                    backupStatusMsg = null
                                    val pw = backupPassword
                                    backupPassword = ""
                                    showBackupInput = false
                                    onExportBackup(pw) { bytes ->
                                        isWorkingBackup = false
                                        pendingExportBytes = bytes
                                        backupSaver.save("cashfolio-backup-${today()}.sqlite", bytes)
                                    }
                                },
                                enabled = backupPassword.length >= 8 && !isWorkingBackup,
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(10.dp),
                            ) {
                                Text(tr("Choose a folder", "Ordner wählen"), fontWeight = FontWeight.Bold)
                            }
                        }
                    }

                    HorizontalDivider(
                        modifier = Modifier.padding(start = 52.dp),
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                    )

                    SettingsNavRow(
                        icon = Icons.Rounded.UploadFile,
                        iconTint = MaterialTheme.colorScheme.onSurfaceVariant,
                        title = tr("Restore a backup", "Backup wiederherstellen"),
                        subtitle = tr("Replaces everything in the app", "Ersetzt alles in der App"),
                        onClick = {
                            if (!isWorkingBackup) {
                                pickRestoreLauncher.launch()
                            }
                        },
                    )

                    if (showRestoreInput && pendingRestoreBytes != null) {
                        Column(
                            modifier = Modifier.showWhenOpened().padding(horizontal = 14.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = tr("File: ${pendingRestoreName ?: "backup.sqlite"} (replaces everything in the app)", "Datei: ${pendingRestoreName ?: "backup.sqlite"} (ersetzt alles in der App)"),
                                style = MaterialTheme.typography.labelMedium,
                                color = WalletExpenseRed,
                            )
                            OutlinedTextField(
                                value = restorePassword,
                                onValueChange = { restorePassword = it },
                                modifier = Modifier.fillMaxWidth(),
                                label = { Text(tr("Password of the backup", "Passwort des Backups")) },
                                visualTransformation = PasswordVisualTransformation(),
                                keyboardOptions = KeyboardOptions(
                                    keyboardType = KeyboardType.Password,
                                    autoCorrectEnabled = false,
                                ),
                                singleLine = true,
                                shape = RoundedCornerShape(10.dp),
                            )
                            Button(
                                onClick = {
                                    val bytes = pendingRestoreBytes ?: return@Button
                                    val pw = restorePassword
                                    isWorkingBackup = true
                                    backupStatusMsg = null
                                    onRestoreBackup(bytes, pw) { res ->
                                        isWorkingBackup = false
                                        res.onSuccess {
                                            pendingRestoreBytes = null
                                            restorePassword = ""
                                            showRestoreInput = false
                                            backupFailed = false
                                            backupStatusMsg = tr("Backup restored", "Backup wiederhergestellt")
                                        }.onFailure { e ->
                                            backupFailed = true
                                            backupStatusMsg = tr("Restore failed: ${e.message}", "Wiederherstellen fehlgeschlagen: ${e.message}")
                                        }
                                    }
                                },
                                enabled = restorePassword.isNotBlank() && !isWorkingBackup,
                                colors = ButtonDefaults.buttonColors(containerColor = WalletExpenseRed),
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(10.dp),
                            ) {
                                Text(tr("Replace my data", "Meine Daten ersetzen"), fontWeight = FontWeight.Bold)
                            }
                        }
                    }

                    backupStatusMsg?.let { msg ->
                        Text(
                            text = msg,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = if (backupFailed) WalletExpenseRed else WalletEmerald,
                        )
                    }
                }
            }

            // 5. ABOUT & LICENSES
            SettingsSectionHeader(tr("About", "Über CashFolio"))
            SettingsGroupCard {
                Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                    Column(modifier = Modifier.padding(vertical = 4.dp)) {
                        Text("CashFolio", style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
                        Text(
                            text = tr("Your money, on your device", "Dein Geld, auf deinem Gerät"),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    HorizontalDivider(
                        modifier = Modifier.padding(vertical = 6.dp),
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                    )
                    Column(modifier = Modifier.padding(vertical = 4.dp)) {
                        Text(tr("License", "Lizenz"), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                        Text(
                            text = tr("GNU GPL v3.0 or later", "GNU GPL v3.0 oder neuer"),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    HorizontalDivider(
                        modifier = Modifier.padding(vertical = 6.dp),
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                    )
                    Column(modifier = Modifier.padding(vertical = 4.dp)) {
                        Text(tr("Bank connection and storage", "Bankanbindung und Speicherung"), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                        Text(
                            text = tr("Based on girocrab-core by the GiroCrab contributors, GPL-3.0-or-later", "Basiert auf girocrab-core vom GiroCrab-Team, GPL-3.0-or-later"),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    HorizontalDivider(
                        modifier = Modifier.padding(vertical = 6.dp),
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                    )
                    Text(
                        text = NOT_AFFILIATED,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 4.dp),
                    )
                }
            }

            Spacer(Modifier.height(20.dp))
        }
    }
}

@Composable
private fun SettingsSectionHeader(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.labelSmall,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 6.dp, top = 2.dp),
    )
}

@Composable
private fun SettingsGroupCard(content: @Composable () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f),
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            content()
        }
    }
}

@Composable
internal fun SettingsNavRow(
    icon: ImageVector,
    iconTint: Color,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(32.dp)
                .clip(RoundedCornerShape(9.dp))
                .background(iconTint.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = null, tint = iconTint, modifier = Modifier.size(18.dp))
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Icon(
            Icons.AutoMirrored.Rounded.KeyboardArrowRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp),
        )
    }
}

@Composable
private fun PrivacyToggleRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QuickCategoryPickerSheet(
    booking: Booking,
    categories: List<Category>,
    onDismiss: () -> Unit,
    onSelectCategory: (Long?) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val topCategories = remember(categories) {
        categories
            .filter {
                it.parentId == null &&
                    it.role != de.girocrab.wallet.core.CategoryRole.NEUTRAL &&
                    !it.editName.equals("Transfer", ignoreCase = true)
            }
            .ifEmpty { categories }
    }
    val subsByParent = remember(categories) {
        categories.filter { it.parentId != null }.groupBy { it.parentId!! }
    }
    var activeParent by remember { mutableStateOf<Category?>(null) }
    val title = recordLabel(booking.merchantName.ifBlank { booking.counterparty }).ifBlank { tr("Transaction", "Buchung") }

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
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f),
                ) {
                    if (activeParent != null) {
                        androidx.compose.material3.IconButton(onClick = { activeParent = null }) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = tr("Back", "Zurück"))
                        }
                    }
                    Column {
                        Text(
                            text = activeParent?.name ?: tr("Choose category", "Kategorie wählen"),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = if (activeParent != null) tr("Choose subcategory", "Unterkategorie wählen") else title,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                if (activeParent == null && booking.categoryId != null) {
                    TextButton(
                        onClick = {
                            onSelectCategory(null)
                            onDismiss()
                        },
                    ) {
                        Text(tr("Clear", "Keine Kategorie"))
                    }
                }
            }

            val parent = activeParent
            if (parent == null) {
                topCategories.chunked(3).forEach { row ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        row.forEach { cat ->
                            val subs = subsByParent[cat.id].orEmpty()
                            val selected = booking.categoryId == cat.id || subs.any { it.id == booking.categoryId }
                            val c = parseHexColor(cat.colorHex)
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(
                                        if (selected) c.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                                    )
                                    .clickable {
                                        if (subs.isNotEmpty()) {
                                            activeParent = cat
                                        } else {
                                            onSelectCategory(cat.id)
                                            onDismiss()
                                        }
                                    }
                                    .padding(vertical = 12.dp, horizontal = 6.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(42.dp)
                                        .clip(CircleShape)
                                        .background(if (selected) c else c.copy(alpha = 0.18f)),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = categoryIcon(cat.sfSymbol, cat.name),
                                        contentDescription = cat.label,
                                        tint = if (selected) Color.White else c,
                                        modifier = Modifier.size(22.dp),
                                    )
                                }
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    text = cat.label,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                        repeat(3 - row.size) {
                            Spacer(Modifier.weight(1f))
                        }
                    }
                }
            } else {
                val subs = subsByParent[parent.id].orEmpty()
                val parentColor = parseHexColor(parent.colorHex)
                val entries = listOf(parent) + subs
                entries.forEach { cat ->
                    val isGeneral = cat.id == parent.id
                    val selected = booking.categoryId == cat.id
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(
                                if (selected) parentColor.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                            )
                            .clickable {
                                onSelectCategory(cat.id)
                                onDismiss()
                            }
                            .padding(horizontal = 12.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(if (selected) parentColor else parentColor.copy(alpha = 0.18f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = categoryIcon(cat.sfSymbol, cat.name),
                                contentDescription = cat.label,
                                tint = if (selected) Color.White else parentColor,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Text(
                            text = if (isGeneral) tr("${parent.label} in general", "${parent.label} allgemein") else cat.label,
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = if (selected || isGeneral) FontWeight.SemiBold else FontWeight.Normal,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

/** Scrolls something that opens below what was tapped into view. */
@Composable
internal fun Modifier.showWhenOpened(): Modifier {
    val requester = remember { BringIntoViewRequester() }
    LaunchedEffect(Unit) {
        withFrameNanos { }
        requester.bringIntoView()
    }
    return bringIntoViewRequester(requester)
}
