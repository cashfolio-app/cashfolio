package de.girocrab.wallet.ui.screens

import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.EventRepeat
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Label
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.Sync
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
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import de.girocrab.wallet.investments.PortfolioTrade
import de.girocrab.wallet.model.BudgetPeriod
import de.girocrab.wallet.model.SplitTransferLink
import de.girocrab.wallet.model.SplitTransferSpec
import de.girocrab.wallet.model.WalletBudgetStatus
import de.girocrab.wallet.model.TransferLink
import de.girocrab.wallet.model.WalletUiState
import de.girocrab.wallet.security.WalletVaultManager
import de.girocrab.wallet.ui.components.accountKindLabel
import de.girocrab.wallet.ui.components.categoryIcon
import de.girocrab.wallet.ui.components.formatMoney
import de.girocrab.wallet.ui.components.parseHexColor
import de.girocrab.wallet.ui.theme.WalletEmerald
import de.girocrab.wallet.ui.theme.WalletExpenseRed
import de.girocrab.wallet.ui.theme.WalletIncomeGreen
import de.girocrab.wallet.ui.theme.WalletTransferBlue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import uniffi.girocrab_core.Account
import uniffi.girocrab_core.AccountKind
import uniffi.girocrab_core.Booking
import uniffi.girocrab_core.Category
import uniffi.girocrab_core.CategoryBudgetStatus
import uniffi.girocrab_core.MoneyMoneyImportPreview
import uniffi.girocrab_core.RecurrenceInterval
import uniffi.girocrab_core.Tag
import uniffi.girocrab_core.TransactionSplit
import uniffi.girocrab_core.TransactionSplitInput
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToLong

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
        newNote: String,
        newTagIds: List<Long>,
        newChecked: Boolean,
    ) -> Unit = { _, _, _, _, _, _, _, _ -> },
    onMirrorAsTransfer: ((targetManualAccountId: Long) -> Unit)? = null,
    onMarkRecurring: (RecurrenceInterval) -> Unit,
    onDuplicate: () -> Unit,
    onDelete: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val manualAccountIds = remember(manualAccounts) { manualAccounts.map { it.id }.toSet() }
    val isTransfer = remember(booking.id, booking.splitCount, transferLink, categories) {
        booking.splitCount == 0u && (
            transferLink != null ||
                categories.firstOrNull { it.id == booking.categoryId }?.role == uniffi.girocrab_core.CategoryRole.NEUTRAL ||
                booking.counterparty.startsWith("Transfer → ") ||
                booking.counterparty.startsWith("Transfer ← ")
            )
    }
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
        mutableStateOf(String.format(Locale.US, "%.2f", abs(booking.amountCents) / 100.0))
    }
    var dateText by remember(booking.id) { mutableStateOf(booking.bookingDate.take(10)) }
    var selectedCategoryId by remember(booking.id) { mutableStateOf(booking.categoryId) }
    var counterpartyText by remember(booking.id) { mutableStateOf(booking.counterparty) }
    var purposeText by remember(booking.id) { mutableStateOf(booking.purpose) }
    var noteText by remember(booking.id) { mutableStateOf(booking.note) }
    var selectedTagIds by remember(booking.id) { mutableStateOf(booking.tags.map { it.id }.toSet()) }
    var checked by remember(booking.id) { mutableStateOf(booking.checked) }

    var showDatePicker by remember { mutableStateOf(false) }
    var showMirrorPicker by remember { mutableStateOf(false) }
    var showCategoryPicker by remember { mutableStateOf(false) }
    var showNewTagInput by remember { mutableStateOf(false) }
    var newTagName by remember { mutableStateOf("") }
    var showRecurringMenu by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }

    // Split transaction editor
    var splitsExpanded by remember(booking.id) { mutableStateOf(booking.splitCount > 0u) }
    var splitParts by remember(booking.id) { mutableStateOf<List<EditableSplitPart>>(emptyList()) }
    var splitPickerIndex by remember { mutableStateOf<Int?>(null) }
    var splitTransferPickerIndex by remember { mutableStateOf<Int?>(null) }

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
                    amountText = String.format(Locale.US, "%.2f", abs(s.amountCents) / 100.0),
                    note = if (legacyMatchedAcc != null && s.note.startsWith("⇄ ")) "" else s.note,
                )
            }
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

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        dragHandle = null,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
        ) {
            // Colored edit header
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(headerColor)
                    .statusBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        androidx.compose.material3.IconButton(
                            onClick = onDismiss,
                            modifier = Modifier.size(32.dp),
                        ) {
                            Icon(Icons.Rounded.Close, contentDescription = "Close", tint = Color.White, modifier = Modifier.size(20.dp))
                        }
                        Text(
                            text = booking.accountName,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White.copy(alpha = 0.95f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (isTradeLocked) {
                        val side = if (linkedTrade!!.isBuy) "BUY" else "SELL"
                        Text(
                            text = "ETF $side · ${linkedTrade.symbol}",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                        )
                    } else if (isTransfer) {
                        Text(
                            text = "⇄ Transfer",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                        )
                    } else if (isManualAccount) {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            FilterChip(
                                selected = isExpense,
                                onClick = { isExpense = true },
                                label = { Text("Expense") },
                            )
                            FilterChip(
                                selected = !isExpense,
                                onClick = { isExpense = false },
                                label = { Text("Income") },
                            )
                        }
                    } else {
                        Text(
                            text = "Bank-synced",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.85f),
                        )
                    }
                }
                Text(
                    text = formatMoney(signedAmountCents, booking.currency, privacyMode, showPlus = true),
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                )
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (isTradeLocked) {
                    val trade = linkedTrade!!
                    val sharesLabel = String.format(Locale.US, "%.4f", trade.shares).trimEnd('0').trimEnd('.')
                    androidx.compose.material3.Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            val side = if (trade.isBuy) "BUY" else "SELL"
                            Text(
                                text = "Linked ETF Trade ($side $sharesLabel ${trade.symbol})",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                            )
                            Text(
                                text = "Trade date: $dateText · Amount, date & deletion are locked here to keep your portfolio in sync. Manage or delete this trade in Investments & ETFs.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                            )
                            if (onOpenPortfolio != null) {
                                OutlinedButton(
                                    onClick = onOpenPortfolio,
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(10.dp),
                                ) {
                                    Text("Open Investments & ETFs")
                                }
                            }
                        }
                    }
                } else if (isManualAccount) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = amountText,
                            onValueChange = { amountText = it },
                            modifier = Modifier.weight(1f),
                            label = { Text("Amount (${booking.currency})") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                        )
                        OutlinedButton(
                            onClick = { showDatePicker = true },
                            modifier = Modifier
                                .weight(1f)
                                .height(56.dp),
                            shape = RoundedCornerShape(12.dp),
                        ) {
                            Icon(Icons.Rounded.CalendarMonth, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(dateText)
                        }
                    }
                } else {
                    Text(
                        text = "Booking date: $dateText (from bank)",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                // Editable From ↔ To accounts for Transfers; 2-level Category picker for Expenses/Income
                if (isTransfer && allAccounts.size >= 2) {
                    val fromAcc = allAccounts.firstOrNull { it.id == transferFromId }
                    val toAcc = allAccounts.firstOrNull { it.id == transferToId }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        AccountSelectorCard(
                            label = "From",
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
                            Icon(Icons.Rounded.SwapHoriz, contentDescription = "Swap accounts", tint = WalletTransferBlue, modifier = Modifier.size(20.dp))
                        }
                        AccountSelectorCard(
                            label = "To",
                            account = toAcc,
                            accountIndex = allAccounts.indexOfFirst { it.id == toAcc?.id }.coerceAtLeast(0),
                            privacyMode = privacyMode,
                            onClick = { transferPickerForFrom = false },
                            modifier = Modifier.weight(1f),
                        )
                    }
                } else if (!isTransfer) {
                    val catColor = parseHexColor(chosenCategory?.colorHex, WalletEmerald)
                    androidx.compose.material3.Surface(
                        onClick = { showCategoryPicker = true },
                        modifier = Modifier.fillMaxWidth(),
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
                                Text("Category", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(
                                    text = chosenCategory?.path?.ifBlank { chosenCategory.name } ?: "Uncategorized",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }

                if (!isTradeLocked) {
                    OutlinedTextField(
                        value = counterpartyText,
                        onValueChange = { counterpartyText = it },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("Payee / Counterparty") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                    )
                    OutlinedTextField(
                        value = purposeText,
                        onValueChange = { purposeText = it },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("Description / Purpose") },
                        maxLines = 3,
                        shape = RoundedCornerShape(12.dp),
                    )
                }
                OutlinedTextField(
                    value = noteText,
                    onValueChange = { noteText = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Note") },
                    maxLines = 3,
                    shape = RoundedCornerShape(12.dp),
                )

                // Labels / Tags
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Labels", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                    TextButton(onClick = { showNewTagInput = !showNewTagInput }) {
                        Text(if (showNewTagInput) "Cancel" else "+ New label")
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
                            label = { Text("Label name") },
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
                        ) { Text("Add") }
                    }
                }
                if (tags.isNotEmpty()) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(0.dp),
                    ) {
                        tags.forEach { tag ->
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

                // Split Transaction section (locked for ETF trades)
                if (!isTradeLocked) {
                HorizontalDivider()
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Split (categories / transfers)", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                    TextButton(
                        onClick = {
                            if (!splitsExpanded) {
                                splitsExpanded = true
                                if (splitParts.isEmpty()) {
                                    val half = abs(signedAmountCents) / 2L
                                    val rest = abs(signedAmountCents) - half
                                    splitParts = listOf(
                                        EditableSplitPart(categoryId = selectedCategoryId, amountText = String.format(Locale.US, "%.2f", half / 100.0)),
                                        EditableSplitPart(categoryId = null, amountText = String.format(Locale.US, "%.2f", rest / 100.0)),
                                    )
                                }
                            } else {
                                splitsExpanded = false
                                splitParts = emptyList()
                            }
                        },
                    ) {
                        Text(if (splitsExpanded) "Remove Split" else "+ Split")
                    }
                }
                if (splitsExpanded) {
                    val sign = if (signedAmountCents < 0L) -1L else 1L
                    val allocated = splitParts.sumOf { ((it.amountText.replace(',', '.').toDoubleOrNull() ?: 0.0) * 100.0).roundToLong() }
                    val remaining = abs(signedAmountCents) - allocated
                    Text(
                        text = if (remaining == 0L) "Fully allocated" else "Remaining: ${formatMoney(remaining, booking.currency)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (remaining == 0L) WalletIncomeGreen else WalletExpenseRed,
                        fontWeight = FontWeight.SemiBold,
                    )
                    splitParts.forEachIndexed { idx, part ->
                        val pCat = categories.firstOrNull { it.id == part.categoryId }
                        val pTransferAcc = part.transferAccountId?.let { tid -> manualAccounts.firstOrNull { it.id == tid } }
                        val isPartTransfer = part.transferAccountId != null
                        val otherManualAccounts = manualAccounts.filter { it.id != booking.accountId }
                        androidx.compose.material3.Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(
                                modifier = Modifier.padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = "Part ${idx + 1}",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        if (otherManualAccounts.isNotEmpty()) {
                                            FilterChip(
                                                selected = isPartTransfer,
                                                onClick = {
                                                    if (isPartTransfer) {
                                                        splitParts = splitParts.toMutableList().also {
                                                            it[idx] = part.copy(transferAccountId = null)
                                                        }
                                                    } else {
                                                        splitTransferPickerIndex = idx
                                                    }
                                                },
                                                label = { Text("Transfer", style = MaterialTheme.typography.labelSmall) },
                                            )
                                        }
                                        if (splitParts.size > 2) {
                                            androidx.compose.material3.IconButton(
                                                onClick = {
                                                    splitParts = splitParts.toMutableList().also { it.removeAt(idx) }
                                                },
                                                modifier = Modifier.size(28.dp),
                                            ) {
                                                Icon(Icons.Rounded.Close, contentDescription = "Remove part", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(16.dp))
                                            }
                                        }
                                    }
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    OutlinedButton(
                                        onClick = {
                                            if (isPartTransfer) {
                                                splitTransferPickerIndex = idx
                                            } else {
                                                splitPickerIndex = idx
                                            }
                                        },
                                        modifier = Modifier
                                            .weight(1.25f)
                                            .height(52.dp),
                                        shape = RoundedCornerShape(10.dp),
                                    ) {
                                        Text(
                                            text = if (isPartTransfer) {
                                                "⇄ ${pTransferAcc?.name ?: "Select account"}"
                                            } else {
                                                pCat?.editName?.ifBlank { pCat.name } ?: "Category"
                                            },
                                            color = if (isPartTransfer) WalletTransferBlue else MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                    OutlinedTextField(
                                        value = part.amountText,
                                        onValueChange = { v ->
                                            splitParts = splitParts.toMutableList().also { it[idx] = part.copy(amountText = v) }
                                        },
                                        modifier = Modifier.weight(0.95f),
                                        label = { Text(booking.currency) },
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                        singleLine = true,
                                        shape = RoundedCornerShape(10.dp),
                                    )
                                }
                                OutlinedTextField(
                                    value = part.note,
                                    onValueChange = { v ->
                                        splitParts = splitParts.toMutableList().also { it[idx] = part.copy(note = v) }
                                    },
                                    modifier = Modifier.fillMaxWidth(),
                                    label = { Text("Note / description for part ${idx + 1}") },
                                    singleLine = true,
                                    shape = RoundedCornerShape(10.dp),
                                )
                            }
                        }
                    }
                    TextButton(
                        onClick = {
                            splitParts = splitParts + EditableSplitPart(amountText = String.format(Locale.US, "%.2f", remaining.coerceAtLeast(0L) / 100.0))
                        },
                    ) { Text("+ Add split part") }
                }
                }

                HorizontalDivider()

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Confirmed / Reviewed", style = MaterialTheme.typography.bodyMedium)
                    Switch(checked = checked, onCheckedChange = { checked = it })
                }

                // Quick Actions: Recurring + Duplicate (locked for ETF trades)
                if (!isTradeLocked) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedButton(
                        onClick = { showRecurringMenu = !showRecurringMenu },
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(Icons.Rounded.EventRepeat, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Recurring")
                    }
                    if (isManualAccount) {
                        OutlinedButton(
                            onClick = {
                                onDuplicate()
                                onDismiss()
                            },
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Duplicate")
                        }
                    }
                }
                if (showRecurringMenu) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(
                            RecurrenceInterval.MONTHLY to "Monthly",
                            RecurrenceInterval.QUARTERLY to "Quarterly",
                            RecurrenceInterval.YEARLY to "Yearly",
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

                // Delete + Save
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    if (!isTradeLocked) {
                        OutlinedButton(
                            onClick = { confirmDelete = true },
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = WalletExpenseRed),
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(Icons.Rounded.Delete, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Delete")
                        }
                    }
                    Button(
                        onClick = {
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
                                return@Button
                            }
                            val sign = if (signedAmountCents < 0L) -1L else 1L
                            val finalSplitTransfers = mutableListOf<SplitTransferSpec>()
                            val finalSplits = if (splitsExpanded && splitParts.size >= 2) {
                                splitParts.mapIndexed { idx, p ->
                                    val cents = ((p.amountText.replace(',', '.').toDoubleOrNull() ?: 0.0) * 100.0).roundToLong() * sign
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
                            if (isTransfer && allAccounts.size >= 2) {
                                onSaveTransfer(
                                    transferFromId,
                                    transferToId,
                                    absAmountCents.takeIf { it > 0L } ?: abs(booking.amountCents),
                                    dateText,
                                    counterpartyText,
                                    noteText,
                                    selectedTagIds.toList(),
                                    checked,
                                )
                            } else {
                                onSaveFull(
                                    signedAmountCents,
                                    dateText,
                                    selectedCategoryId,
                                    counterpartyText,
                                    purposeText,
                                    noteText,
                                    selectedTagIds.toList(),
                                    checked,
                                    finalSplits,
                                    finalSplitTransfers,
                                )
                            }
                            onDismiss()
                        },
                        enabled = if (isTransfer && !splitsExpanded) {
                            transferFromId != 0L && transferToId != 0L && transferFromId != transferToId && transferHasManual && (absAmountCents > 0L || abs(booking.amountCents) > 0L)
                        } else if (splitsExpanded) {
                            val allocated = splitParts.sumOf { ((it.amountText.replace(',', '.').toDoubleOrNull() ?: 0.0) * 100.0).roundToLong() }
                            splitParts.size >= 2 &&
                                splitParts.all { ((it.amountText.replace(',', '.').toDoubleOrNull() ?: 0.0) * 100.0).roundToLong() > 0L } &&
                                allocated == abs(signedAmountCents)
                        } else {
                            !isManualAccount || absAmountCents > 0L
                        },
                        modifier = Modifier.weight(1.3f),
                    ) {
                        Text("Save changes", fontWeight = FontWeight.Bold)
                    }
                }
                if (!isManualAccount && onMirrorAsTransfer != null && manualAccounts.isNotEmpty()) {
                    OutlinedButton(
                        onClick = { showMirrorPicker = true },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                    ) {
                        Text(
                            text = "Mirror as Transfer to Manual Account",
                            fontWeight = FontWeight.SemiBold,
                            color = WalletEmerald,
                        )
                    }
                }
                Spacer(Modifier.height(16.dp))
            }
        }
    }

    transferPickerForFrom?.let { pickingFrom ->
        AccountPickerDialog(
            title = if (pickingFrom) "Transfer From" else "Transfer To",
            accounts = allAccounts,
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

    if (showMirrorPicker && onMirrorAsTransfer != null) {
        AccountPickerDialog(
            title = "Mirror as Transfer",
            subtitle = "Marks this bank record as a neutral Transfer (excluded from Income/Expenses) and creates the opposite ${formatMoney(-booking.amountCents, booking.currency, privacyMode, showPlus = true)} entry in:",
            accounts = manualAccounts,
            selectedId = null,
            privacyMode = privacyMode,
            onDismiss = { showMirrorPicker = false },
            onSelect = { acc ->
                showMirrorPicker = false
                onMirrorAsTransfer(acc.id)
                onDismiss()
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
            title = "Transfer Split To Account",
            subtitle = "Marks this split part as a neutral Transfer and mirrors the opposite amount into:",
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
            java.time.LocalDate.parse(dateText).atStartOfDay(java.time.ZoneOffset.UTC).toInstant().toEpochMilli()
        }.getOrNull()
        val pickerState = rememberDatePickerState(initialSelectedDateMillis = initialMillis)
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        pickerState.selectedDateMillis?.let { ms ->
                            dateText = java.time.Instant.ofEpochMilli(ms)
                                .atZone(java.time.ZoneOffset.UTC)
                                .toLocalDate()
                                .toString()
                        }
                        showDatePicker = false
                    },
                ) { Text("OK") }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) { Text("Cancel") }
            },
        ) {
            DatePicker(state = pickerState)
        }
    }

    if (confirmDelete) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete Record?") },
            text = { Text("This permanently deletes this transaction from your encrypted vault.") },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmDelete = false
                        onDelete()
                        onDismiss()
                    },
                ) { Text("Delete", color = WalletExpenseRed) }
            },
        )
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
    val context = LocalContext.current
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

    val csvPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        csvError = null
        csvPreview = null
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
                        ?: error("Could not open file stream")
                    if (bytes.isEmpty()) error("File is empty")
                    displayName to bytes
                }
            }
            loaded.onFailure { e ->
                isPreviewing = false
                csvError = "Could not read file: ${e.message ?: e.javaClass.simpleName}"
            }.onSuccess { (displayName, bytes) ->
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
                    csvError = e.message ?: "Unsupported CSV format"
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
                text = "Add Account",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
            )

            TabRow(selectedTabIndex = tabIndex) {
                Tab(
                    selected = tabIndex == 0,
                    onClick = { tabIndex = 0 },
                    text = { Text("Manual") },
                )
                Tab(
                    selected = tabIndex == 1,
                    onClick = { tabIndex = 1 },
                    text = { Text("Import CSV") },
                )
            }

            if (tabIndex == 0) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Account Name (e.g. Cash, Travel Fund)") },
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
                OutlinedTextField(
                    value = balanceText,
                    onValueChange = { balanceText = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Initial Balance (EUR)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                )
                Button(
                    onClick = {
                        val cents = ((balanceText.replace(',', '.').toDoubleOrNull() ?: 0.0) * 100.0).roundToLong()
                        onCreate(name, selectedKind, "EUR", cents)
                        onDismiss()
                    },
                    enabled = name.isNotBlank(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp),
                    shape = RoundedCornerShape(12.dp),
                ) {
                    Text("Create Account", fontWeight = FontWeight.Bold)
                }
            } else {
                Text(
                    text = "Create a new account directly from a Wallet, bank CSV, CAMT, or MT940 export.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedButton(
                    onClick = { csvPicker.launch(arrayOf("*/*")) },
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
                    Text(csvFileName ?: "Select CSV / CAMT / MT940 File")
                }

                csvError?.let { err ->
                    Text(err, style = MaterialTheme.typography.bodySmall, color = WalletExpenseRed)
                }

                csvPreview?.let { prev ->
                    OutlinedTextField(
                        value = csvAccountName,
                        onValueChange = { csvAccountName = it },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("New Account Name") },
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
                                text = "${prev.newBookings} transactions ready (${prev.totalRows} total rows)",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                            )
                            if (prev.dateRangeStart != null && prev.dateRangeEnd != null) {
                                Text(
                                    text = "Period: ${prev.dateRangeStart} → ${prev.dateRangeEnd}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            if (prev.detectedCategories.isNotEmpty()) {
                                Text(
                                    text = "${prev.detectedCategories.size} categories detected",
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
                            text = if (isImporting) "Importing..." else "Create Account & Import ${prev.newBookings}",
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
    activePeriodLabel: String,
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
                String.format(Locale.US, "%.2f", editingBudget.amountCents / 100.0)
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

    val amountCents = ((amountText.replace(',', '.').toDoubleOrNull() ?: 0.0) * 100.0).roundToLong()

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = activePeriodLabel.uppercase(),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Name") },
                placeholder = { Text("e.g. Leben, Groceries, Fun") },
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
                            Text("Period", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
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

            Text("Set budget", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, fontWeight = FontWeight.SemiBold)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = amountText,
                    onValueChange = { amountText = it },
                    modifier = Modifier.weight(1.4f),
                    label = { Text("Amount") },
                    placeholder = { Text("0.00") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                )
                OutlinedTextField(
                    value = currency,
                    onValueChange = { currency = it.uppercase().take(3) },
                    modifier = Modifier.weight(0.7f),
                    label = { Text("Currency") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                )
            }

            HorizontalDivider()
            Text("Define Your Budget", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, fontWeight = FontWeight.SemiBold)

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
                        Text("Categories", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(
                            text = if (selectedCategoryIds.isEmpty()) "All categories" else "${selectedCategoryIds.size} item${if (selectedCategoryIds.size == 1) "" else "s"}",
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
                        Text("Accounts", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(
                            text = if (selectedAccountIds.isEmpty()) "All accounts" else "${selectedAccountIds.size} item${if (selectedAccountIds.size == 1) "" else "s"}",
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
                        Text(if (showLabelsRow) "Hide" else "+ Add label")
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
            Text("Notifications", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, fontWeight = FontWeight.SemiBold)

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Trending Over", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                    Text("Notify when forecasted spend exceeds the budget", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Switch(checked = notifyTrendingOver, onCheckedChange = { notifyTrendingOver = it })
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Over Budget", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                    Text("Notify when amount has exceeded the budget", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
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
                        Text("Delete")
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
                    Text("Save Budget", fontWeight = FontWeight.Bold)
                }
            }
            Spacer(Modifier.height(16.dp))
        }
    }

    if (showCategoriesDialog) {
        MultiCategoryPickerDialog(
            categories = categories,
            selectedIds = selectedCategoryIds,
            title = "Categories",
            onDismiss = { showCategoriesDialog = false },
            onChangeSelection = { selectedCategoryIds = it },
        )
    }

    if (showAccountsDialog) {
        MultiAccountPickerDialog(
            title = "Accounts",
            accounts = accounts,
            selectedIds = selectedAccountIds,
            onDismiss = { showAccountsDialog = false },
            onChangeSelection = { selectedAccountIds = it },
        )
    }

    if (confirmDelete && editingBudget != null) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete \"${editingBudget.name}\"?", fontWeight = FontWeight.Bold) },
            text = { Text("Permanently remove this budget?") },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteBudget(editingBudget.id)
                        confirmDelete = false
                        onDismiss()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = WalletExpenseRed),
                ) { Text("Delete", fontWeight = FontWeight.Bold) }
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
    onOpenBankSync: () -> Unit,
    onOpenWalletMigration: () -> Unit,
    onOpenCategoryManager: () -> Unit,
    onOpenTagManager: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var showBackupInput by remember { mutableStateOf(false) }
    var backupPassword by remember { mutableStateOf("") }
    var pendingExportBytes by remember { mutableStateOf<ByteArray?>(null) }
    var backupStatusMsg by remember { mutableStateOf<String?>(null) }
    var showRestoreInput by remember { mutableStateOf(false) }
    var restorePassword by remember { mutableStateOf("") }
    var pendingRestoreBytes by remember { mutableStateOf<ByteArray?>(null) }
    var pendingRestoreName by remember { mutableStateOf<String?>(null) }
    var isWorkingBackup by remember { mutableStateOf(false) }

    val saveBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/octet-stream"),
    ) { uri ->
        val bytes = pendingExportBytes
        pendingExportBytes = null
        if (uri == null || bytes == null) return@rememberLauncherForActivityResult
        isWorkingBackup = true
        scope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openOutputStream(uri)?.use { it.write(bytes) }
                        ?: error("Could not open destination file")
                }
            }
            isWorkingBackup = false
            backupStatusMsg = ok.fold(
                onSuccess = { "Encrypted backup saved (${bytes.size / 1024} KB)" },
                onFailure = { "Save failed: ${it.message}" },
            )
        }
    }

    val pickRestoreLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        isWorkingBackup = true
        scope.launch {
            val loaded = withContext(Dispatchers.IO) {
                runCatching {
                    val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                        ?: error("Could not read backup file")
                    if (bytes.isEmpty()) error("Selected file is empty")
                    bytes
                }
            }
            isWorkingBackup = false
            loaded.onSuccess { bytes ->
                pendingRestoreBytes = bytes
                pendingRestoreName = uri.lastPathSegment?.substringAfterLast('/') ?: "backup.sqlite"
                showRestoreInput = true
                backupStatusMsg = null
            }.onFailure { e ->
                backupStatusMsg = "Could not read file: ${e.message}"
            }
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
                        text = "Settings & Vault",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = "AES-256 SQLCipher · 100% on-device · Zero tracking",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            // 1. ORGANIZE & SYNC
            SettingsSectionHeader("ORGANIZE & SYNC")
            SettingsGroupCard {
                val bankSub = if (state.bankConnections.isEmpty()) {
                    "Connect FinTS, PSD2 or sync ETFs"
                } else {
                    val names = state.bankConnections.take(2).joinToString(", ") { it.displayName }
                    val extra = if (state.bankConnections.size > 2) " +${state.bankConnections.size - 2}" else ""
                    "$names$extra"
                }
                SettingsNavRow(
                    icon = Icons.Rounded.AccountBalance,
                    iconTint = WalletEmerald,
                    title = "Banks & ETF Sync",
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
                    title = "Migrate from Wallet",
                    subtitle = "1-Click API Token or CSV import",
                    onClick = onOpenWalletMigration,
                )
                HorizontalDivider(
                    modifier = Modifier.padding(start = 52.dp),
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                )
                SettingsNavRow(
                    icon = Icons.Rounded.Category,
                    iconTint = MaterialTheme.colorScheme.primary,
                    title = "Categories",
                    subtitle = "Clean up, merge & auto-categorize",
                    onClick = onOpenCategoryManager,
                )
                HorizontalDivider(
                    modifier = Modifier.padding(start = 52.dp),
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                )
                SettingsNavRow(
                    icon = Icons.Rounded.Label,
                    iconTint = MaterialTheme.colorScheme.tertiary,
                    title = "Labels & Tags",
                    subtitle = "${state.tags.size} active label${if (state.tags.size == 1) "" else "s"}",
                    onClick = onOpenTagManager,
                )
            }

            // 2. BILLING CYCLE
            SettingsSectionHeader("BILLING CYCLE")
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
                                text = "Month Start Day (Payday): ${state.monthStartDay}",
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.Medium,
                            )
                            Text(
                                text = "Active cycle: ${state.activePeriodLabel}",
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
                                label = { Text(if (preset == 1) "1st" else "${preset}th") },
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
            SettingsSectionHeader("PRIVACY & SECURITY")
            SettingsGroupCard {
                Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp)) {
                    PrivacyToggleRow(
                        icon = Icons.Rounded.VisibilityOff,
                        title = "Privacy Mode",
                        subtitle = "Hide balances & amounts (•••• €)",
                        checked = state.privacyMode,
                        onCheckedChange = { onTogglePrivacyMode() },
                    )
                    HorizontalDivider(
                        modifier = Modifier.padding(start = 34.dp),
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                    )
                    PrivacyToggleRow(
                        icon = Icons.Rounded.Lock,
                        title = "Block Screenshots & Recents",
                        subtitle = "Enables Android FLAG_SECURE",
                        checked = state.screenshotProtection,
                        onCheckedChange = onToggleScreenshotProtection,
                    )
                    HorizontalDivider(
                        modifier = Modifier.padding(start = 34.dp),
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                    )
                    PrivacyToggleRow(
                        icon = Icons.Rounded.Fingerprint,
                        title = "Biometric App Lock",
                        subtitle = "Require fingerprint or face to open",
                        checked = state.biometricLockEnabled,
                        onCheckedChange = onToggleBiometricLock,
                    )
                }
            }

            // 4. ENCRYPTED BACKUPS
            SettingsSectionHeader("ENCRYPTED BACKUPS")
            SettingsGroupCard {
                Column {
                    SettingsNavRow(
                        icon = Icons.Rounded.Backup,
                        iconTint = WalletEmerald,
                        title = "Export Encrypted Backup",
                        subtitle = "Save password-protected .sqlite vault file",
                        onClick = { showBackupInput = !showBackupInput },
                    )

                    if (showBackupInput) {
                        Column(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            OutlinedTextField(
                                value = backupPassword,
                                onValueChange = { backupPassword = it },
                                modifier = Modifier.fillMaxWidth(),
                                label = { Text("Backup Password (min 6 chars)") },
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
                                        saveBackupLauncher.launch("cashfolio-backup-${java.time.LocalDate.now()}.sqlite")
                                    }
                                },
                                enabled = backupPassword.length >= 6 && !isWorkingBackup,
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(10.dp),
                            ) {
                                Text("Choose Folder & Save Backup", fontWeight = FontWeight.Bold)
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
                        title = "Restore Encrypted Backup",
                        subtitle = "Import .sqlite backup into current vault",
                        onClick = {
                            if (!isWorkingBackup) {
                                pickRestoreLauncher.launch(arrayOf("application/octet-stream", "*/*"))
                            }
                        },
                    )

                    if (showRestoreInput && pendingRestoreBytes != null) {
                        Column(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = "File: ${pendingRestoreName ?: "backup.sqlite"} (replaces current vault data)",
                                style = MaterialTheme.typography.labelMedium,
                                color = WalletExpenseRed,
                            )
                            OutlinedTextField(
                                value = restorePassword,
                                onValueChange = { restorePassword = it },
                                modifier = Modifier.fillMaxWidth(),
                                label = { Text("Backup Password") },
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
                                            backupStatusMsg = "Backup restored successfully!"
                                        }.onFailure { e ->
                                            backupStatusMsg = "Restore failed: ${e.message}"
                                        }
                                    }
                                },
                                enabled = restorePassword.isNotBlank() && !isWorkingBackup,
                                colors = ButtonDefaults.buttonColors(containerColor = WalletExpenseRed),
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(10.dp),
                            ) {
                                Text("Restore Vault Now", fontWeight = FontWeight.Bold)
                            }
                        }
                    }

                    backupStatusMsg?.let { msg ->
                        Text(
                            text = msg,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = if (msg.startsWith("Save failed") || msg.startsWith("Restore failed") || msg.startsWith("Could not")) WalletExpenseRed else WalletEmerald,
                        )
                    }
                }
            }

            // 5. ABOUT & LICENSES
            SettingsSectionHeader("ABOUT & LICENSES")
            SettingsGroupCard {
                Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                    Column(modifier = Modifier.padding(vertical = 4.dp)) {
                        Text("CashFolio", style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
                        Text(
                            text = "v0.1.0 · Local-first personal finance",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    HorizontalDivider(
                        modifier = Modifier.padding(vertical = 6.dp),
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                    )
                    Column(modifier = Modifier.padding(vertical = 4.dp)) {
                        Text("Open Source License", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                        Text(
                            text = "GNU GPL v3.0 or later",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    HorizontalDivider(
                        modifier = Modifier.padding(vertical = 6.dp),
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                    )
                    Column(modifier = Modifier.padding(vertical = 4.dp)) {
                        Text("Core Engine", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                        Text(
                            text = "Powered by girocrab-core (GiroCrab contributors, GPL-3.0-or-later)",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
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
private fun SettingsNavRow(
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
                    it.role != uniffi.girocrab_core.CategoryRole.NEUTRAL &&
                    !it.editName.equals("Transfer", ignoreCase = true)
            }
            .ifEmpty { categories }
    }
    val subsByParent = remember(categories) {
        categories.filter { it.parentId != null }.groupBy { it.parentId!! }
    }
    var activeParent by remember { mutableStateOf<Category?>(null) }
    val title = booking.merchantName.ifBlank { booking.counterparty.ifBlank { "Transaction" } }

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
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                        }
                    }
                    Column {
                        Text(
                            text = activeParent?.name ?: "Change Category",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = if (activeParent != null) "Choose subcategory" else title,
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
                        Text("Clear")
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
                                        contentDescription = cat.name,
                                        tint = if (selected) Color.White else c,
                                        modifier = Modifier.size(22.dp),
                                    )
                                }
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    text = cat.name,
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
                                contentDescription = cat.name,
                                tint = if (selected) Color.White else parentColor,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Text(
                            text = if (isGeneral) "General (${parent.name})" else cat.name,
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

