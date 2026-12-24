package de.girocrab.wallet.ui.screens

import androidx.compose.foundation.Canvas
import kotlinx.coroutines.launch
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Label
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import de.girocrab.wallet.model.BudgetAnalysisSnapshot
import de.girocrab.wallet.model.BudgetCumulativePoint
import de.girocrab.wallet.model.BudgetPeriod
import de.girocrab.wallet.model.BudgetPeriodBar
import de.girocrab.wallet.model.BudgetTrackStatus
import de.girocrab.wallet.model.WalletBudgetStatus
import de.girocrab.wallet.model.WalletUiState
import de.girocrab.wallet.ui.components.SpendingDonutChart
import de.girocrab.wallet.ui.components.categoryIcon
import de.girocrab.wallet.ui.components.formatCompactAmount
import de.girocrab.wallet.ui.components.formatMoney
import de.girocrab.wallet.ui.components.parseHexColor
import de.girocrab.wallet.ui.theme.WalletAmber
import de.girocrab.wallet.ui.theme.WalletEmerald
import de.girocrab.wallet.ui.theme.WalletExpenseRed
import de.girocrab.wallet.ui.theme.WalletTransferBlue
import uniffi.girocrab_core.Booking
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

private val statusDateFmt = DateTimeFormatter.ofPattern("MMM d, yyyy", Locale.ENGLISH)
private val shortAxisDateFmt = DateTimeFormatter.ofPattern("d MMM", Locale.ENGLISH)

private fun formatStatusDate(iso: String): String =
    runCatching { LocalDate.parse(iso.take(10)).format(statusDateFmt) }.getOrDefault(iso.take(10))

private fun formatAxisDate(iso: String): String =
    runCatching { LocalDate.parse(iso.take(10)).format(shortAxisDateFmt) }.getOrDefault(iso.take(10))

private fun statusColor(status: BudgetTrackStatus): Color = when (status) {
    BudgetTrackStatus.ON_TRACK -> WalletEmerald
    BudgetTrackStatus.TRENDING_OVER -> WalletAmber
    BudgetTrackStatus.OVER_BUDGET -> WalletExpenseRed
}

