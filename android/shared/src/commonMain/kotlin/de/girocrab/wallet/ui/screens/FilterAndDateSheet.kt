package de.girocrab.wallet.ui.screens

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
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.Category
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.FilterList
import androidx.compose.material.icons.rounded.LocalOffer
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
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
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import de.girocrab.wallet.model.ActiveFilter
import de.girocrab.wallet.model.FilterTemplate
import de.girocrab.wallet.model.RecordFilterDirection
import de.girocrab.wallet.model.TimeRange
import de.girocrab.wallet.model.WalletUiState
import de.girocrab.wallet.model.activeFilters
import de.girocrab.wallet.model.label
import de.girocrab.wallet.platform.DatePattern
import de.girocrab.wallet.platform.minusMonths
import de.girocrab.wallet.platform.toUtcMillis
import de.girocrab.wallet.platform.today
import de.girocrab.wallet.platform.tr
import de.girocrab.wallet.platform.utcMillisToDate
import de.girocrab.wallet.ui.components.accountTileColor
import de.girocrab.wallet.ui.theme.WalletEmerald
import de.girocrab.wallet.ui.theme.WalletExpenseRed
import de.girocrab.wallet.ui.theme.WalletIncomeGreen
import kotlinx.datetime.LocalDate
import kotlinx.datetime.Month

private val RollingRanges = listOf(
    TimeRange.DAYS_7,
    TimeRange.DAYS_30,
    TimeRange.WEEKS_12,
    TimeRange.MONTHS_6,
    TimeRange.YEAR_1,
)

private val SteppableRanges = listOf(
    TimeRange.TODAY,
    TimeRange.THIS_WEEK,
    TimeRange.THIS_MONTH,
    TimeRange.THIS_YEAR,
)

private val shortPickerFmt = DatePattern("d MMM yy")

