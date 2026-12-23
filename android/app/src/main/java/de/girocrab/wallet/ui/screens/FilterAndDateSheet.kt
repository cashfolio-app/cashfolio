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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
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
import androidx.compose.material.icons.rounded.CalendarMonth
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
import androidx.compose.runtime.LaunchedEffect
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
import de.girocrab.wallet.model.FilterTemplate
import de.girocrab.wallet.model.RecordFilterDirection
import de.girocrab.wallet.model.TimeRange
import de.girocrab.wallet.model.WalletUiState
import de.girocrab.wallet.ui.components.accountTileColor
import de.girocrab.wallet.ui.theme.WalletEmerald
import de.girocrab.wallet.ui.theme.WalletExpenseRed
import de.girocrab.wallet.ui.theme.WalletIncomeGreen
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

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

private val shortPickerFmt = DateTimeFormatter.ofPattern("d MMM yy", Locale.ENGLISH)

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
    val initialPage = when (state.selectedRange) {
        in RollingRanges -> 0
        TimeRange.CUSTOM -> 2
        else -> 1
    }
    val pagerState = rememberPagerState(initialPage = initialPage) { 3 }
    var lastRollingRange by remember {
        mutableStateOf(if (state.selectedRange in RollingRanges) state.selectedRange else TimeRange.DAYS_30)
    }
    var lastSteppableRange by remember {
        mutableStateOf(if (state.selectedRange in SteppableRanges) state.selectedRange else TimeRange.THIS_MONTH)
    }
    LaunchedEffect(state.selectedRange) {
        when (state.selectedRange) {
            in RollingRanges -> lastRollingRange = state.selectedRange
            in SteppableRanges -> lastSteppableRange = state.selectedRange
            else -> {}
        }
    }
    // Swiping between panes immediately activates that pane's date filter
    LaunchedEffect(pagerState.settledPage) {
        when (pagerState.settledPage) {
            0 -> if (state.selectedRange !in RollingRanges) onSelectRange(lastRollingRange)
            1 -> if (state.selectedRange !in SteppableRanges) onSelectRange(lastSteppableRange)
            2 -> if (state.selectedRange != TimeRange.CUSTOM) {
                val to = state.customDateTo ?: LocalDate.now().toString()
                val from = state.customDateFrom ?: LocalDate.now().minusMonths(1).toString()
                onSetCustomRange(from, to)
            }
        }
    }
    var dropdownExpanded by remember { mutableStateOf(false) }
    var pickingStartDate by remember { mutableStateOf(false) }
    var pickingEndDate by remember { mutableStateOf(false) }

    val activeFilterCount = buildList {
        if (state.selectedAccountIds.isNotEmpty()) add("acc")
        if (state.filterIncludeCategoryIds.isNotEmpty() || state.filterExcludeCategoryIds.isNotEmpty()) add("cat")
        if (state.filterIncludeTagIds.isNotEmpty() || state.filterExcludeTagIds.isNotEmpty()) add("tags")
        if (showDirectionAndCategory && state.recordDirection != RecordFilterDirection.ALL) add("dir")
        if (showDirectionAndCategory && state.filterChecked != null) add("chk")
    }.size

    Surface(
        modifier = modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surface,
        shadowElevation = 6.dp,
        tonalElevation = 2.dp,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 4.dp, bottom = 5.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                HorizontalPager(
                    state = pagerState,
                    modifier = Modifier
                        .weight(1f)
                        .height(42.dp),
                ) { page ->
                    when (page) {
                        // Left tab: 7D | 30D | 12W | 6M | 1Y
                        0 -> {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 4.dp),
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                RollingRanges.forEach { range ->
                                    val selected = state.selectedRange == range
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(if (selected) WalletEmerald else Color.Transparent)
                                            .clickable { onSelectRange(range) }
                                            .padding(vertical = 8.dp),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text(
                                            text = range.label,
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                            color = if (selected) Color.White else MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                        )
                                    }
                                }
                            }
                        }

                        // Middle tab (default): ‹  Dropdown (Today/Week/Month/Year)  ›
                        1 -> {
                            val isSteppable = state.selectedRange in SteppableRanges
                            val labelText = if (isSteppable) state.activePeriodLabel else TimeRange.THIS_MONTH.label
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                IconButton(
                                    onClick = {
                                        if (!isSteppable) onSelectRange(TimeRange.THIS_MONTH)
                                        onStepPeriod(-1)
                                    },
                                    modifier = Modifier.size(38.dp),
                                ) {
                                    Icon(Icons.Rounded.ChevronLeft, contentDescription = "Previous")
                                }

                                Box(
                                    modifier = Modifier.weight(1f),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(10.dp))
                                            .clickable { dropdownExpanded = true }
                                            .padding(horizontal = 10.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(
                                            text = labelText,
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Icon(
                                            imageVector = Icons.Rounded.ArrowDropDown,
                                            contentDescription = "Choose period unit",
                                            modifier = Modifier.size(20.dp),
                                        )
                                    }

                                    DropdownMenu(
                                        expanded = dropdownExpanded,
                                        onDismissRequest = { dropdownExpanded = false },
                                    ) {
                                        SteppableRanges.forEach { option ->
                                            DropdownMenuItem(
                                                text = {
                                                    Text(
                                                        text = option.label,
                                                        fontWeight = if (state.selectedRange == option) FontWeight.Bold else FontWeight.Normal,
                                                        color = if (state.selectedRange == option) WalletEmerald else MaterialTheme.colorScheme.onSurface,
                                                    )
                                                },
                                                onClick = {
                                                    dropdownExpanded = false
                                                    onSelectRange(option)
                                                },
                                            )
                                        }
                                    }
                                }

                                IconButton(
                                    onClick = { onStepPeriod(1) },
                                    enabled = isSteppable && state.periodOffset < 0,
                                    modifier = Modifier.size(38.dp),
                                ) {
                                    Icon(Icons.Rounded.ChevronRight, contentDescription = "Next")
                                }
                            }
                        }

                        // Right tab: Custom Date Range (From — To)
                        else -> {
                            val fromIso = state.customDateFrom ?: LocalDate.now().minusMonths(1).toString()
                            val toIso = state.customDateTo ?: LocalDate.now().toString()
                            val fromDisp = runCatching { LocalDate.parse(fromIso).format(shortPickerFmt) }.getOrDefault(fromIso)
                            val toDisp = runCatching { LocalDate.parse(toIso).format(shortPickerFmt) }.getOrDefault(toIso)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 6.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Surface(
                                    onClick = { pickingStartDate = true },
                                    shape = RoundedCornerShape(8.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant,
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 7.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.Center,
                                    ) {
                                        Icon(Icons.Rounded.CalendarMonth, contentDescription = null, tint = WalletEmerald, modifier = Modifier.size(14.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text(fromDisp, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, maxLines = 1)
                                    }
                                }
                                Text("–", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Surface(
                                    onClick = { pickingEndDate = true },
                                    shape = RoundedCornerShape(8.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant,
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 7.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.Center,
                                    ) {
                                        Icon(Icons.Rounded.CalendarMonth, contentDescription = null, tint = WalletEmerald, modifier = Modifier.size(14.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text(toDisp, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, maxLines = 1)
                                    }
                                }
                            }
                        }
                    }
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
                            contentDescription = "Filters",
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

            // 3 subtle pager dots showing Left (7D..1Y) · Middle (Month) · Right (Date range)
            Spacer(Modifier.height(2.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                repeat(3) { idx ->
                    val active = pagerState.currentPage == idx
                    Box(
                        modifier = Modifier
                            .size(if (active) 6.dp else 4.dp)
                            .clip(CircleShape)
                            .background(if (active) WalletEmerald else MaterialTheme.colorScheme.outline),
                    )
                }
            }
        }
    }

    if (pickingStartDate) {
        val currentFrom = state.customDateFrom ?: LocalDate.now().minusMonths(1).toString()
        val currentTo = state.customDateTo ?: LocalDate.now().toString()
        val initialMillis = runCatching {
            LocalDate.parse(currentFrom).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        }.getOrNull()
        val pickerState = rememberDatePickerState(initialSelectedDateMillis = initialMillis)
        DatePickerDialog(
            onDismissRequest = { pickingStartDate = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        pickerState.selectedDateMillis?.let { ms ->
                            val picked = Instant.ofEpochMilli(ms).atZone(ZoneOffset.UTC).toLocalDate().toString()
                            onSetCustomRange(picked, currentTo)
                        }
                        pickingStartDate = false
                    },
                ) { Text("OK") }
            },
            dismissButton = {
                TextButton(onClick = { pickingStartDate = false }) { Text("Cancel") }
            },
        ) {
            DatePicker(state = pickerState)
        }
    }

    if (pickingEndDate) {
        val currentFrom = state.customDateFrom ?: LocalDate.now().minusMonths(1).toString()
        val currentTo = state.customDateTo ?: LocalDate.now().toString()
        val initialMillis = runCatching {
            LocalDate.parse(currentTo).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        }.getOrNull()
        val pickerState = rememberDatePickerState(initialSelectedDateMillis = initialMillis)
        DatePickerDialog(
            onDismissRequest = { pickingEndDate = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        pickerState.selectedDateMillis?.let { ms ->
                            val picked = Instant.ofEpochMilli(ms).atZone(ZoneOffset.UTC).toLocalDate().toString()
                            onSetCustomRange(currentFrom, picked)
                        }
                        pickingEndDate = false
                    },
                ) { Text("OK") }
            },
            dismissButton = {
                TextButton(onClick = { pickingEndDate = false }) { Text("Cancel") }
            },
        ) {
            DatePicker(state = pickerState)
        }
    }
}

