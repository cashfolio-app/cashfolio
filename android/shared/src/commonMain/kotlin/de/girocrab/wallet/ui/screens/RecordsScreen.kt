package de.girocrab.wallet.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.CallMerge
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import de.girocrab.wallet.core.Account
import de.girocrab.wallet.core.Booking
import de.girocrab.wallet.core.Category
import de.girocrab.wallet.core.TransactionSplit
import de.girocrab.wallet.model.ActiveFilter
import de.girocrab.wallet.model.FilterTemplate
import de.girocrab.wallet.model.SplitTransferLink
import de.girocrab.wallet.model.WalletUiState
import de.girocrab.wallet.platform.tr
import de.girocrab.wallet.ui.components.formatMoney
import de.girocrab.wallet.ui.components.formatShortDate
import de.girocrab.wallet.ui.theme.WalletAmber
import de.girocrab.wallet.ui.theme.WalletEmerald
import de.girocrab.wallet.ui.theme.WalletExpenseRed
import de.girocrab.wallet.ui.theme.WalletIncomeGreen

@Composable
fun RecordsScreen(
    state: WalletUiState,
    onSearchChange: (String) -> Unit,
    onBookingClick: (Booking) -> Unit,
    onCategoryIconClick: (Booking) -> Unit,
    onToggleChecked: (Long, Boolean) -> Unit,
    onDeleteBookings: (List<Long>) -> Unit,
    onOpenDuplicates: () -> Unit,
    onApplyTemplate: (FilterTemplate?) -> Unit = {},
    onClearAllFilters: () -> Unit = {},
    onRemoveFilter: (ActiveFilter) -> Unit = {},
) {
    val haptic = LocalHapticFeedback.current
    var selectedIds by remember { mutableStateOf<Set<Long>>(emptySet()) }
    var confirmDelete by remember { mutableStateOf(false) }

    val grouped = remember(state.bookings) {
        state.bookings.groupBy { it.bookingDate.take(10) }
            .entries
            .sortedByDescending { it.key }
    }
    val selectionMode = selectedIds.isNotEmpty()

    de.girocrab.wallet.platform.SystemBackHandler(enabled = selectionMode) {
        selectedIds = emptySet()
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // Header: sleek rounded Selection Bar when selecting, Search Bar otherwise
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (selectionMode) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    tonalElevation = 2.dp,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 4.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        IconButton(onClick = { selectedIds = emptySet() }) {
                            Icon(Icons.Rounded.Close, contentDescription = tr("Cancel selection", "Auswahl aufheben"))
                        }
                        Text(
                            text = tr("${selectedIds.size} selected", "${selectedIds.size} ausgewählt"),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.weight(1f),
                        )
                        IconButton(
                            onClick = {
                                val allIds = state.bookings.map { it.id }.toSet()
                                selectedIds = if (selectedIds.size == allIds.size) emptySet() else allIds
                            },
                        ) {
                            Icon(Icons.Rounded.DoneAll, contentDescription = tr("Select all", "Alle auswählen"))
                        }
                        IconButton(onClick = { confirmDelete = true }) {
                            Icon(
                                Icons.Rounded.DeleteOutline,
                                contentDescription = tr("Delete selected", "Auswahl löschen"),
                                tint = WalletExpenseRed,
                            )
                        }
                    }
                }
            } else {
                OutlinedTextField(
                    value = state.searchQuery,
                    onValueChange = onSearchChange,
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text(tr("Search payee, category, note...", "Name, Kategorie, Notiz suchen …")) },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                    trailingIcon = {
                        if (state.searchQuery.isNotEmpty()) {
                            IconButton(onClick = { onSearchChange("") }) {
                                Icon(Icons.Rounded.Close, contentDescription = tr("Clear search", "Suche leeren"))
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                )
            }

            FilterChipsBar(
                state = state,
                forRecords = true,
                onApplyTemplate = onApplyTemplate,
                onClearAllFilters = onClearAllFilters,
                onRemoveFilter = onRemoveFilter,
            )

            if (state.bookings.isNotEmpty()) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    val count = state.bookings.size
                    Text(
                        text = if (count == 1) tr("1 record", "1 Buchung") else tr("$count records", "$count Buchungen"),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    // Amounts in different currencies cannot be added up
                    state.bookings.map { it.currency }.distinct().singleOrNull()?.let { currency ->
                        Text(
                            text = tr("Total ", "Gesamt ") + formatMoney(state.bookings.sumOf { it.amountCents }, currency, state.privacyMode, showPlus = true),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }

            if (state.possibleDuplicates.isNotEmpty()) {
                Card(
                    onClick = onOpenDuplicates,
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = WalletAmber.copy(alpha = 0.16f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CallMerge,
                            contentDescription = null,
                            tint = WalletAmber,
                            modifier = Modifier.size(20.dp),
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = tr("${state.possibleDuplicates.size} ${if (state.possibleDuplicates.size == 1) "record" else "records"} may be there twice. Tap to check.", "${state.possibleDuplicates.size} ${if (state.possibleDuplicates.size == 1) "Buchung ist" else "Buchungen sind"} vielleicht doppelt. Zum Prüfen antippen."),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }

        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            if (grouped.isEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(32.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        text = tr("No matching records", "Keine passenden Buchungen"),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = tr("Try another period or fewer filters.", "Versuch es mit einem anderen Zeitraum oder weniger Filtern."),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 10.dp, end = 10.dp, top = 4.dp, bottom = 76.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    grouped.forEach { (date, dayList) ->
                        item(key = "day_$date") {
                            val dayNet = dayList.sumOf { it.amountCents }
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(14.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
                            ) {
                                Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(bottom = 6.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(
                                            text = formatShortDate(date),
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                        Text(
                                            text = formatMoney(dayNet, state.primaryCurrency, state.privacyMode, showPlus = true),
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.SemiBold,
                                            color = if (dayNet >= 0) WalletIncomeGreen else WalletExpenseRed,
                                        )
                                    }
                                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                    val categoriesById = remember(state.categories) { state.categories.associateBy { it.id } }
                                    val splitLinksByUuid = remember(state.splitTransferLinks) { state.splitTransferLinks.associateBy { it.splitUuid } }
                                    val accountsById = remember(state.accounts) { state.accounts.associateBy { it.id } }
                                    dayList.forEachIndexed { idx, booking ->
                                        val isSelected = booking.id in selectedIds
                                        SwipeableRecordRow(
                                            booking = booking,
                                            splits = state.splitsByBookingId[booking.id].orEmpty(),
                                            categoriesById = categoriesById,
                                            splitLinksByUuid = splitLinksByUuid,
                                            accountsById = accountsById,
                                            privacyMode = state.privacyMode,
                                            isSelected = isSelected,
                                            onClick = {
                                                if (selectionMode) {
                                                    selectedIds = if (isSelected) selectedIds - booking.id else selectedIds + booking.id
                                                } else {
                                                    onBookingClick(booking)
                                                }
                                            },
                                            onLongClick = {
                                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                selectedIds = if (isSelected) selectedIds - booking.id else selectedIds + booking.id
                                            },
                                            onCategoryIconClick = {
                                                if (selectionMode) {
                                                    selectedIds = if (isSelected) selectedIds - booking.id else selectedIds + booking.id
                                                } else {
                                                    onCategoryIconClick(booking)
                                                }
                                            },
                                            onToggleChecked = { onToggleChecked(booking.id, !booking.checked) },
                                        )
                                        if (idx < dayList.lastIndex) {
                                            HorizontalDivider(
                                                modifier = Modifier.padding(start = 52.dp),
                                                color = MaterialTheme.colorScheme.outlineVariant,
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
    if (confirmDelete && selectedIds.isNotEmpty()) {
        val count = selectedIds.size
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = {
                Text(
                    text = if (count == 1) tr("Delete record?", "Buchung löschen?") else tr("Delete $count records?", "$count Buchungen löschen?"),
                    fontWeight = FontWeight.Bold,
                )
            },
            text = {
                Text(tr("This permanently removes the selected ${if (count == 1) "record" else "$count records"} from CashFolio.", "${if (count == 1) "Die ausgewählte Buchung wird" else "Die $count ausgewählten Buchungen werden"} endgültig gelöscht."))
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }) { Text(tr("Cancel", "Abbrechen")) }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val toDelete = selectedIds.toList()
                        confirmDelete = false
                        selectedIds = emptySet()
                        onDeleteBookings(toDelete)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = WalletExpenseRed),
                ) {
                    Text(tr("Delete", "Löschen"), fontWeight = FontWeight.Bold)
                }
            },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SwipeableRecordRow(
    booking: Booking,
    splits: List<TransactionSplit>,
    categoriesById: Map<Long, Category>,
    splitLinksByUuid: Map<String, SplitTransferLink>,
    accountsById: Map<Long, Account>,
    privacyMode: Boolean,
    isSelected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onCategoryIconClick: () -> Unit,
    onToggleChecked: () -> Unit,
) {
    val currentOnToggle by rememberUpdatedState(onToggleChecked)
    val dismissState = rememberSwipeToDismissBoxState(
        confirmValueChange = { value ->
            if (value == SwipeToDismissBoxValue.StartToEnd || value == SwipeToDismissBoxValue.EndToStart) {
                currentOnToggle()
            }
            // Return false so the row smoothly snaps back instead of being removed from the list
            false
        },
        positionalThreshold = { totalDistance -> totalDistance * 0.30f },
    )

    val willConfirm = !booking.checked
    val bgColor by animateColorAsState(
        targetValue = when (dismissState.targetValue) {
            SwipeToDismissBoxValue.StartToEnd, SwipeToDismissBoxValue.EndToStart -> {
                if (willConfirm) WalletEmerald else WalletAmber
            }
            SwipeToDismissBoxValue.Settled -> {
                if (dismissState.dismissDirection == SwipeToDismissBoxValue.Settled) {
                    Color.Transparent
                } else if (willConfirm) WalletEmerald.copy(alpha = 0.75f) else WalletAmber.copy(alpha = 0.75f)
            }
        },
        label = "swipe_bg",
    )

    SwipeToDismissBox(
        state = dismissState,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp)),
        backgroundContent = {
            val isStart = dismissState.dismissDirection == SwipeToDismissBoxValue.StartToEnd
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(bgColor)
                    .padding(horizontal = 16.dp),
                contentAlignment = if (isStart) Alignment.CenterStart else Alignment.CenterEnd,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = if (willConfirm) Icons.Rounded.CheckCircle else Icons.AutoMirrored.Rounded.Undo,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(20.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = if (willConfirm) tr("Confirm", "Geprüft") else tr("Mark as new", "Als neu markieren"),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                    )
                }
            }
        },
        content = {
            RecordRow(
                booking = booking,
                splits = splits,
                categoriesById = categoriesById,
                splitLinksByUuid = splitLinksByUuid,
                accountsById = accountsById,
                privacyMode = privacyMode,
                showDate = false,
                isSelected = isSelected,
                onClick = onClick,
                onLongClick = onLongClick,
                onCategoryIconClick = onCategoryIconClick,
            )
        },
    )
}