/**
 * 3-tab swipeable bottom period bar:
 * - Left page (0): `7D | 30D | 12W | 6M | 1Y`
 * - Middle page (1, default): `‹  [Today / This Week / This Month / This Year ▾]  ›`
 * - Right page (2): Custom `From — To` date range pickers
 * Plus 3 pager dots underneath and a Filter icon button on the right.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WalletBottomPeriodBar(
    state: WalletUiState,
    showDirectionAndCategory: Boolean,
    onSelectRange: (TimeRange) -> Unit,
    onStepPeriod: (Int) -> Unit,
    onSetCustomRange: (fromIso: String, toIso: String) -> Unit,
    onOpenSheet: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var dropdownExpanded by remember { mutableStateOf(false) }
    var pickingStartDate by remember { mutableStateOf(false) }
    var pickingEndDate by remember { mutableStateOf(false) }

    val activeFilterCount = state.activeFilters(showDirectionAndCategory).size

    Surface(
        modifier = modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surface,
        shadowElevation = 6.dp,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
                .padding(top = 4.dp, bottom = 5.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val isSteppable = state.selectedRange in SteppableRanges
                IconButton(onClick = { onStepPeriod(-1) }, enabled = isSteppable, modifier = Modifier.size(42.dp)) {
                    Icon(Icons.Rounded.ChevronLeft, contentDescription = tr("Previous period", "Voriger Zeitraum"))
                }
                Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.Center) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { dropdownExpanded = true }
                            .padding(horizontal = 10.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = state.activePeriodLabel,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Icon(Icons.Rounded.ArrowDropDown, contentDescription = tr("Choose period", "Zeitraum wählen"), modifier = Modifier.size(20.dp))
                    }
                    DropdownMenu(expanded = dropdownExpanded, onDismissRequest = { dropdownExpanded = false }) {
                        val choose = { range: TimeRange ->
                            dropdownExpanded = false
                            if (range == TimeRange.CUSTOM) pickingStartDate = true else onSelectRange(range)
                        }
                        (SteppableRanges + null + RollingRanges + null + TimeRange.CUSTOM).forEach { option ->
                            if (option == null) {
                                HorizontalDivider()
                            } else {
                                val active = state.selectedRange == option
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = option.label,
                                            fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
                                            color = if (active) WalletEmerald else MaterialTheme.colorScheme.onSurface,
                                        )
                                    },
                                    onClick = { choose(option) },
                                )
                            }
                        }
                    }
                }
                IconButton(
                    onClick = { onStepPeriod(1) },
                    enabled = isSteppable && state.periodOffset < 0,
                    modifier = Modifier.size(42.dp),
                ) {
                    Icon(Icons.Rounded.ChevronRight, contentDescription = tr("Next period", "Nächster Zeitraum"))
                }

                Spacer(Modifier.width(4.dp))

                // Filter Sheet button
                Surface(
                    onClick = onOpenSheet,
                    shape = RoundedCornerShape(10.dp),
                    color = if (activeFilterCount > 0) WalletEmerald else MaterialTheme.colorScheme.surfaceVariant,
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.FilterList,
                            contentDescription = tr("Filters", "Filter"),
                            tint = if (activeFilterCount > 0) Color.White else MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(16.dp),
                        )
                        if (activeFilterCount > 0) {
                            Text(
                                text = "$activeFilterCount",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                            )
                        }
                    }
                }
            }
        }
    }

    if (pickingStartDate) {
        val currentFrom = state.customDateFrom ?: today().minusMonths(1).toString()
        val currentTo = state.customDateTo ?: today().toString()
        val initialMillis = runCatching {
            LocalDate.parse(currentFrom).toUtcMillis()
        }.getOrNull()
        val pickerState = rememberDatePickerState(initialSelectedDateMillis = initialMillis)
        DatePickerDialog(
            onDismissRequest = { pickingStartDate = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        pickerState.selectedDateMillis?.let { ms ->
                            val picked = utcMillisToDate(ms).toString()
                            onSetCustomRange(picked, currentTo)
                        }
                        pickingStartDate = false
                        pickingEndDate = true
                    },
                ) { Text(tr("Next", "Weiter")) }
            },
            dismissButton = {
                TextButton(onClick = { pickingStartDate = false }) { Text(tr("Cancel", "Abbrechen")) }
            },
        ) {
            DatePicker(state = pickerState, title = { Text(tr("First day", "Erster Tag"), Modifier.padding(start = 24.dp, top = 16.dp)) })
        }
    }

    if (pickingEndDate) {
        val currentFrom = state.customDateFrom ?: today().minusMonths(1).toString()
        val currentTo = state.customDateTo ?: today().toString()
        val initialMillis = runCatching {
            LocalDate.parse(currentTo).toUtcMillis()
        }.getOrNull()
        val pickerState = rememberDatePickerState(initialSelectedDateMillis = initialMillis)
        DatePickerDialog(
            onDismissRequest = { pickingEndDate = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        pickerState.selectedDateMillis?.let { ms ->
                            val picked = utcMillisToDate(ms).toString()
                            onSetCustomRange(currentFrom, picked)
                        }
                        pickingEndDate = false
                    },
                ) { Text("OK") }
            },
            dismissButton = {
                TextButton(onClick = { pickingEndDate = false }) { Text(tr("Cancel", "Abbrechen")) }
            },
        ) {
            DatePicker(state = pickerState, title = { Text(tr("Last day", "Letzter Tag"), Modifier.padding(start = 24.dp, top = 16.dp)) })
        }
    }
}

/** Saved filters and the filters in use; a tap switches a saved one on or off, or removes one in use. */
@Composable
fun FilterChipsBar(
    state: WalletUiState,
    forRecords: Boolean,
    onApplyTemplate: (FilterTemplate?) -> Unit,
    onRemoveFilter: (ActiveFilter) -> Unit,
    onClearAllFilters: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // A saved filter in use is named by its own chip
    val saved = state.filterTemplates.firstOrNull { it.id == state.activeFilterTemplateId }
    val filters = if (saved != null) emptyList() else state.activeFilters(forRecords)
    if (state.filterTemplates.isEmpty() && filters.isEmpty()) return

    LazyRow(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        items(filters) { filter ->
            FilterChip(
                selected = true,
                onClick = { onRemoveFilter(filter) },
                trailingIcon = { Icon(Icons.Rounded.Close, contentDescription = tr("Remove filter", "Filter entfernen"), modifier = Modifier.size(15.dp)) },
                label = { Text(filter.label, maxLines = 1) },
            )
        }
        if (filters.size > 1) {
            item { TextButton(onClick = onClearAllFilters) { Text(tr("Clear all", "Alle entfernen")) } }
        }
        items(state.filterTemplates, key = { it.id }) { tpl ->
            val active = tpl == saved
            FilterChip(
                selected = active,
                onClick = { onApplyTemplate(if (active) null else tpl) },
                leadingIcon = { Icon(Icons.Rounded.Bookmark, contentDescription = null, modifier = Modifier.size(15.dp)) },
                label = { Text(tpl.name, fontWeight = if (active) FontWeight.Bold else FontWeight.Medium) },
            )
        }
    }
}