private fun statusLabel(status: BudgetTrackStatus): String = when (status) {
    BudgetTrackStatus.ON_TRACK -> "On Track"
    BudgetTrackStatus.TRENDING_OVER -> "Trending Over"
    BudgetTrackStatus.OVER_BUDGET -> "Over Budget"
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BudgetDetailScreen(
    budget: WalletBudgetStatus,
    state: WalletUiState,
    refreshKey: Any,
    onLoadAnalysis: suspend (WalletBudgetStatus, Int) -> BudgetAnalysisSnapshot,
    onEditBudget: () -> Unit,
    onBookingClick: (Booking) -> Unit,
    onCategoryIconClick: (Booking) -> Unit,
    onDismiss: () -> Unit,
) {
    androidx.activity.compose.BackHandler(onBack = onDismiss)
    BudgetDetailContent(
        budget = budget,
        state = state,
        refreshKey = refreshKey,
        onLoadAnalysis = onLoadAnalysis,
        onEditBudget = onEditBudget,
        onBookingClick = onBookingClick,
        onCategoryIconClick = onCategoryIconClick,
        onDismiss = onDismiss,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BudgetDetailContent(
    budget: WalletBudgetStatus,
    state: WalletUiState,
    refreshKey: Any,
    onLoadAnalysis: suspend (WalletBudgetStatus, Int) -> BudgetAnalysisSnapshot,
    onEditBudget: () -> Unit,
    onBookingClick: (Booking) -> Unit,
    onCategoryIconClick: (Booking) -> Unit,
    onDismiss: () -> Unit,
    initialSnapshot: BudgetAnalysisSnapshot? = null,
) {
    val pagerState = androidx.compose.foundation.pager.rememberPagerState(pageCount = { 2 })
    val coroutineScope = androidx.compose.runtime.rememberCoroutineScope()
    val selectedTab = pagerState.currentPage
    var periodOffset by rememberSaveable(budget.id) { mutableIntStateOf(0) }
    var snapshot by remember(budget.id, initialSnapshot) { mutableStateOf(initialSnapshot) }
    var isLoading by remember(budget.id, initialSnapshot) { mutableStateOf(initialSnapshot == null) }

    LaunchedEffect(budget, periodOffset, refreshKey) {
        if (initialSnapshot != null && periodOffset == 0) {
            snapshot = initialSnapshot
            isLoading = false
            return@LaunchedEffect
        }
        isLoading = true
        snapshot = runCatching { onLoadAnalysis(budget, periodOffset) }.getOrNull()
        isLoading = false
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background,
    ) {
            Scaffold(
                containerColor = MaterialTheme.colorScheme.background,
                topBar = {
                    Column {
                        TopAppBar(
                            colors = TopAppBarDefaults.topAppBarColors(
                                containerColor = MaterialTheme.colorScheme.surface,
                            ),
                            navigationIcon = {
                                IconButton(onClick = onDismiss) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                        contentDescription = "Back",
                                    )
                                }
                            },
                            title = {
                                Text(
                                    text = budget.name,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            },
                            actions = {
                                IconButton(onClick = onEditBudget) {
                                    Icon(
                                        imageVector = Icons.Rounded.Edit,
                                        contentDescription = "Edit budget",
                                        tint = WalletEmerald,
                                    )
                                }
                            },
                        )
                        TabRow(
                            selectedTabIndex = selectedTab,
                            containerColor = MaterialTheme.colorScheme.surface,
                            contentColor = WalletEmerald,
                            indicator = { tabPositions ->
                                if (selectedTab < tabPositions.size) {
                                    TabRowDefaults.SecondaryIndicator(
                                        modifier = Modifier.tabIndicatorOffset(tabPositions[selectedTab]),
                                        color = WalletEmerald,
                                    )
                                }
                            },
                        ) {
                            Tab(
                                selected = selectedTab == 0,
                                onClick = {
                                    coroutineScope.launch { pagerState.animateScrollToPage(0) }
                                },
                                text = {
                                    Text(
                                        text = "Overview",
                                        fontWeight = if (selectedTab == 0) FontWeight.Bold else FontWeight.Medium,
                                        color = if (selectedTab == 0) WalletEmerald else MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                },
                            )
                            Tab(
                                selected = selectedTab == 1,
                                onClick = {
                                    coroutineScope.launch { pagerState.animateScrollToPage(1) }
                                },
                                text = {
                                    val count = snapshot?.matchingBookings?.size
                                    Text(
                                        text = if (count != null) "Records ($count)" else "Records",
                                        fontWeight = if (selectedTab == 1) FontWeight.Bold else FontWeight.Medium,
                                        color = if (selectedTab == 1) WalletEmerald else MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                },
                            )
                        }
                        if (isLoading && snapshot != null) {
                            LinearProgressIndicator(
                                modifier = Modifier.fillMaxWidth().height(2.dp),
                                color = WalletEmerald,
                                trackColor = MaterialTheme.colorScheme.surfaceVariant,
                            )
                        }
                    }
                },
                bottomBar = {
                    BudgetPeriodPagerBar(
                        label = snapshot?.periodLabel ?: budget.periodLabel.ifBlank { budget.period.label },
                        canStepForward = periodOffset < 0,
                        onPrevious = { periodOffset -= 1 },
                        onNext = { if (periodOffset < 0) periodOffset += 1 },
                    )
                },
            ) { innerPadding ->
                val current = snapshot
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                ) {
                    if (current == null) {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(color = WalletEmerald)
                        }
                    } else {
                        androidx.compose.foundation.pager.HorizontalPager(
                            state = pagerState,
                            modifier = Modifier.fillMaxSize(),
                        ) { page ->
                            if (page == 0) {
                                BudgetOverviewTab(
                                    budget = budget,
                                    snapshot = current,
                                    state = state,
                                    periodOffset = periodOffset,
                                    privacyMode = state.privacyMode,
                                )
                            } else {
                                BudgetRecordsTab(
                                    budget = budget,
                                    snapshot = current,
                                    state = state,
                                    onBookingClick = onBookingClick,
                                    onCategoryIconClick = onCategoryIconClick,
                                )
                            }
                        }
                    }
                }
            }
        }
    }

@Composable
private fun BudgetPeriodPagerBar(
    label: String,
    canStepForward: Boolean,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 2.dp,
        shadowElevation = 4.dp,
    ) {
        Column {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                IconButton(onClick = onPrevious) {
                    Icon(
                        imageVector = Icons.Rounded.ChevronLeft,
                        contentDescription = "Previous period",
                    )
                }
                Text(
                    text = label,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                IconButton(
                    onClick = onNext,
                    enabled = canStepForward,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ChevronRight,
                        contentDescription = "Next period",
                        tint = if (canStepForward) {
                            MaterialTheme.colorScheme.onSurface
                        } else {
                            MaterialTheme.colorScheme.onSurface.copy(alpha = 0.28f)
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun BudgetOverviewTab(
    budget: WalletBudgetStatus,
    snapshot: BudgetAnalysisSnapshot,
    state: WalletUiState,
    periodOffset: Int,
    privacyMode: Boolean,
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // 1. Budget Summary Card
        item(key = "summary") {
            BudgetSummaryCard(
                budget = budget,
                snapshot = snapshot,
                privacyMode = privacyMode,
            )
        }
        // 2. Spend Breakdown Card
        item(key = "breakdown") {
            SpendBreakdownCard(
                budget = budget,
                snapshot = snapshot,
                categoriesById = remember(state.categories) { state.categories.associateBy { it.id } },
                privacyMode = privacyMode,
            )
        }
        // 3. Forecasted Spend Breakdown Card
        item(key = "forecast_breakdown") {
            ForecastedSpendBreakdownCard(
                budget = budget,
                snapshot = snapshot,
                periodOffset = periodOffset,
                privacyMode = privacyMode,
            )
        }
        // 4. Spend Trend Card
        item(key = "trend") {
            SpendTrendCard(
                budget = budget,
                snapshot = snapshot,
                privacyMode = privacyMode,
            )
        }
        // 5. Forecasted Spend Cumulative Chart
        item(key = "cumulative") {
            ForecastedCumulativeCard(
                budget = budget,
                snapshot = snapshot,
                privacyMode = privacyMode,
            )
        }
    }
}

@Composable
private fun DetailCard(
    content: @Composable () -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            content()
        }
    }
}

@Composable
private fun DeltaPill(
    pct: Int?,
    suffix: String,
) {
    if (pct == null) {
        Text(
            text = "— $suffix",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        return
    }
    val color = when {
        pct > 0 -> WalletExpenseRed
        pct < 0 -> WalletEmerald
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    val sign = if (pct > 0) "+" else ""
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Surface(
            shape = RoundedCornerShape(6.dp),
            color = color.copy(alpha = 0.14f),
        ) {
            Text(
                text = "$sign$pct%",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = color,
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
            )
        }
        Text(
            text = suffix,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun BudgetSummaryCard(
    budget: WalletBudgetStatus,
    snapshot: BudgetAnalysisSnapshot,
    privacyMode: Boolean,
) {
    var mode by rememberSaveable(budget.id) { mutableIntStateOf(0) } // 0 = Spent, 1 = Remains
    val accent = statusColor(snapshot.trackStatus)
    val spentRatio = if (budget.amountCents > 0L) {
        (snapshot.spentCents.toFloat() / budget.amountCents.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }
    val remainsRatio = if (budget.amountCents > 0L) {
        (snapshot.remainingCents.coerceAtLeast(0L).toFloat() / budget.amountCents.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }
    val elapsedRatio = (snapshot.daysElapsed.toFloat() / snapshot.totalDays.coerceAtLeast(1).toFloat()).coerceIn(0f, 1f)
    val forecastRatio = if (budget.amountCents > 0L) {
        (snapshot.forecastedTotalCents.toFloat() / budget.amountCents.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }

    DetailCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "${budget.period.label} Budget: ${formatMoney(budget.amountCents, budget.currency, privacyMode)}",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = "Status as of ${formatStatusDate(snapshot.statusDateIso)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.width(8.dp))
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = accent.copy(alpha = 0.14f),
            ) {
                Text(
                    text = statusLabel(snapshot.trackStatus),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = accent,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                )
            }
        }

        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
            SegmentedButton(
                selected = mode == 0,
                onClick = { mode = 0 },
                shape = SegmentedButtonDefaults.itemShape(0, 2),
                label = { Text("Spent") },
            )
            SegmentedButton(
                selected = mode == 1,
                onClick = { mode = 1 },
                shape = SegmentedButtonDefaults.itemShape(1, 2),
                label = { Text("Remains") },
            )
        }

        // Primary Spent / Remains bar
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val primaryLabel = if (mode == 0) {
                    "Spent"
                } else if (snapshot.remainingCents >= 0L) {
                    "Remaining"
                } else {
                    "Over budget by"
                }
                val primaryAmt = if (mode == 0) {
                    snapshot.spentCents
                } else {
                    abs(snapshot.remainingCents)
                }
                val primaryPct = if (budget.amountCents > 0L) {
                    if (mode == 0) {
                        ((snapshot.spentCents.toDouble() / budget.amountCents.toDouble()) * 100.0).roundToInt()
                    } else {
                        ((snapshot.remainingCents.toDouble() / budget.amountCents.toDouble()) * 100.0).roundToInt()
                    }
                } else {
                    0
                }
                Text(
                    text = primaryLabel,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = formatMoney(primaryAmt, budget.currency, privacyMode),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = if (mode == 1 && snapshot.remainingCents < 0L) WalletExpenseRed else MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = "($primaryPct%)",
                        style = MaterialTheme.typography.labelMedium,
                        color = accent,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
            LinearProgressIndicator(
                progress = { if (mode == 0) spentRatio else remainsRatio },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(10.dp)
                    .clip(RoundedCornerShape(5.dp)),
                color = if (mode == 0) accent else if (snapshot.remainingCents >= 0L) WalletEmerald else WalletExpenseRed,
                trackColor = MaterialTheme.colorScheme.surfaceVariant,
            )
        }

        // Elapsed-days bar
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = "Elapsed time",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = "Day ${snapshot.daysElapsed} of ${snapshot.totalDays}",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            LinearProgressIndicator(
                progress = { elapsedRatio },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(3.dp)),
                color = WalletTransferBlue.copy(alpha = 0.75f),
                trackColor = MaterialTheme.colorScheme.surfaceVariant,
            )
        }

        // Forecasted spend bar
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = "Forecasted spend",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = formatMoney(snapshot.forecastedTotalCents, budget.currency, privacyMode),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = accent,
                )
            }
            LinearProgressIndicator(
                progress = { forecastRatio },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(3.dp)),
                color = accent.copy(alpha = 0.85f),
                trackColor = MaterialTheme.colorScheme.surfaceVariant,
            )
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

        val dayWord = if (snapshot.daysElapsed == 1) "day" else "days"
        Text(
            text = "${formatMoney(snapshot.avgDailyCents, budget.currency, privacyMode)} average daily spending after ${snapshot.daysElapsed} $dayWord",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun SpendBreakdownCard(
    budget: WalletBudgetStatus,
    snapshot: BudgetAnalysisSnapshot,
    categoriesById: Map<Long, uniffi.girocrab_core.Category>,
    privacyMode: Boolean,
) {
    var mode by rememberSaveable(budget.id) { mutableIntStateOf(0) } // 0 = Categories, 1 = Labels
    var drilledParentId by remember(budget.id, snapshot.periodStartIso) { mutableStateOf<Long?>(null) }
    var selectedSliceId by remember(budget.id, mode, drilledParentId, snapshot.periodStartIso) { mutableStateOf<Long?>(null) }

    val drilledParent = drilledParentId?.let { categoriesById[it] }
    val drilledParentSlice = drilledParentId?.let { pid -> snapshot.categorySlices.firstOrNull { it.categoryId == pid } }
    val drilledParentName = drilledParent?.editName?.ifBlank { drilledParent.name } ?: drilledParentSlice?.name
    val activeSlices = when {
        mode == 1 -> snapshot.labelSlices
        drilledParentId != null -> snapshot.subcategorySlicesByParentId[drilledParentId].orEmpty()
        else -> snapshot.categorySlices
    }
    val activeTotal = if (mode == 0 && drilledParentId != null) {
        activeSlices.sumOf { it.amountCents }
    } else {
        snapshot.spentCents
    }
    val canDrillDeeper = mode == 0 &&
        drilledParentId == null &&
        selectedSliceId != null &&
        snapshot.subcategorySlicesByParentId[selectedSliceId].orEmpty().isNotEmpty()

    DetailCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = drilledParentName ?: "Spend Breakdown",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = if (drilledParentId != null) "Subcategories · Tap a slice or row" else snapshot.periodLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (drilledParentId != null) {
                TextButton(
                    onClick = {
                        drilledParentId = null
                        selectedSliceId = null
                    },
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "All categories",
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(Modifier.width(4.dp))
                    Text("All")
                }
            } else {
                DeltaPill(pct = snapshot.vsPastPeriodPct, suffix = "vs past period to date")
            }
        }

        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
            SegmentedButton(
                selected = mode == 0,
                onClick = {
                    mode = 0
                    drilledParentId = null
                    selectedSliceId = null
                },
                shape = SegmentedButtonDefaults.itemShape(0, 2),
                label = { Text("Categories") },
            )
            SegmentedButton(
                selected = mode == 1,
                onClick = {
                    mode = 1
                    drilledParentId = null
                    selectedSliceId = null
                },
                shape = SegmentedButtonDefaults.itemShape(1, 2),
                label = { Text("Labels") },
            )
        }

        if (activeSlices.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 20.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "No expenses in this period yet",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        } else {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
                contentAlignment = Alignment.Center,
            ) {
                SpendingDonutChart(
                    items = activeSlices,
                    totalCents = activeTotal,
                    currency = budget.currency,
                    privacyMode = privacyMode,
                    size = 176.dp,
                    strokeWidth = 26.dp,
                    selectedCategoryId = selectedSliceId,
                    centerLabel = drilledParentName ?: if (mode == 0) "Total" else "Labeled",
                    onSliceClick = { slice ->
                        selectedSliceId = if (selectedSliceId == slice.categoryId) null else slice.categoryId
                    },
                    onCenterClick = {
                        if (selectedSliceId != null) {
                            selectedSliceId = null
                        } else if (drilledParentId != null) {
                            drilledParentId = null
                        }
                    },
                )
                if (canDrillDeeper) {
                    OutlinedButton(
                        onClick = {
                            drilledParentId = selectedSliceId
                            selectedSliceId = null
                        },
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .height(32.dp),
                        shape = RoundedCornerShape(16.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                    ) {
                        Text("Go deeper", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold)
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                activeSlices.forEach { slice ->
                    val pct = (slice.share * 100f).roundToInt()
                    val sliceColor = parseHexColor(slice.colorHex)
                    val isSelected = selectedSliceId != null && selectedSliceId == slice.categoryId
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(
                                if (isSelected) sliceColor.copy(alpha = 0.14f) else Color.Transparent,
                            )
                            .clickable {
                                val canDrillSlice = mode == 0 &&
                                    drilledParentId == null &&
                                    slice.categoryId != null &&
                                    snapshot.subcategorySlicesByParentId[slice.categoryId].orEmpty().isNotEmpty()
                                if (isSelected && canDrillSlice) {
                                    drilledParentId = slice.categoryId
                                    selectedSliceId = null
                                } else {
                                    selectedSliceId = if (isSelected) null else slice.categoryId
                                }
                            }
                            .padding(horizontal = 6.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(sliceColor.copy(alpha = 0.16f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = if (mode == 0) categoryIcon(slice.symbol, slice.name) else Icons.Rounded.Label,
                                contentDescription = null,
                                tint = sliceColor,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = slice.name,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            text = formatMoney(slice.amountCents, budget.currency, privacyMode),
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "$pct%",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.width(34.dp),
                            textAlign = TextAlign.End,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ForecastedSpendBreakdownCard(
    budget: WalletBudgetStatus,
    snapshot: BudgetAnalysisSnapshot,
    periodOffset: Int,
    privacyMode: Boolean,
) {
    val periodHeadline = if (periodOffset == 0) {
        when (budget.period) {
            BudgetPeriod.MONTHLY -> "THIS MONTH"
            BudgetPeriod.WEEKLY -> "THIS WEEK"
            BudgetPeriod.YEARLY -> "THIS YEAR"
        }
    } else {
        snapshot.periodLabel.uppercase(Locale.ENGLISH)
    }

    val spentColor = WalletEmerald
    val plannedColor = WalletAmber
    val otherColor = WalletTransferBlue
    val trackColor = MaterialTheme.colorScheme.surfaceVariant
    val markerColor = MaterialTheme.colorScheme.onSurface

    val scaleMax = maxOf(snapshot.forecastedTotalCents, budget.amountCents, 100L).toFloat()
    val budgetFrac = (budget.amountCents.toFloat() / scaleMax).coerceIn(0f, 1f)
    val spentFrac = (snapshot.spentCents.toFloat() / scaleMax).coerceIn(0f, 1f)
    val plannedFrac = (snapshot.plannedCents.toFloat() / scaleMax).coerceIn(0f, (1f - spentFrac).coerceAtLeast(0f))
    val otherFrac = (snapshot.otherEstimateCents.toFloat() / scaleMax).coerceIn(0f, (1f - spentFrac - plannedFrac).coerceAtLeast(0f))

    DetailCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Forecasted Spend Breakdown",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = periodHeadline,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            DeltaPill(pct = snapshot.vsBudgetPct, suffix = "vs budget")
        }

        // Stacked horizontal bar with vertical dashed Budget marker
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(42.dp),
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val barHeight = 16.dp.toPx()
                    val barTop = size.height - barHeight - 4.dp.toPx()
                    val corner = CornerRadius(6.dp.toPx(), 6.dp.toPx())

                    // Track
                    drawRoundRect(
                        color = trackColor,
                        topLeft = Offset(0f, barTop),
                        size = Size(size.width, barHeight),
                        cornerRadius = corner,
                    )

                    // Stacked segments
                    var xCursor = 0f
                    if (spentFrac > 0f) {
                        val w = spentFrac * size.width
                        drawRoundRect(
                            color = spentColor,
                            topLeft = Offset(xCursor, barTop),
                            size = Size(w, barHeight),
                            cornerRadius = corner,
                        )
                        xCursor += w
                    }
                    if (plannedFrac > 0f) {
                        val w = plannedFrac * size.width
                        drawRect(
                            color = plannedColor,
                            topLeft = Offset(xCursor, barTop),
                            size = Size(w, barHeight),
                        )
                        xCursor += w
                    }
                    if (otherFrac > 0f) {
                        val w = otherFrac * size.width
                        drawRoundRect(
                            color = otherColor,
                            topLeft = Offset(xCursor, barTop),
                            size = Size(w, barHeight),
                            cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx()),
                        )
                    }

                    // Vertical dashed Budget marker
                    if (budget.amountCents > 0L) {
                        val markerX = (budgetFrac * size.width).coerceIn(2.dp.toPx(), size.width - 2.dp.toPx())
                        drawLine(
                            color = markerColor.copy(alpha = 0.75f),
                            start = Offset(markerX, 12.dp.toPx()),
                            end = Offset(markerX, size.height),
                            strokeWidth = 1.6.dp.toPx(),
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 5f), 0f),
                        )
                    }
                }
                if (budget.amountCents > 0L) {
                    val align = when {
                        budgetFrac > 0.72f -> Alignment.TopEnd
                        budgetFrac < 0.28f -> Alignment.TopStart
                        else -> Alignment.TopCenter
                    }
                    Text(
                        text = "Budget ${formatMoney(budget.amountCents, budget.currency, privacyMode)}",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.align(align),
                    )
                }
            }
        }

        // 3-row breakdown
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            ForecastBreakdownRow(
                dotColor = spentColor,
                label = "Spent to date",
                amount = formatMoney(snapshot.spentCents, budget.currency, privacyMode),
            )
            ForecastBreakdownRow(
                dotColor = plannedColor,
                label = "Planned payments",
                amount = formatMoney(snapshot.plannedCents, budget.currency, privacyMode),
            )
            ForecastBreakdownRow(
                dotColor = otherColor,
                label = "Other estimate",
                amount = formatMoney(snapshot.otherEstimateCents, budget.currency, privacyMode),
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Forecasted total",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = formatMoney(snapshot.forecastedTotalCents, budget.currency, privacyMode),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = statusColor(snapshot.trackStatus),
                )
            }
        }
    }
}

@Composable
private fun ForecastBreakdownRow(
    dotColor: Color,
    label: String,
    amount: String,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(10.dp)
                .clip(CircleShape)
                .background(dotColor),
        )
        Spacer(Modifier.width(10.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = amount,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

@Composable
private fun SpendTrendCard(
    budget: WalletBudgetStatus,
    snapshot: BudgetAnalysisSnapshot,
    privacyMode: Boolean,
) {
    val bars = snapshot.trendBars
    var selectedIdx by remember(bars) { mutableStateOf<Int?>(null) }

    DetailCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column {
                Text(
                    text = "Spend Trend",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = "Last ${bars.size} ${budget.period.label.lowercase(Locale.ENGLISH)} periods",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            selectedIdx?.let { idx ->
                val bar = bars.getOrNull(idx)
                if (bar != null) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = statusColor(bar.status).copy(alpha = 0.14f),
                    ) {
                        Text(
                            text = "${bar.label}: ${formatMoney(bar.spentCents, budget.currency, privacyMode)}",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = statusColor(bar.status),
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        )
                    }
                }
            }
        }

        if (bars.isNotEmpty()) {
            SpendTrendBarChart(
                bars = bars,
                budgetCents = budget.amountCents,
                privacyMode = privacyMode,
                selectedIdx = selectedIdx,
                onSelectIdx = { idx -> selectedIdx = if (selectedIdx == idx) null else idx },
            )
        }

        // Legend
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            LegendItem(color = WalletEmerald, label = "On Track")
            LegendItem(color = WalletAmber, label = "Trending Over")
            LegendItem(color = WalletExpenseRed, label = "Over Budget")
        }
    }
}

@Composable
private fun SpendTrendBarChart(
    bars: List<BudgetPeriodBar>,
    budgetCents: Long,
    privacyMode: Boolean,
    selectedIdx: Int?,
    onSelectIdx: (Int) -> Unit,
) {
    val rawMax = maxOf(
        bars.maxOfOrNull { it.spentCents } ?: 0L,
        budgetCents,
        100L,
    ).toFloat()
    val maxVal = rawMax * 1.15f
    val yTicks = List(4) { i -> maxVal * (3 - i) / 3f }
    val gridColor = MaterialTheme.colorScheme.outlineVariant
    val budgetLineColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f)

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(160.dp),
        ) {
            Column(
                modifier = Modifier
                    .width(46.dp)
                    .fillMaxHeight()
                    .padding(end = 6.dp),
                verticalArrangement = Arrangement.SpaceBetween,
                horizontalAlignment = Alignment.End,
            ) {
                yTicks.forEach { tick ->
                    Text(
                        text = formatCompactAmount(tick.toLong(), privacyMode),
                        fontSize = 10.sp,
                        lineHeight = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                    )
                }
            }

            Canvas(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .pointerInput(bars) {
                        detectTapGestures { offset ->
                            if (bars.isNotEmpty() && size.width > 0) {
                                val slotW = size.width.toFloat() / bars.size
                                val idx = (offset.x / slotW).toInt().coerceIn(0, bars.lastIndex)
                                onSelectIdx(idx)
                            }
                        }
                    },
            ) {
                val padTop = 6.dp.toPx()
                val padBottom = 6.dp.toPx()
                val plotH = size.height - padTop - padBottom
                val dash = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f)

                for (i in 0..3) {
                    val y = padTop + plotH * (i / 3f)
                    drawLine(
                        color = gridColor,
                        start = Offset(0f, y),
                        end = Offset(size.width, y),
                        strokeWidth = 1.dp.toPx(),
                        pathEffect = if (i < 3) dash else null,
                    )
                }

                val slotW = size.width / bars.size.coerceAtLeast(1)
                val barW = (slotW * 0.48f).coerceAtMost(36.dp.toPx())
                bars.forEachIndexed { idx, bar ->
                    val frac = (bar.spentCents.toFloat() / maxVal).coerceIn(0f, 1f)
                    val barH = (frac * plotH).coerceAtLeast(if (bar.spentCents > 0L) 3.dp.toPx() else 0f)
                    val cx = slotW * (idx + 0.5f)
                    val left = cx - barW / 2f
                    val top = padTop + plotH - barH
                    val isDimmed = selectedIdx != null && selectedIdx != idx
                    val c = statusColor(bar.status).let { if (isDimmed) it.copy(alpha = 0.35f) else it }
                    if (barH > 0f) {
                        drawRoundRect(
                            color = c,
                            topLeft = Offset(left, top),
                            size = Size(barW, barH),
                            cornerRadius = CornerRadius(5.dp.toPx(), 5.dp.toPx()),
                        )
                    }
                }

                // Horizontal dashed Budget line
                if (budgetCents > 0L) {
                    val budgetY = padTop + plotH * (1f - (budgetCents.toFloat() / maxVal).coerceIn(0f, 1f))
                    drawLine(
                        color = budgetLineColor,
                        start = Offset(0f, budgetY),
                        end = Offset(size.width, budgetY),
                        strokeWidth = 1.6.dp.toPx(),
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 6f), 0f),
                    )
                }
            }
        }

        Spacer(Modifier.height(6.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 46.dp),
        ) {
            bars.forEachIndexed { idx, bar ->
                Text(
                    text = bar.label,
                    fontSize = 10.sp,
                    fontWeight = if (idx == bars.lastIndex || idx == selectedIdx) FontWeight.Bold else FontWeight.Normal,
                    color = if (idx == bars.lastIndex) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun ForecastedCumulativeCard(
    budget: WalletBudgetStatus,
    snapshot: BudgetAnalysisSnapshot,
    privacyMode: Boolean,
) {
    val points = snapshot.cumulativePoints
    var selectedIdx by remember(points) { mutableStateOf<Int?>(null) }

    DetailCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column {
                Text(
                    text = "Forecasted Spend",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = "Cumulative spending & projection",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            selectedIdx?.let { idx ->
                val pt = points.getOrNull(idx)
                if (pt != null) {
                    val badgeColor = if (pt.isForecast) WalletTransferBlue else WalletEmerald
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = badgeColor.copy(alpha = 0.14f),
                    ) {
                        val suffix = if (pt.isForecast) " (est.)" else ""
                        Text(
                            text = "${formatAxisDate(pt.dateIso)}: ${formatMoney(pt.spentCents, budget.currency, privacyMode)}$suffix",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = badgeColor,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        )
                    }
                }
            }
        }

        if (points.size < 2) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(100.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "Not enough daily data for cumulative chart",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        } else {
            CumulativeSpendChart(
                points = points,
                budgetCents = budget.amountCents,
                privacyMode = privacyMode,
                selectedIdx = selectedIdx,
                onSelectIdx = { selectedIdx = it },
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            LegendItem(color = WalletEmerald, label = "Spent")
            LegendItem(color = WalletTransferBlue, label = "Forecast")
            LegendItem(color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f), label = "Budget")
        }
    }
}

@Composable
private fun CumulativeSpendChart(
    points: List<BudgetCumulativePoint>,
    budgetCents: Long,
    privacyMode: Boolean,
    selectedIdx: Int?,
    onSelectIdx: (Int?) -> Unit,
) {
    val rawMax = maxOf(
        points.maxOfOrNull { it.spentCents } ?: 0L,
        budgetCents,
        100L,
    ).toFloat()
    val maxVal = rawMax * 1.15f
    val yTicks = List(4) { i -> maxVal * (3 - i) / 3f }
    val gridColor = MaterialTheme.colorScheme.outlineVariant
    val surfaceColor = MaterialTheme.colorScheme.surface
    val budgetLineColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f)

    fun idxForX(x: Float, width: Float): Int {
        if (width <= 0f || points.size <= 1) return 0
        val frac = (x / width).coerceIn(0f, 1f)
        return (frac * (points.size - 1)).roundToInt().coerceIn(0, points.lastIndex)
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(160.dp),
        ) {
            Column(
                modifier = Modifier
                    .width(46.dp)
                    .fillMaxHeight()
                    .padding(end = 6.dp),
                verticalArrangement = Arrangement.SpaceBetween,
                horizontalAlignment = Alignment.End,
            ) {
                yTicks.forEach { tick ->
                    Text(
                        text = formatCompactAmount(tick.toLong(), privacyMode),
                        fontSize = 10.sp,
                        lineHeight = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                    )
                }
            }

            Canvas(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .pointerInput(points) {
                        detectTapGestures { offset ->
                            val idx = idxForX(offset.x, size.width.toFloat())
                            onSelectIdx(if (selectedIdx == idx) null else idx)
                        }
                    }
                    .pointerInput(points) {
                        detectHorizontalDragGestures(
                            onDragStart = { offset -> onSelectIdx(idxForX(offset.x, size.width.toFloat())) },
                            onHorizontalDrag = { change, _ ->
                                change.consume()
                                onSelectIdx(idxForX(change.position.x, size.width.toFloat()))
                            },
                            onDragEnd = { onSelectIdx(null) },
                            onDragCancel = { onSelectIdx(null) },
                        )
                    },
            ) {
                val padTop = 6.dp.toPx()
                val padBottom = 6.dp.toPx()
                val plotH = size.height - padTop - padBottom
                val baselineY = size.height - padBottom
                val dash = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f)

                for (i in 0..3) {
                    val y = padTop + plotH * (i / 3f)
                    drawLine(
                        color = gridColor,
                        start = Offset(0f, y),
                        end = Offset(size.width, y),
                        strokeWidth = 1.dp.toPx(),
                        pathEffect = if (i < 3) dash else null,
                    )
                }

                val denom = (points.size - 1).coerceAtLeast(1).toFloat()
                val offsets = points.mapIndexed { idx, pt ->
                    val x = (idx / denom) * size.width
                    val y = padTop + plotH * (1f - (pt.spentCents.toFloat() / maxVal).coerceIn(0f, 1f))
                    Offset(x, y)
                }

                val lastActualIdx = points.indexOfLast { !it.isForecast }.coerceAtLeast(0)
                val actualOffsets = offsets.subList(0, (lastActualIdx + 1).coerceAtMost(offsets.size))
                val forecastOffsets = if (lastActualIdx < offsets.lastIndex) {
                    offsets.subList(lastActualIdx, offsets.size)
                } else {
                    emptyList()
                }

                // Emerald actual area + line
                if (actualOffsets.size >= 2) {
                    val linePath = Path().apply {
                        moveTo(actualOffsets.first().x, actualOffsets.first().y)
                        for (i in 1 until actualOffsets.size) {
                            lineTo(actualOffsets[i].x, actualOffsets[i].y)
                        }
                    }
                    val fillPath = Path().apply {
                        addPath(linePath)
                        lineTo(actualOffsets.last().x, baselineY)
                        lineTo(actualOffsets.first().x, baselineY)
                        close()
                    }
                    drawPath(
                        path = fillPath,
                        brush = Brush.verticalGradient(
                            colors = listOf(WalletEmerald.copy(alpha = 0.26f), WalletEmerald.copy(alpha = 0.0f)),
                        ),
                    )
                    drawPath(
                        path = linePath,
                        color = WalletEmerald,
                        style = Stroke(width = 2.4.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
                    )
                } else if (actualOffsets.size == 1) {
                    drawCircle(color = WalletEmerald, radius = 3.5.dp.toPx(), center = actualOffsets[0])
                }

                // Blue forecast area + dashed line
                if (forecastOffsets.size >= 2) {
                    val fPath = Path().apply {
                        moveTo(forecastOffsets.first().x, forecastOffsets.first().y)
                        for (i in 1 until forecastOffsets.size) {
                            lineTo(forecastOffsets[i].x, forecastOffsets[i].y)
                        }
                    }
                    val fFill = Path().apply {
                        addPath(fPath)
                        lineTo(forecastOffsets.last().x, baselineY)
                        lineTo(forecastOffsets.first().x, baselineY)
                        close()
                    }
                    drawPath(
                        path = fFill,
                        brush = Brush.verticalGradient(
                            colors = listOf(WalletTransferBlue.copy(alpha = 0.16f), WalletTransferBlue.copy(alpha = 0.0f)),
                        ),
                    )
                    drawPath(
                        path = fPath,
                        color = WalletTransferBlue,
                        style = Stroke(
                            width = 2.2.dp.toPx(),
                            cap = StrokeCap.Round,
                            join = StrokeJoin.Round,
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 6f), 0f),
                        ),
                    )
                }

                // Horizontal dashed Budget ceiling line
                if (budgetCents > 0L) {
                    val budgetY = padTop + plotH * (1f - (budgetCents.toFloat() / maxVal).coerceIn(0f, 1f))
                    drawLine(
                        color = budgetLineColor,
                        start = Offset(0f, budgetY),
                        end = Offset(size.width, budgetY),
                        strokeWidth = 1.6.dp.toPx(),
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 6f), 0f),
                    )
                }

                // Crosshair & selected dot
                selectedIdx?.let { idx ->
                    val pt = offsets.getOrNull(idx) ?: return@let
                    val isF = points[idx].isForecast
                    val dotColor = if (isF) WalletTransferBlue else WalletEmerald
                    drawLine(
                        color = dotColor.copy(alpha = 0.55f),
                        start = Offset(pt.x, padTop),
                        end = Offset(pt.x, baselineY),
                        strokeWidth = 1.2.dp.toPx(),
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 4f), 0f),
                    )
                    drawCircle(color = dotColor.copy(alpha = 0.22f), radius = 7.dp.toPx(), center = pt)
                    drawCircle(color = surfaceColor, radius = 4.5.dp.toPx(), center = pt)
                    drawCircle(color = dotColor, radius = 3.2.dp.toPx(), center = pt)
                }
            }
        }

        Spacer(Modifier.height(4.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 46.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = formatAxisDate(points.first().dateIso),
                fontSize = 10.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = formatAxisDate(points[points.size / 2].dateIso),
                fontSize = 10.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = formatAxisDate(points.last().dateIso),
                fontSize = 10.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun LegendItem(
    color: Color,
    label: String,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(color),
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun BudgetRecordsTab(
    budget: WalletBudgetStatus,
    snapshot: BudgetAnalysisSnapshot,
    state: WalletUiState,
    onBookingClick: (Booking) -> Unit,
    onCategoryIconClick: (Booking) -> Unit,
) {
    var searchQuery by rememberSaveable(budget.id) { mutableStateOf("") }
    val categoriesById = remember(state.categories) { state.categories.associateBy { it.id } }
    val splitLinksByUuid = remember(state.splitTransferLinks) { state.splitTransferLinks.associateBy { it.splitUuid } }
    val accountsById = remember(state.accounts, state.archivedAccounts) {
        (state.accounts + state.archivedAccounts).associateBy { it.id }
    }

    val filteredBookings = remember(snapshot.matchingBookings, searchQuery) {
        val q = searchQuery.trim().lowercase(Locale.ROOT)
        if (q.isEmpty()) {
            snapshot.matchingBookings
        } else {
            snapshot.matchingBookings.filter { b ->
                b.merchantName.lowercase(Locale.ROOT).contains(q) ||
                    b.counterparty.lowercase(Locale.ROOT).contains(q) ||
                    b.categoryName.lowercase(Locale.ROOT).contains(q) ||
                    b.note.lowercase(Locale.ROOT).contains(q) ||
                    b.purpose.lowercase(Locale.ROOT).contains(q) ||
                    b.accountName.lowercase(Locale.ROOT).contains(q) ||
                    b.tags.any { it.name.lowercase(Locale.ROOT).contains(q) }
            }
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            placeholder = { Text("Search in records") },
            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
            trailingIcon = {
                if (searchQuery.isNotEmpty()) {
                    IconButton(onClick = { searchQuery = "" }) {
                        Icon(Icons.Rounded.Close, contentDescription = "Clear search")
                    }
                }
            },
            singleLine = true,
            shape = RoundedCornerShape(12.dp),
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 2.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "${filteredBookings.size} ${if (filteredBookings.size == 1) "record" else "records"}",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = "Total: ${formatMoney(snapshot.spentCents, budget.currency, state.privacyMode)}",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }

        Spacer(Modifier.height(6.dp))

        if (filteredBookings.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(24.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = if (searchQuery.isBlank()) "No matching records in this period" else "No records match \"$searchQuery\"",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
            ) {
                itemsIndexed(filteredBookings, key = { _, b -> b.id }) { idx, booking ->
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        shape = when {
                            filteredBookings.size == 1 -> RoundedCornerShape(14.dp)
                            idx == 0 -> RoundedCornerShape(topStart = 14.dp, topEnd = 14.dp)
                            idx == filteredBookings.lastIndex -> RoundedCornerShape(bottomStart = 14.dp, bottomEnd = 14.dp)
                            else -> RoundedCornerShape(0.dp)
                        },
                    ) {
                        Column(modifier = Modifier.padding(horizontal = 12.dp)) {
                            RecordRow(
                                booking = booking,
                                splits = state.splitsByBookingId[booking.id].orEmpty(),
                                categoriesById = categoriesById,
                                splitLinksByUuid = splitLinksByUuid,
                                accountsById = accountsById,
                                privacyMode = state.privacyMode,
                                showDate = true,
                                onClick = { onBookingClick(booking) },
                                onCategoryIconClick = { onCategoryIconClick(booking) },
                            )
                            if (idx < filteredBookings.lastIndex) {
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
