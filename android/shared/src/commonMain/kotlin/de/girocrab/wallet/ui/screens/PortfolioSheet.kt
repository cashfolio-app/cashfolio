package de.girocrab.wallet.ui.screens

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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.ShowChart
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import de.girocrab.wallet.core.Account
import de.girocrab.wallet.investments.PortfolioTracker
import de.girocrab.wallet.investments.PortfolioTrade
import de.girocrab.wallet.investments.SecuritySearchHit
import de.girocrab.wallet.investments.TrackedPosition
import de.girocrab.wallet.platform.SystemBackHandler
import de.girocrab.wallet.platform.formatNumber
import de.girocrab.wallet.platform.formatShares
import de.girocrab.wallet.platform.rememberFilePicker
import de.girocrab.wallet.platform.toCentsOrNull
import de.girocrab.wallet.platform.toUtcMillis
import de.girocrab.wallet.platform.today
import de.girocrab.wallet.platform.tr
import de.girocrab.wallet.platform.utcMillisToDate
import de.girocrab.wallet.ui.components.DiscardChanges
import de.girocrab.wallet.ui.components.Switch
import de.girocrab.wallet.ui.components.formatDateWithYear
import de.girocrab.wallet.ui.components.formatMoney
import de.girocrab.wallet.ui.theme.WalletEmerald
import de.girocrab.wallet.ui.theme.WalletExpenseRed
import de.girocrab.wallet.ui.theme.WalletIncomeGreen
import kotlin.math.roundToLong
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDate

@Composable
fun PortfolioOverviewCard(
    positions: List<TrackedPosition>,
    availableCashCents: Long,
    currency: String,
    privacyMode: Boolean,
    isRefreshing: Boolean,
    onRefreshPrices: () -> Unit,
    onManagePositions: () -> Unit,
) {
    val holdingsValue = positions.sumOf { it.marketValueCents }
    val totalValue = holdingsValue + availableCashCents
    val totalCost = positions.sumOf { it.costBasisCents }
    val totalGain = holdingsValue - totalCost
    val gainPct = if (totalCost > 0L) (totalGain.toDouble() / totalCost.toDouble()) * 100.0 else 0.0

    WalletDashboardCard(
        title = tr("Investments", "Geldanlagen"),
        subtitle = tr("Including ${formatMoney(availableCashCents, currency, privacyMode)} cash", "Davon ${formatMoney(availableCashCents, currency, privacyMode)} Guthaben"),
        trailing = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = onRefreshPrices,
                    enabled = !isRefreshing && positions.isNotEmpty(),
                    modifier = Modifier.size(34.dp),
                ) {
                    if (isRefreshing) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = WalletEmerald)
                    } else {
                        Icon(Icons.Rounded.Refresh, contentDescription = tr("Refresh live prices", "Kurse aktualisieren"), tint = WalletEmerald, modifier = Modifier.size(20.dp))
                    }
                }
                TextButton(onClick = onManagePositions) {
                    Text(if (positions.isEmpty()) tr("Add", "Hinzufügen") else tr("Manage", "Verwalten"))
                }
            }
        },
    ) {
        if (positions.isEmpty()) {
            Text(
                text = tr("Add your ETFs and stocks to see what they are worth today.", "Trag deine ETFs und Aktien ein und sieh, was sie heute wert sind."),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom,
            ) {
                Text(
                    text = formatMoney(totalValue, currency, privacyMode),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                )
                if (totalCost > 0L) {
                    val pos = totalGain >= 0L
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = (if (pos) WalletIncomeGreen else WalletExpenseRed).copy(alpha = 0.14f),
                    ) {
                        Text(
                            text = "${formatMoney(totalGain, currency, privacyMode, showPlus = true)} (${formatNumber(gainPct, 1, plus = true)}${tr("%", " %")})",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = if (pos) WalletIncomeGreen else WalletExpenseRed,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        )
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            positions.take(5).forEachIndexed { idx, p ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(onClick = onManagePositions)
                        .padding(vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(WalletEmerald.copy(alpha = 0.14f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Rounded.ShowChart, contentDescription = null, tint = WalletEmerald, modifier = Modifier.size(18.dp))
                    }
                    Spacer(Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = p.name,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = "${p.symbol} · ${formatNumber(p.shares, 2)} × ${formatMoney(p.lastPriceCents, p.currency, privacyMode)}" +
                                if (p.currency != currency) " (${formatMoney(p.lastPriceEurCents, currency, privacyMode)})" else "",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            text = formatMoney(p.marketValueCents, currency, privacyMode),
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Bold,
                        )
                        if (p.costBasisCents > 0L) {
                            val up = p.gainLossCents >= 0L
                            Text(
                                text = formatNumber(p.gainLossPercent, 1, plus = true) + tr("%", " %"),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = if (up) WalletIncomeGreen else WalletExpenseRed,
                            )
                        }
                    }
                }
                if (idx < minOf(positions.size, 5) - 1) {
                    HorizontalDivider(modifier = Modifier.padding(start = 44.dp), color = MaterialTheme.colorScheme.outlineVariant)
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PortfolioSheet(
    account: Account,
    positions: List<TrackedPosition>,
    trades: List<PortfolioTrade>,
    availableCashCents: Long,
    privacyMode: Boolean,
    isRefreshing: Boolean,
    onDismiss: () -> Unit,
    onSearch: suspend (String) -> Result<List<SecuritySearchHit>>,
    onSetAvailableCash: (accountId: Long, newCashCents: Long) -> Unit,
    onAddPosition: (accountId: Long, symbol: String, name: String, isin: String, shares: Double, avgBuyPriceCents: Long, exactTotalCents: Long?, purchaseDate: String, deductFromCash: Boolean) -> Unit,
    onTradePosition: (accountId: Long, positionId: String, isBuy: Boolean, shares: Double, pricePerShareCents: Long, exactTotalCents: Long?, dateIso: String) -> Unit,
    onEditTrade: (tradeId: String, isBuy: Boolean, shares: Double, totalCents: Long, dateIso: String) -> Unit = { _, _, _, _, _ -> },
    onDeletePosition: (accountId: Long, positionId: String) -> Unit,
    onDeleteTrade: (tradeId: String) -> Unit,
    onRefreshPrices: (Long) -> Unit,
    onImportTradesCsv: (accountId: Long, csvText: String, adjustCash: Boolean, onDone: (String) -> Unit) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var searchQuery by remember { mutableStateOf("") }
    var searchResults by remember { mutableStateOf<List<SecuritySearchHit>>(emptyList()) }
    var isSearching by remember { mutableStateOf(false) }
    var searchError by remember { mutableStateOf<String?>(null) }

    var pickedHit by remember { mutableStateOf<SecuritySearchHit?>(null) }
    var sharesText by remember { mutableStateOf("") }
    var buyPriceText by remember { mutableStateOf("") }
    var totalBuyText by remember { mutableStateOf("") }
    var addPurchaseDate by remember { mutableStateOf(today().toString()) }
    var showAddDatePicker by remember { mutableStateOf(false) }
    var deductFromCash by remember { mutableStateOf(true) }
    var tradingPosition by remember { mutableStateOf<Pair<TrackedPosition, Boolean>?>(null) }
    var editingCash by remember { mutableStateOf(false) }
    var confirmingDeletePosition by remember { mutableStateOf<TrackedPosition?>(null) }
    var confirmingDeleteTrade by remember { mutableStateOf<PortfolioTrade?>(null) }
    var editingTrade by remember { mutableStateOf<PortfolioTrade?>(null) }

    var pendingCsvText by remember { mutableStateOf<String?>(null) }
    var pendingCsvPreviewCount by remember { mutableStateOf(0) }
    var pendingCsvAdjustCash by remember { mutableStateOf(false) }
    var csvStatusMsg by remember { mutableStateOf<String?>(null) }

    val csvPicker = rememberFilePicker { picked ->
        val text = picked.getOrNull()?.bytes?.decodeToString()
        if (text.isNullOrBlank()) {
            csvStatusMsg = tr("Could not read CSV file", "CSV-Datei konnte nicht gelesen werden")
        } else {
            val parsed = PortfolioTracker.parsePortfolioTradesCsv(text)
            if (parsed.isEmpty()) {
                csvStatusMsg = tr("No valid trades found. Columns: date,type,isin,symbol,name,shares,price_eur,fees_eur", "Keine gültigen Käufe oder Verkäufe gefunden. Nötige Spalten: date,type,isin,symbol,name,shares,price_eur,fees_eur")
            } else {
                pendingCsvText = text
                pendingCsvPreviewCount = parsed.size
                pendingCsvAdjustCash = false
                csvStatusMsg = null
            }
        }
    }

    val holdingsValue = positions.sumOf { it.marketValueCents }
    val totalValue = availableCashCents + holdingsValue

    // Choosing a security is a step of its own, back returns to the search
    val typed = pickedHit != null && (sharesText.isNotBlank() || buyPriceText.isNotBlank() || totalBuyText.isNotBlank())
    var askDiscard by remember { mutableStateOf(false) }
    val clearPick = {
        pickedHit = null
        sharesText = ""
        buyPriceText = ""
        totalBuyText = ""
        askDiscard = false
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        properties = ModalBottomSheetProperties(shouldDismissOnBackPress = pickedHit == null),
    ) {
        SystemBackHandler(enabled = pickedHit != null && !typed, onBack = clearPick)
        DiscardChanges(typed, askDiscard, { askDiscard = it }, clearPick)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = account.name,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = tr("ETFs and stocks", "ETFs und Aktien"),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (positions.isNotEmpty()) {
                    TextButton(onClick = { onRefreshPrices(account.id) }, enabled = !isRefreshing) {
                        if (isRefreshing) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        } else {
                            Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                        }
                        Spacer(Modifier.width(4.dp))
                        Text(tr("Update prices", "Kurse aktualisieren"))
                    }
                }
            }

            // Available Cash + Holdings Summary Banner
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Surface(
                    onClick = { editingCash = true },
                    shape = RoundedCornerShape(12.dp),
                    color = WalletEmerald.copy(alpha = 0.14f),
                    modifier = Modifier.weight(1f),
                ) {
                    Column(modifier = Modifier.padding(10.dp)) {
                        Text(tr("Cash · tap to change", "Guthaben · ändern"), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(
                            text = formatMoney(availableCashCents, account.currency, privacyMode),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = WalletEmerald,
                        )
                    }
                }
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                    modifier = Modifier.weight(1f),
                ) {
                    Column(modifier = Modifier.padding(10.dp)) {
                        Text(tr("Invested", "Investiert"), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            text = formatMoney(holdingsValue, account.currency, privacyMode),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }

            Text(tr("Your investments", "Deine Anlagen"), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            if (positions.isEmpty()) {
                Text(
                    text = tr("None yet. Search below to add the first one.", "Noch keine. Such unten nach deiner ersten."),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                positions.forEach { p ->
                    val posTrades = trades
                        .filter { it.accountId == account.id && it.symbol.equals(p.symbol, ignoreCase = true) }
                        .sortedByDescending { it.dateIso }
                    var showTrades by remember(p.id) { mutableStateOf(false) }
                    Card(
                        shape = RoundedCornerShape(12.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { showTrades = !showTrades },
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(p.name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(
                                        text = "${p.symbol} · ${formatShares(p.shares)} × ${formatMoney(p.lastPriceCents, p.currency, privacyMode)}" +
                                            if (p.currency != account.currency) " (≈ ${formatMoney(p.lastPriceEurCents, account.currency, privacyMode)})" else "",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    if (p.costBasisCents > 0L) {
                                        val up = p.gainLossCents >= 0L
                                        Text(
                                            text = "${formatMoney(p.gainLossCents, account.currency, privacyMode, showPlus = true)} (${formatNumber(p.gainLossPercent, 1, plus = true)}${tr("%", " %")})",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = if (up) WalletIncomeGreen else WalletExpenseRed,
                                        )
                                    }
                                    Text(
                                        text = if (posTrades.isNotEmpty()) {
                                            tr("${posTrades.size} trade${if (posTrades.size == 1) "" else "s"} · ${if (showTrades) "tap to hide" else "tap for history"}", "${posTrades.size} ${if (posTrades.size == 1) "Order" else "Orders"} · ${if (showTrades) "ausblenden" else "anzeigen"}")
                                        } else {
                                            if (showTrades) tr("tap to hide details", "Details ausblenden") else tr("tap for details", "Details anzeigen")
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = WalletEmerald,
                                    )
                                }
                                Text(
                                    text = formatMoney(p.marketValueCents, account.currency, privacyMode),
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Bold,
                                )
                                Icon(
                                    imageVector = if (showTrades) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                    contentDescription = if (showTrades) tr("Collapse", "Einklappen") else tr("Expand", "Ausklappen"),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(start = 4.dp).size(20.dp),
                                )
                                // Positions with linked trade transactions can only be removed by deleting their trades
                                if (posTrades.isEmpty()) {
                                    IconButton(
                                        onClick = { confirmingDeletePosition = p },
                                        modifier = Modifier.size(34.dp),
                                    ) {
                                        Icon(Icons.Rounded.DeleteOutline, contentDescription = tr("Delete", "Löschen"), tint = WalletExpenseRed, modifier = Modifier.size(18.dp))
                                    }
                                }
                            }
                            // Buy / Sell right below the ETF header so they always stay visually attached to this ETF
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Button(
                                    onClick = { tradingPosition = p to true },
                                    colors = ButtonDefaults.buttonColors(containerColor = WalletIncomeGreen),
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(38.dp),
                                ) {
                                    Text(tr("Buy ${p.symbol}", "Kaufen"), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                OutlinedButton(
                                    onClick = { tradingPosition = p to false },
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = WalletExpenseRed),
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(38.dp),
                                ) {
                                    Text(tr("Sell ${p.symbol}", "Verkaufen"), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                            if (showTrades) {
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                if (posTrades.isEmpty()) {
                                    Text(
                                        text = tr("Added ${p.purchaseDate.ifBlank { "earlier" }} · Avg buy: ${formatMoney(p.avgBuyPriceCents, account.currency, privacyMode)} · Total cost: ${formatMoney(p.costBasisCents, account.currency, privacyMode)}\n(Pre-existing holding without individual trade history—future buys/sells will appear here.)", "Hinzugefügt: ${p.purchaseDate.ifBlank { "früher" }} · Kaufkurs im Schnitt: ${formatMoney(p.avgBuyPriceCents, account.currency, privacyMode)} · Gezahlt: ${formatMoney(p.costBasisCents, account.currency, privacyMode)}\nEinzelne Käufe sind hier nicht bekannt. Neue Käufe und Verkäufe erscheinen hier."),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                } else {
                                    posTrades.forEach { tr ->
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(8.dp))
                                                .clickable { editingTrade = tr }
                                                .padding(vertical = 2.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = "${if (tr.isBuy) tr("Buy", "Kauf") else tr("Sell", "Verkauf")} ${formatShares(tr.shares)} · ${formatDateWithYear(tr.dateIso)}",
                                                    style = MaterialTheme.typography.labelMedium,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = if (tr.isBuy) WalletIncomeGreen else WalletExpenseRed,
                                                )
                                                Text(
                                                    text = formatMoney(tr.totalCents, account.currency, privacyMode) +
                                                        if (tr.bookingId != null) tr(" · In your records", " · In deinen Buchungen") else "",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                )
                                            }
                                            IconButton(
                                                onClick = { editingTrade = tr },
                                                modifier = Modifier.size(30.dp),
                                            ) {
                                                Icon(Icons.Rounded.Edit, contentDescription = tr("Edit trade", "Order bearbeiten"), tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(16.dp))
                                            }
                                            IconButton(
                                                onClick = { confirmingDeleteTrade = tr },
                                                modifier = Modifier.size(30.dp),
                                            ) {
                                                Icon(Icons.Rounded.DeleteOutline, contentDescription = tr("Delete trade", "Order löschen"), tint = WalletExpenseRed, modifier = Modifier.size(16.dp))
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            HorizontalDivider()

            // Add new ETF / Stock search
            Text(tr("Add an ETF or stock", "ETF oder Aktie hinzufügen"), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    modifier = Modifier.weight(1f),
                    label = { Text(tr("Name, ISIN or ticker", "Name, ISIN oder Kürzel")) },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                )
                Button(
                    onClick = {
                        if (searchQuery.isBlank()) return@Button
                        isSearching = true
                        searchError = null
                        pickedHit = null
                        scope.launch {
                            val res = onSearch(searchQuery)
                            isSearching = false
                            res.onSuccess { searchResults = it }
                                .onFailure { searchError = it.message ?: tr("Search failed", "Suche fehlgeschlagen") }
                        }
                    },
                    enabled = !isSearching && searchQuery.isNotBlank(),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.height(54.dp),
                ) {
                    if (isSearching) {
                        CircularProgressIndicator(color = Color.White, modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                    } else {
                        Icon(Icons.Rounded.Search, contentDescription = tr("Search", "Suchen"))
                    }
                }
            }

            searchError?.let { err ->
                Text(err, style = MaterialTheme.typography.bodySmall, color = WalletExpenseRed)
            }

            if (pickedHit == null && searchResults.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    searchResults.take(6).forEach { hit ->
                        Surface(
                            onClick = { pickedHit = hit },
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(hit.name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text("${hit.symbol} · ${hit.exchange} · ${hit.quoteType}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Icon(Icons.Rounded.Add, contentDescription = tr("Select", "Auswählen"), tint = WalletEmerald)
                            }
                        }
                    }
                }
            }

            pickedHit?.let { hit ->
                Card(
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = WalletEmerald.copy(alpha = 0.12f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(hit.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                Text("${hit.symbol} · ${hit.exchange}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            TextButton(onClick = { pickedHit = null }) { Text(tr("Change", "Ändern")) }
                        }
                        OutlinedTextField(
                            value = sharesText,
                            onValueChange = { next ->
                                sharesText = next
                                val s = next.replace(',', '.').toDoubleOrNull()
                                val p = buyPriceText.replace(',', '.').toDoubleOrNull()
                                val t = totalBuyText.replace(',', '.').toDoubleOrNull()
                                if (s != null && s > 0.0) {
                                    if (p != null && p > 0.0) {
                                        totalBuyText = formatNumber(s * p, 2)
                                    } else if (t != null && t > 0.0) {
                                        buyPriceText = formatNumber(t / s, 4)
                                    }
                                }
                            },
                            modifier = Modifier.fillMaxWidth(),
                            label = { Text(tr("Shares", "Anteile")) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            shape = RoundedCornerShape(10.dp),
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = buyPriceText,
                                onValueChange = { next ->
                                    buyPriceText = next
                                    val s = sharesText.replace(',', '.').toDoubleOrNull()
                                    val p = next.replace(',', '.').toDoubleOrNull()
                                    if (s != null && s > 0.0 && p != null && p > 0.0) {
                                        totalBuyText = formatNumber(s * p, 2)
                                    }
                                },
                                modifier = Modifier.weight(1f),
                                label = { Text(tr("Price per share", "Kurs pro Anteil")) },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                singleLine = true,
                                shape = RoundedCornerShape(10.dp),
                            )
                            OutlinedTextField(
                                value = totalBuyText,
                                onValueChange = { next ->
                                    totalBuyText = next
                                    val s = sharesText.replace(',', '.').toDoubleOrNull()
                                    val t = next.replace(',', '.').toDoubleOrNull()
                                    if (s != null && s > 0.0 && t != null && t > 0.0) {
                                        buyPriceText = formatNumber(t / s, 4)
                                    }
                                },
                                modifier = Modifier.weight(1f),
                                label = { Text(tr("Total (EUR)", "Summe (€)")) },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                singleLine = true,
                                shape = RoundedCornerShape(10.dp),
                            )
                        }
                        OutlinedButton(
                            onClick = { showAddDatePicker = true },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(10.dp),
                        ) {
                            Icon(Icons.Rounded.CalendarMonth, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(tr("Bought ${formatDateWithYear(addPurchaseDate)}", "Gekauft: ${formatDateWithYear(addPurchaseDate)}"))
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(tr("Pay from the cash in this account", "Vom Guthaben dieses Kontos bezahlen"), style = MaterialTheme.typography.bodySmall)
                            Switch(
                                checked = deductFromCash,
                                onCheckedChange = { deductFromCash = it },
                            )
                        }
                        Button(
                            onClick = {
                                val shares = sharesText.replace(',', '.').toDoubleOrNull() ?: 0.0
                                val buyCents = ((buyPriceText.replace(',', '.').toDoubleOrNull() ?: 0.0) * 100.0).roundToLong()
                                val exactTotalCents = totalBuyText.replace(',', '.').toDoubleOrNull()
                                    ?.takeIf { it > 0.0 }
                                    ?.let { (it * 100.0).roundToLong() }
                                if (shares > 0.0) {
                                    val maybeIsin = if (searchQuery.trim().length == 12) searchQuery.trim().uppercase() else ""
                                    onAddPosition(account.id, hit.symbol, hit.name, maybeIsin, shares, buyCents, exactTotalCents, addPurchaseDate, deductFromCash)
                                    pickedHit = null
                                    searchResults = emptyList()
                                    searchQuery = ""
                                    sharesText = ""
                                    buyPriceText = ""
                                    totalBuyText = ""
                                    addPurchaseDate = today().toString()
                                }
                            },
                            enabled = (sharesText.replace(',', '.').toDoubleOrNull() ?: 0.0) > 0.0,
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(10.dp),
                        ) {
                            Text(if (deductFromCash) tr("Buy", "Kaufen") else tr("Add", "Hinzufügen"), fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            TextButton(onClick = { csvPicker.launch() }, enabled = !isRefreshing) {
                Icon(Icons.Rounded.UploadFile, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text(tr("Import trades from a CSV file", "Orders aus CSV-Datei importieren"))
            }
            csvStatusMsg?.let { msg ->
                Text(
                    text = msg,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Spacer(Modifier.height(16.dp))
        }
    }

    tradingPosition?.let { (pos, isBuy) ->
        TradePositionDialog(
            position = pos,
            isBuy = isBuy,
            availableCashCents = availableCashCents,
            privacyMode = privacyMode,
            onDismiss = { tradingPosition = null },
            onConfirm = { shares, priceCents, exactTotalCents, dateIso ->
                onTradePosition(account.id, pos.id, isBuy, shares, priceCents, exactTotalCents, dateIso)
                tradingPosition = null
            },
        )
    }

    if (showAddDatePicker) {
        val initialMillis = runCatching {
            LocalDate.parse(addPurchaseDate).toUtcMillis()
        }.getOrNull()
        val pickerState = rememberDatePickerState(initialSelectedDateMillis = initialMillis)
        DatePickerDialog(
            onDismissRequest = { showAddDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        pickerState.selectedDateMillis?.let { ms ->
                            addPurchaseDate = utcMillisToDate(ms)
                                .toString()
                        }
                        showAddDatePicker = false
                    },
                ) { Text("OK") }
            },
            dismissButton = {
                TextButton(onClick = { showAddDatePicker = false }) { Text(tr("Cancel", "Abbrechen")) }
            },
        ) { DatePicker(state = pickerState) }
    }

    if (pendingCsvText != null) {
        AlertDialog(
            onDismissRequest = { pendingCsvText = null },
            title = { Text(tr("Import trades", "Orders importieren"), fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = tr("Found $pendingCsvPreviewCount trade${if (pendingCsvPreviewCount == 1) "" else "s"} in the CSV file. Missing tickers will be resolved automatically from ISIN (preferring XETRA .DE in EUR).", "$pendingCsvPreviewCount ${if (pendingCsvPreviewCount == 1) "Order" else "Orders"} in der Datei gefunden. Fehlende Kürzel sucht CashFolio anhand der ISIN, möglichst bei XETRA in Euro."),
                        style = MaterialTheme.typography.bodySmall,
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { pendingCsvAdjustCash = !pendingCsvAdjustCash },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(
                            checked = pendingCsvAdjustCash,
                            onCheckedChange = { pendingCsvAdjustCash = it },
                        )
                        Column {
                            Text(tr("Change the cash by these trades", "Guthaben entsprechend anpassen"), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                            Text(
                                tr("Leave it off for old trades you already paid for.", "Lass das aus, wenn es um alte, längst bezahlte Käufe geht."),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingCsvText = null }) { Text(tr("Cancel", "Abbrechen")) }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val csv = pendingCsvText ?: return@Button
                        pendingCsvText = null
                        onImportTradesCsv(account.id, csv, pendingCsvAdjustCash) { result ->
                            csvStatusMsg = result
                        }
                    },
                ) {
                    Text(tr("Import $pendingCsvPreviewCount trades", "$pendingCsvPreviewCount Orders importieren"), fontWeight = FontWeight.Bold)
                }
            },
        )
    }

    confirmingDeletePosition?.let { pos ->
        AlertDialog(
            onDismissRequest = { confirmingDeletePosition = null },
            title = { Text(tr("Delete ${pos.symbol}?", "${pos.symbol} löschen?"), fontWeight = FontWeight.Bold) },
            text = { Text(tr("Remove ${pos.name} from tracked positions?", "${pos.name} aus deinen Anlagen entfernen?")) },
            dismissButton = { TextButton(onClick = { confirmingDeletePosition = null }) { Text(tr("Cancel", "Abbrechen")) } },
            confirmButton = {
                Button(
                    onClick = {
                        onDeletePosition(account.id, pos.id)
                        confirmingDeletePosition = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = WalletExpenseRed),
                ) { Text(tr("Delete", "Löschen"), fontWeight = FontWeight.Bold) }
            },
        )
    }

    confirmingDeleteTrade?.let { tr ->
        val day = formatDateWithYear(tr.dateIso)
        val total = formatMoney(tr.totalCents, account.currency, privacyMode)
        AlertDialog(
            onDismissRequest = { confirmingDeleteTrade = null },
            title = { Text(tr("Delete ${if (tr.isBuy) "Buy" else "Sell"} ${tr.symbol}?", "${if (tr.isBuy) "Kauf" else "Verkauf"} von ${tr.symbol} löschen?"), fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    if (tr.bookingId != null) {
                        tr(
                            "Remove this trade of $day ($total) and its record?",
                            "Datum: $day, Betrag: $total. Die zugehörige Buchung wird auch gelöscht.",
                        )
                    } else {
                        tr("Remove this trade of $day ($total)?", "Datum: $day, Betrag: $total.")
                    },
                )
            },
            dismissButton = { TextButton(onClick = { confirmingDeleteTrade = null }) { Text(tr("Cancel", "Abbrechen")) } },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteTrade(tr.id)
                        confirmingDeleteTrade = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = WalletExpenseRed),
                ) { Text(tr("Delete", "Löschen"), fontWeight = FontWeight.Bold) }
            },
        )
    }

    editingTrade?.let { tr ->
        EditTradeDialog(
            trade = tr,
            onDismiss = { editingTrade = null },
            onSave = { isBuy, shares, totalCents, dateIso ->
                onEditTrade(tr.id, isBuy, shares, totalCents, dateIso)
                editingTrade = null
            },
        )
    }

    if (editingCash) {
        var cashInput by remember { mutableStateOf(formatNumber(availableCashCents / 100.0, 2)) }
        AlertDialog(
            onDismissRequest = { editingCash = false },
            title = { Text(tr("Cash", "Guthaben"), fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = tr("Tip: Transferring money into or out of ${account.name} updates this automatically.", "Tipp: Bei Umbuchungen von oder auf ${account.name} passt sich das Guthaben von selbst an."),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    OutlinedTextField(
                        value = cashInput,
                        onValueChange = { cashInput = it },
                        label = { Text(tr("Amount (${account.currency})", "Betrag (${account.currency})")) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                    )
                }
            },
            dismissButton = { TextButton(onClick = { editingCash = false }) { Text(tr("Cancel", "Abbrechen")) } },
            confirmButton = {
                Button(
                    onClick = {
                        cashInput.toCentsOrNull()?.let { onSetAvailableCash(account.id, it) }
                        editingCash = false
                    },
                    enabled = cashInput.toCentsOrNull() != null,
                ) { Text(tr("Save", "Speichern")) }
            },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TradePositionDialog(
    position: TrackedPosition,
    isBuy: Boolean,
    availableCashCents: Long,
    privacyMode: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (shares: Double, pricePerShareCents: Long, exactTotalCents: Long?, dateIso: String) -> Unit,
) {
    var sharesText by remember { mutableStateOf("") }
    var priceText by remember {
        mutableStateOf(
            if (position.lastPriceEurCents > 0L) formatNumber(position.lastPriceEurCents / 100.0, 2) else "",
        )
    }
    var totalText by remember { mutableStateOf("") }
    var dateIso by remember { mutableStateOf(today().toString()) }
    var showDatePicker by remember { mutableStateOf(false) }
    val shares = sharesText.replace(',', '.').toDoubleOrNull() ?: 0.0
    val priceCents = ((priceText.replace(',', '.').toDoubleOrNull() ?: 0.0) * 100.0).roundToLong()
    val exactTotalCents = totalText.replace(',', '.').toDoubleOrNull()
        ?.takeIf { it > 0.0 }
        ?.let { (it * 100.0).roundToLong() }
    val totalCents = exactTotalCents ?: (shares * priceCents).roundToLong()

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = if (isBuy) tr("Buy ${position.symbol}", "${position.symbol} kaufen") else tr("Sell ${position.symbol}", "${position.symbol} verkaufen"),
                fontWeight = FontWeight.Bold,
            )
        },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = tr("${position.name} (Currently ${formatShares(position.shares)} shares)", "${position.name} (aktuell ${formatShares(position.shares)} Anteile)"),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedTextField(
                    value = sharesText,
                    onValueChange = { next ->
                        sharesText = next
                        val s = next.replace(',', '.').toDoubleOrNull()
                        val p = priceText.replace(',', '.').toDoubleOrNull()
                        val t = totalText.replace(',', '.').toDoubleOrNull()
                        if (s != null && s > 0.0) {
                            if (p != null && p > 0.0) {
                                totalText = formatNumber(s * p, 2)
                            } else if (t != null && t > 0.0) {
                                priceText = formatNumber(t / s, 4)
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(if (isBuy) tr("Shares to buy", "Anzahl") else tr("Shares to sell", "Anzahl")) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    shape = RoundedCornerShape(10.dp),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = priceText,
                        onValueChange = { next ->
                            priceText = next
                            val s = sharesText.replace(',', '.').toDoubleOrNull()
                            val p = next.replace(',', '.').toDoubleOrNull()
                            if (s != null && s > 0.0 && p != null && p > 0.0) {
                                totalText = formatNumber(s * p, 2)
                            }
                        },
                        modifier = Modifier.weight(1f),
                        label = { Text(tr("Price per share", "Kurs pro Anteil")) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        shape = RoundedCornerShape(10.dp),
                    )
                    OutlinedTextField(
                        value = totalText,
                        onValueChange = { next ->
                            totalText = next
                            val s = sharesText.replace(',', '.').toDoubleOrNull()
                            val t = next.replace(',', '.').toDoubleOrNull()
                            if (s != null && s > 0.0 && t != null && t > 0.0) {
                                priceText = formatNumber(t / s, 4)
                            }
                        },
                        modifier = Modifier.weight(1f),
                        label = { Text(tr("Total (EUR)", "Summe (€)")) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        shape = RoundedCornerShape(10.dp),
                    )
                }
                OutlinedButton(
                    onClick = { showDatePicker = true },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp),
                ) {
                    Icon(Icons.Rounded.CalendarMonth, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(tr("Date: ${formatDateWithYear(dateIso)}", "Datum: ${formatDateWithYear(dateIso)}"))
                }
                if (isBuy) {
                    Text(
                        text = tr("Available cash: ${formatMoney(availableCashCents, "EUR", privacyMode)}", "Verfügbares Guthaben: ${formatMoney(availableCashCents, "EUR", privacyMode)}"),
                        style = MaterialTheme.typography.labelMedium,
                        color = if (totalCents > availableCashCents) WalletExpenseRed else WalletEmerald,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
                if (!isBuy && shares > position.shares + 0.0001) {
                    Text(tr("You don't have that many shares", "So viele Anteile hast du nicht"), style = MaterialTheme.typography.labelMedium, color = WalletExpenseRed)
                }
                if (totalCents > 0L) {
                    Text(
                        text = "${if (isBuy) tr("You pay", "Du zahlst") else tr("You get", "Du bekommst")}: ${formatMoney(totalCents, "EUR")}",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = if (isBuy) WalletIncomeGreen else WalletExpenseRed,
                    )
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(tr("Cancel", "Abbrechen")) }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(shares, priceCents, exactTotalCents, dateIso) },
                enabled = shares > 0.0 && totalCents > 0L && (isBuy || shares <= position.shares + 0.0001),
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (isBuy) WalletIncomeGreen else WalletExpenseRed,
                ),
            ) {
                Text(if (isBuy) tr("Buy", "Kaufen") else tr("Sell", "Verkaufen"), fontWeight = FontWeight.Bold)
            }
        },
    )

    if (showDatePicker) {
        val initialMillis = runCatching {
            LocalDate.parse(dateIso).toUtcMillis()
        }.getOrNull()
        val pickerState = rememberDatePickerState(initialSelectedDateMillis = initialMillis)
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        pickerState.selectedDateMillis?.let { ms ->
                            dateIso = utcMillisToDate(ms)
                                .toString()
                        }
                        showDatePicker = false
                    },
                ) { Text("OK") }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) { Text(tr("Cancel", "Abbrechen")) }
            },
        ) { DatePicker(state = pickerState) }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EditTradeDialog(
    trade: PortfolioTrade,
    onDismiss: () -> Unit,
    onSave: (isBuy: Boolean, shares: Double, totalCents: Long, dateIso: String) -> Unit,
) {
    var isBuy by remember(trade.id) { mutableStateOf(trade.isBuy) }
    var sharesText by remember(trade.id) {
        mutableStateOf(formatShares(trade.shares))
    }
    val initialPrice = if (trade.shares > 0.0) (trade.totalCents / 100.0) / trade.shares else 0.0
    var priceText by remember(trade.id) {
        mutableStateOf(formatShares(initialPrice))
    }
    var totalText by remember(trade.id) {
        mutableStateOf(formatNumber(trade.totalCents / 100.0, 2))
    }
    var dateIso by remember(trade.id) { mutableStateOf(trade.dateIso) }
    var showDatePicker by remember { mutableStateOf(false) }

    val shares = sharesText.replace(',', '.').toDoubleOrNull() ?: 0.0
    val totalCents = ((totalText.replace(',', '.').toDoubleOrNull() ?: -1.0) * 100.0).roundToLong()

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(tr("Edit trade", "Order bearbeiten"), fontWeight = FontWeight.Bold) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(trade.name, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = isBuy,
                        onClick = { isBuy = true },
                        label = { Text(tr("Buy", "Kaufen")) },
                    )
                    FilterChip(
                        selected = !isBuy,
                        onClick = { isBuy = false },
                        label = { Text(tr("Sell", "Verkaufen")) },
                    )
                }
                OutlinedTextField(
                    value = sharesText,
                    onValueChange = { v ->
                        sharesText = v
                        val s = v.replace(',', '.').toDoubleOrNull() ?: 0.0
                        val p = priceText.replace(',', '.').toDoubleOrNull() ?: 0.0
                        if (s > 0.0 && p > 0.0) {
                            totalText = formatNumber(s * p, 2)
                        }
                    },
                    label = { Text(tr("Shares", "Anteile")) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = priceText,
                        onValueChange = { v ->
                            priceText = v
                            val p = v.replace(',', '.').toDoubleOrNull() ?: 0.0
                            val s = sharesText.replace(',', '.').toDoubleOrNull() ?: 0.0
                            if (s > 0.0 && p > 0.0) {
                                totalText = formatNumber(s * p, 2)
                            }
                        },
                        label = { Text(tr("Price per share", "Kurs pro Anteil")) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedTextField(
                        value = totalText,
                        onValueChange = { v ->
                            totalText = v
                            val t = v.replace(',', '.').toDoubleOrNull() ?: 0.0
                            val s = sharesText.replace(',', '.').toDoubleOrNull() ?: 0.0
                            if (s > 0.0 && t > 0.0) {
                                priceText = formatNumber(t / s, 4).trimEnd('0').trimEnd('.')
                            }
                        },
                        label = { Text(tr("Total (EUR)", "Summe (€)")) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(1f),
                    )
                }
                OutlinedButton(
                    onClick = { showDatePicker = true },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp),
                ) {
                    Icon(Icons.Rounded.CalendarMonth, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(tr("Date: ${formatDateWithYear(dateIso)}", "Datum: ${formatDateWithYear(dateIso)}"))
                }
                if (trade.bookingId != null) {
                    Text(
                        text = tr("Also changes the linked record.", "Ändert auch die zugehörige Buchung."),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(tr("Cancel", "Abbrechen")) }
        },
        confirmButton = {
            Button(
                onClick = { onSave(isBuy, shares, totalCents, dateIso) },
                enabled = shares > 0.0 && totalCents >= 0L,
            ) {
                Text(tr("Save", "Speichern"), fontWeight = FontWeight.Bold)
            }
        },
    )

    if (showDatePicker) {
        val initialMillis = runCatching {
            LocalDate.parse(dateIso).toUtcMillis()
        }.getOrNull()
        val pickerState = rememberDatePickerState(initialSelectedDateMillis = initialMillis)
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        pickerState.selectedDateMillis?.let { ms ->
                            dateIso = utcMillisToDate(ms)
                                .toString()
                        }
                        showDatePicker = false
                    },
                ) { Text("OK") }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) { Text(tr("Cancel", "Abbrechen")) }
            },
        ) { DatePicker(state = pickerState) }
    }
}