/**
 * Filter Bottom Sheet for Instant Filters (Accounts, Include/Exclude Categories,
 * Include/Exclude Tags, Type, Status) and Saved Filter Templates.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun FilterAndDateSheet(
    state: WalletUiState,
    showDirectionAndCategory: Boolean,
    onDismiss: () -> Unit,
    onApply: (
        range: TimeRange,
        accountIds: Set<Long>,
        direction: RecordFilterDirection,
        includeCategoryIds: Set<Long>,
        excludeCategoryIds: Set<Long>,
        checkedFilter: Boolean?,
        includeTagIds: Set<Long>,
        excludeTagIds: Set<Long>,
    ) -> Unit,
    onApplyTemplate: (FilterTemplate) -> Unit = {},
    onSaveTemplate: (
        name: String,
        accountIds: Set<Long>,
        direction: RecordFilterDirection,
        includeCategoryIds: Set<Long>,
        excludeCategoryIds: Set<Long>,
        checkedFilter: Boolean?,
        includeTagIds: Set<Long>,
        excludeTagIds: Set<Long>,
        existingTemplateId: String?,
    ) -> Unit = { _, _, _, _, _, _, _, _, _ -> },
    onDeleteTemplate: (String) -> Unit = {},
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var selectedAccounts by remember { mutableStateOf(state.selectedAccountIds) }
    var direction by remember { mutableStateOf(state.recordDirection) }
    var includeCategoryIds by remember { mutableStateOf(state.filterIncludeCategoryIds) }
    var excludeCategoryIds by remember { mutableStateOf(state.filterExcludeCategoryIds) }
    var checkedFilter by remember { mutableStateOf(state.filterChecked) }
    var includeTagIds by remember { mutableStateOf(state.filterIncludeTagIds) }
    var excludeTagIds by remember { mutableStateOf(state.filterExcludeTagIds) }

    var expandAccounts by remember { mutableStateOf(true) }
    var expandCategories by remember {
        mutableStateOf(state.filterIncludeCategoryIds.isNotEmpty() || state.filterExcludeCategoryIds.isNotEmpty())
    }
    var expandTags by remember { mutableStateOf(state.filterIncludeTagIds.isNotEmpty() || state.filterExcludeTagIds.isNotEmpty()) }
    var categoryPickerMode by remember { mutableStateOf<Boolean?>(null) } // true = include, false = exclude
    val activeTemplate = remember(state.filterTemplates, state.activeFilterTemplateId) {
        state.filterTemplates.firstOrNull { it.id == state.activeFilterTemplateId }
    }
    var showSaveTemplateDialog by remember { mutableStateOf(false) }
    var newTemplateName by remember { mutableStateOf(activeTemplate?.name ?: "") }
    var deletingTemplate by remember { mutableStateOf<FilterTemplate?>(null) }

    val allFilterableTags = remember(state.tags, state.archivedTags) {
        (state.tags + state.archivedTags).distinctBy { it.id }
    }
    val tagValueLabel = when {
        includeTagIds.isEmpty() && excludeTagIds.isEmpty() -> tr("All", "Alle")
        else -> buildList {
            if (includeTagIds.isNotEmpty()) add("+${includeTagIds.size}")
            if (excludeTagIds.isNotEmpty()) add("−${excludeTagIds.size}")
        }.joinToString(" / ")
    }
    val categoryValueLabel = when {
        includeCategoryIds.isEmpty() && excludeCategoryIds.isEmpty() -> tr("All categories", "Alle Kategorien")
        else -> buildList {
            if (includeCategoryIds.isNotEmpty()) add("+${includeCategoryIds.size}")
            if (excludeCategoryIds.isNotEmpty()) add("−${excludeCategoryIds.size}")
        }.joinToString(" / ")
    }
    val accountValueLabel = when (selectedAccounts.size) {
        0 -> tr("All accounts", "Alle Konten")
        1 -> state.accounts.firstOrNull { it.id in selectedAccounts }?.name ?: tr("1 selected", "1 ausgewählt")
        else -> tr("${selectedAccounts.size} selected", "${selectedAccounts.size} ausgewählt")
    }
    val hasAnyFilter = selectedAccounts.isNotEmpty() ||
        includeCategoryIds.isNotEmpty() ||
        excludeCategoryIds.isNotEmpty() ||
        includeTagIds.isNotEmpty() ||
        excludeTagIds.isNotEmpty() ||
        direction != RecordFilterDirection.ALL ||
        checkedFilter != null

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = tr("Filters", "Filter"),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                )
                TextButton(
                    onClick = {
                        selectedAccounts = emptySet()
                        direction = RecordFilterDirection.ALL
                        includeCategoryIds = emptySet()
                        excludeCategoryIds = emptySet()
                        checkedFilter = null
                        includeTagIds = emptySet()
                        excludeTagIds = emptySet()
                    },
                ) {
                    Text(tr("Reset all", "Zurücksetzen"))
                }
            }

            // Saved Filter Templates
            if (state.filterTemplates.isNotEmpty()) {
                Text(
                    text = tr("Saved filters", "Gespeicherte Filter"),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    state.filterTemplates.forEach { tpl ->
                        val active = state.activeFilterTemplateId == tpl.id
                        FilterChip(
                            selected = active,
                            onClick = {
                                onApplyTemplate(tpl)
                                onDismiss()
                            },
                            leadingIcon = {
                                Icon(Icons.Rounded.Bookmark, contentDescription = null, modifier = Modifier.size(15.dp))
                            },
                            trailingIcon = {
                                Icon(
                                    Icons.Rounded.DeleteOutline,
                                    contentDescription = tr("Delete saved filter", "Gespeicherten Filter löschen"),
                                    tint = WalletExpenseRed,
                                    modifier = Modifier
                                        .size(16.dp)
                                        .clickable { deletingTemplate = tpl },
                                )
                            },
                            label = { Text(tpl.name, fontWeight = if (active) FontWeight.Bold else FontWeight.Medium) },
                        )
                    }
                }
                HorizontalDivider()
            }

            FilterRowHeader(
                icon = Icons.Rounded.AccountBalanceWallet,
                title = tr("Accounts", "Konten"),
                value = accountValueLabel,
                expanded = expandAccounts,
                onClick = { expandAccounts = !expandAccounts },
            )
            if (expandAccounts) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    FilterChip(
                        selected = selectedAccounts.isEmpty(),
                        onClick = { selectedAccounts = emptySet() },
                        label = { Text(tr("All", "Alle")) },
                    )
                    state.accounts.forEachIndexed { idx, acc ->
                        val chosen = acc.id in selectedAccounts
                        FilterChip(
                            selected = chosen,
                            onClick = {
                                selectedAccounts = if (chosen) selectedAccounts - acc.id else selectedAccounts + acc.id
                            },
                            leadingIcon = {
                                Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .clip(CircleShape)
                                        .background(accountTileColor(acc, idx)),
                                )
                            },
                            label = { Text(acc.name) },
                        )
                    }
                }
            }

            HorizontalDivider()

            // Categories: Include + Exclude (works on both Records and Statistics!)
            FilterRowHeader(
                icon = Icons.Rounded.Category,
                title = tr("Categories", "Kategorien"),
                value = categoryValueLabel,
                expanded = expandCategories,
                onClick = { expandCategories = !expandCategories },
            )
            if (expandCategories) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedButton(
                        onClick = { categoryPickerMode = true },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(10.dp),
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, tint = WalletIncomeGreen, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(tr("Include", "Nur diese"), color = WalletIncomeGreen, fontWeight = FontWeight.SemiBold)
                    }
                    OutlinedButton(
                        onClick = { categoryPickerMode = false },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(10.dp),
                    ) {
                        Icon(Icons.Rounded.Remove, contentDescription = null, tint = WalletExpenseRed, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(tr("Exclude", "Ohne diese"), color = WalletExpenseRed, fontWeight = FontWeight.SemiBold)
                    }
                }
                if (includeCategoryIds.isNotEmpty() || excludeCategoryIds.isNotEmpty()) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(0.dp),
                    ) {
                        includeCategoryIds.forEach { cid ->
                            val cName = state.categories.firstOrNull { it.id == cid }?.label ?: "#$cid"
                            FilterChip(
                                selected = true,
                                onClick = { includeCategoryIds = includeCategoryIds - cid },
                                trailingIcon = { Icon(Icons.Rounded.Close, contentDescription = tr("Remove", "Entfernen"), modifier = Modifier.size(14.dp)) },
                                label = { Text("+ $cName", color = WalletIncomeGreen, fontWeight = FontWeight.Bold) },
                            )
                        }
                        excludeCategoryIds.forEach { cid ->
                            val cName = state.categories.firstOrNull { it.id == cid }?.label ?: "#$cid"
                            FilterChip(
                                selected = true,
                                onClick = { excludeCategoryIds = excludeCategoryIds - cid },
                                trailingIcon = { Icon(Icons.Rounded.Close, contentDescription = tr("Remove", "Entfernen"), modifier = Modifier.size(14.dp)) },
                                label = { Text("− $cName", color = WalletExpenseRed, fontWeight = FontWeight.Bold) },
                            )
                        }
                    }
                }
            }

            if (allFilterableTags.isNotEmpty()) {
                HorizontalDivider()

                FilterRowHeader(
                    icon = Icons.Rounded.LocalOffer,
                    title = "Labels",
                    value = tagValueLabel,
                    expanded = expandTags,
                    onClick = { expandTags = !expandTags },
                )
                if (expandTags) {
                    Text(
                        text = tr("Tap once to include, twice to leave out", "Einmal tippen: nur diese. Zweimal tippen: ohne diese."),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(0.dp),
                    ) {
                        allFilterableTags.forEach { tag ->
                            val isInc = tag.id in includeTagIds
                            val isExc = tag.id in excludeTagIds
                            FilterChip(
                                selected = isInc || isExc,
                                onClick = {
                                    when {
                                        !isInc && !isExc -> includeTagIds = includeTagIds + tag.id
                                        isInc -> {
                                            includeTagIds = includeTagIds - tag.id
                                            excludeTagIds = excludeTagIds + tag.id
                                        }
                                        else -> excludeTagIds = excludeTagIds - tag.id
                                    }
                                },
                                label = {
                                    Text(
                                        text = when {
                                            isInc -> "+ ${tag.name}"
                                            isExc -> "− ${tag.name}"
                                            else -> tag.name
                                        },
                                        color = when {
                                            isInc -> WalletIncomeGreen
                                            isExc -> WalletExpenseRed
                                            else -> MaterialTheme.colorScheme.onSurface
                                        },
                                        fontWeight = if (isInc || isExc) FontWeight.Bold else FontWeight.Normal,
                                    )
                                },
                            )
                        }
                    }
                }
            }

            if (showDirectionAndCategory) {
                HorizontalDivider()

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(Icons.Rounded.SwapVert, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
                    Text(tr("Type", "Art"), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                    Spacer(Modifier.weight(1f))
                    RecordFilterDirection.entries.forEach { dir ->
                        FilterChip(
                            selected = direction == dir,
                            onClick = { direction = dir },
                            label = { Text(dir.label) },
                        )
                    }
                }

                HorizontalDivider()

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
                    Text("Status", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                    Spacer(Modifier.weight(1f))
                    FilterChip(
                        selected = checkedFilter == null,
                        onClick = { checkedFilter = null },
                        label = { Text(tr("All", "Alle")) },
                    )
                    FilterChip(
                        selected = checkedFilter == true,
                        onClick = { checkedFilter = true },
                        label = { Text(tr("Confirmed", "Geprüft")) },
                    )
                    FilterChip(
                        selected = checkedFilter == false,
                        onClick = { checkedFilter = false },
                        label = { Text(tr("New", "Neu")) },
                    )
                }
            }

            Spacer(Modifier.height(4.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedButton(
                    onClick = {
                        newTemplateName = activeTemplate?.name ?: ""
                        showSaveTemplateDialog = true
                    },
                    enabled = hasAnyFilter,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp),
                    shape = RoundedCornerShape(12.dp),
                ) {
                    Icon(Icons.Rounded.BookmarkAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(if (activeTemplate != null) tr("Update saved filter", "Gespeicherten Filter ändern") else tr("Save filter", "Filter speichern"), maxLines = 1)
                }
                Button(
                    onClick = {
                        onApply(
                            state.selectedRange,
                            selectedAccounts,
                            direction,
                            includeCategoryIds,
                            excludeCategoryIds,
                            checkedFilter,
                            includeTagIds,
                            excludeTagIds,
                        )
                        onDismiss()
                    },
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp),
                    shape = RoundedCornerShape(12.dp),
                ) {
                    Text(tr("Apply", "Anwenden"), fontWeight = FontWeight.Bold)
                }
            }
            Spacer(Modifier.height(10.dp))
        }
    }

    categoryPickerMode?.let { isInclude ->
        CategoryPickerDialog(
            categories = state.categories,
            selectedId = null,
            title = if (isInclude) tr("Include Category", "Nur diese Kategorie") else tr("Exclude Category", "Ohne diese Kategorie"),
            topLevelOptionLabel = null,
            onDismiss = { categoryPickerMode = null },
            onSelect = { chosen ->
                if (chosen != null) {
                    if (isInclude) {
                        excludeCategoryIds = excludeCategoryIds - chosen
                        includeCategoryIds = includeCategoryIds + chosen
                    } else {
                        includeCategoryIds = includeCategoryIds - chosen
                        excludeCategoryIds = excludeCategoryIds + chosen
                    }
                }
                categoryPickerMode = null
            },
        )
    }

    if (showSaveTemplateDialog) {
        AlertDialog(
            onDismissRequest = { showSaveTemplateDialog = false },
            title = {
                Text(
                    text = if (activeTemplate != null) tr("Update saved filter", "Gespeicherten Filter ändern") else tr("Save filter", "Filter speichern"),
                    fontWeight = FontWeight.Bold,
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = newTemplateName,
                        onValueChange = { newTemplateName = it },
                        label = { Text(tr("Name, for example: without holidays", "Name, zum Beispiel: ohne Urlaub")) },
                        singleLine = true,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    if (activeTemplate != null) {
                        TextButton(
                            onClick = {
                                val nm = newTemplateName.trim()
                                if (nm.isNotBlank()) {
                                    onSaveTemplate(
                                        nm,
                                        selectedAccounts,
                                        direction,
                                        includeCategoryIds,
                                        excludeCategoryIds,
                                        checkedFilter,
                                        includeTagIds,
                                        excludeTagIds,
                                        null,
                                    )
                                    showSaveTemplateDialog = false
                                    onDismiss()
                                }
                            },
                            enabled = newTemplateName.isNotBlank(),
                        ) {
                            Text(tr("Save as a new filter instead", "Als neuen Filter speichern"))
                        }
                    }
                }
            },
            dismissButton = { TextButton(onClick = { showSaveTemplateDialog = false }) { Text(tr("Cancel", "Abbrechen")) } },
            confirmButton = {
                Button(
                    onClick = {
                        val nm = newTemplateName.trim()
                        if (nm.isNotBlank()) {
                            onSaveTemplate(
                                nm,
                                selectedAccounts,
                                direction,
                                includeCategoryIds,
                                excludeCategoryIds,
                                checkedFilter,
                                includeTagIds,
                                excludeTagIds,
                                activeTemplate?.id,
                            )
                            showSaveTemplateDialog = false
                            onDismiss()
                        }
                    },
                    enabled = newTemplateName.isNotBlank(),
                ) {
                    Text(
                        if (activeTemplate != null) tr("Update", "Aktualisieren") else tr("Save & Apply", "Speichern und anwenden"),
                        fontWeight = FontWeight.Bold,
                    )
                }
            },
        )
    }

    deletingTemplate?.let { tpl ->
        AlertDialog(
            onDismissRequest = { deletingTemplate = null },
            title = { Text(tr("Delete \"${tpl.name}\"?", "„${tpl.name}“ löschen?"), fontWeight = FontWeight.Bold) },
            text = { Text(tr("Your records stay as they are.", "Deine Buchungen bleiben unverändert.")) },
            dismissButton = { TextButton(onClick = { deletingTemplate = null }) { Text(tr("Cancel", "Abbrechen")) } },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteTemplate(tpl.id)
                        deletingTemplate = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = WalletExpenseRed),
                ) { Text(tr("Delete", "Löschen"), fontWeight = FontWeight.Bold) }
            },
        )
    }
}

@Composable
private fun FilterRowHeader(
    icon: ImageVector,
    title: String,
    value: String,
    expanded: Boolean,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(10.dp))
        Text(title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            color = WalletEmerald,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.width(4.dp))
        Icon(
            imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp),
        )
    }
}