/**
 * Compact 1-tap Instant Filter Templates & active filter summary strip for Records / Statistics.
 */
@Composable
fun InstantFilterTemplatesBar(
    state: WalletUiState,
    onApplyTemplate: (FilterTemplate?) -> Unit,
    onClearAllFilters: () -> Unit,
    onOpenFilterSheet: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val hasActiveFilters = state.selectedAccountIds.isNotEmpty() ||
        state.filterIncludeCategoryIds.isNotEmpty() ||
        state.filterExcludeCategoryIds.isNotEmpty() ||
        state.filterIncludeTagIds.isNotEmpty() ||
        state.filterExcludeTagIds.isNotEmpty() ||
        state.recordDirection != RecordFilterDirection.ALL ||
        state.filterChecked != null

    if (state.filterTemplates.isEmpty() && !hasActiveFilters) return

    LazyRow(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (hasActiveFilters) {
            item {
                FilterChip(
                    selected = false,
                    onClick = onClearAllFilters,
                    leadingIcon = {
                        Icon(Icons.Rounded.Close, contentDescription = null, modifier = Modifier.size(15.dp))
                    },
                    label = { Text("Clear filters") },
                )
            }
        }
        items(state.filterTemplates, key = { it.id }) { tpl ->
            val active = state.activeFilterTemplateId == tpl.id
            FilterChip(
                selected = active,
                onClick = { onApplyTemplate(if (active) null else tpl) },
                leadingIcon = {
                    Icon(
                        Icons.Rounded.Bookmark,
                        contentDescription = null,
                        tint = if (active) WalletEmerald else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(15.dp),
                    )
                },
                label = {
                    Text(
                        text = tpl.name,
                        fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                    )
                },
            )
        }
        item {
            FilterChip(
                selected = false,
                onClick = onOpenFilterSheet,
                leadingIcon = {
                    Icon(Icons.Rounded.FilterList, contentDescription = null, modifier = Modifier.size(15.dp))
                },
                label = { Text("Instant Filter") },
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
        includeTagIds.isEmpty() && excludeTagIds.isEmpty() -> "All"
        else -> buildList {
            if (includeTagIds.isNotEmpty()) add("+${includeTagIds.size}")
            if (excludeTagIds.isNotEmpty()) add("−${excludeTagIds.size}")
        }.joinToString(" / ")
    }
    val categoryValueLabel = when {
        includeCategoryIds.isEmpty() && excludeCategoryIds.isEmpty() -> "All categories"
        else -> buildList {
            if (includeCategoryIds.isNotEmpty()) add("+${includeCategoryIds.size}")
            if (excludeCategoryIds.isNotEmpty()) add("−${excludeCategoryIds.size}")
        }.joinToString(" / ")
    }
    val accountValueLabel = when (selectedAccounts.size) {
        0 -> "All accounts"
        1 -> state.accounts.firstOrNull { it.id in selectedAccounts }?.name ?: "1 selected"
        else -> "${selectedAccounts.size} selected"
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
                    text = "Instant Filters",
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
                    Text("Reset all")
                }
            }

            // Saved Filter Templates
            if (state.filterTemplates.isNotEmpty()) {
                Text(
                    text = "Filter Templates",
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
                                    contentDescription = "Delete template",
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
                title = "Accounts",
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
                        label = { Text("All") },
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
                title = "Categories",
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
                        Text("Include", color = WalletIncomeGreen, fontWeight = FontWeight.SemiBold)
                    }
                    OutlinedButton(
                        onClick = { categoryPickerMode = false },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(10.dp),
                    ) {
                        Icon(Icons.Rounded.Remove, contentDescription = null, tint = WalletExpenseRed, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Exclude", color = WalletExpenseRed, fontWeight = FontWeight.SemiBold)
                    }
                }
                if (includeCategoryIds.isNotEmpty() || excludeCategoryIds.isNotEmpty()) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(0.dp),
                    ) {
                        includeCategoryIds.forEach { cid ->
                            val cName = state.categories.firstOrNull { it.id == cid }?.let { it.editName.ifBlank { it.name } } ?: "#$cid"
                            FilterChip(
                                selected = true,
                                onClick = { includeCategoryIds = includeCategoryIds - cid },
                                trailingIcon = { Icon(Icons.Rounded.Close, contentDescription = "Remove", modifier = Modifier.size(14.dp)) },
                                label = { Text("+ $cName", color = WalletIncomeGreen, fontWeight = FontWeight.Bold) },
                            )
                        }
                        excludeCategoryIds.forEach { cid ->
                            val cName = state.categories.firstOrNull { it.id == cid }?.let { it.editName.ifBlank { it.name } } ?: "#$cid"
                            FilterChip(
                                selected = true,
                                onClick = { excludeCategoryIds = excludeCategoryIds - cid },
                                trailingIcon = { Icon(Icons.Rounded.Close, contentDescription = "Remove", modifier = Modifier.size(14.dp)) },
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
                    title = "Labels / Tags",
                    value = tagValueLabel,
                    expanded = expandTags,
                    onClick = { expandTags = !expandTags },
                )
                if (expandTags) {
                    Text(
                        text = "Tap once to include (+), twice to exclude (−), third time to clear",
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
                    Text("Type", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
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
                        label = { Text("All") },
                    )
                    FilterChip(
                        selected = checkedFilter == true,
                        onClick = { checkedFilter = true },
                        label = { Text("Confirmed") },
                    )
                    FilterChip(
                        selected = checkedFilter == false,
                        onClick = { checkedFilter = false },
                        label = { Text("New") },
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
                    Text(if (activeTemplate != null) "Update Template" else "Save Template", maxLines = 1)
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
                    Text("Apply", fontWeight = FontWeight.Bold)
                }
            }
            Spacer(Modifier.height(10.dp))
        }
    }

    categoryPickerMode?.let { isInclude ->
        CategoryPickerDialog(
            categories = state.categories,
            selectedId = null,
            title = if (isInclude) "Include Category" else "Exclude Category",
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
                    text = if (activeTemplate != null) "Update Filter Template" else "Save Filter Template",
                    fontWeight = FontWeight.Bold,
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = newTemplateName,
                        onValueChange = { newTemplateName = it },
                        label = { Text("Template name (e.g. No Vacation)") },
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
                            Text("Save as new template instead")
                        }
                    }
                }
            },
            dismissButton = { TextButton(onClick = { showSaveTemplateDialog = false }) { Text("Cancel") } },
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
                        if (activeTemplate != null) "Update" else "Save & Apply",
                        fontWeight = FontWeight.Bold,
                    )
                }
            },
        )
    }

    deletingTemplate?.let { tpl ->
        AlertDialog(
            onDismissRequest = { deletingTemplate = null },
            title = { Text("Delete \"${tpl.name}\"?", fontWeight = FontWeight.Bold) },
            text = { Text("Remove this saved filter template?") },
            dismissButton = { TextButton(onClick = { deletingTemplate = null }) { Text("Cancel") } },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteTemplate(tpl.id)
                        deletingTemplate = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = WalletExpenseRed),
                ) { Text("Delete", fontWeight = FontWeight.Bold) }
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
