package de.girocrab.wallet.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.WindowInsets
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
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import de.girocrab.wallet.core.Booking
import de.girocrab.wallet.model.BudgetAnalysisSnapshot
import de.girocrab.wallet.model.BudgetCumulativePoint
import de.girocrab.wallet.model.BudgetPeriodBar
import de.girocrab.wallet.model.BudgetTrackStatus
import de.girocrab.wallet.model.CategorySpending
import de.girocrab.wallet.model.WalletBudgetStatus
import de.girocrab.wallet.model.WalletUiState
import de.girocrab.wallet.model.categoryLabel
import de.girocrab.wallet.model.label
import de.girocrab.wallet.model.recordLabel
import de.girocrab.wallet.platform.DatePattern
import de.girocrab.wallet.platform.SystemBackHandler
import de.girocrab.wallet.platform.format
import de.girocrab.wallet.platform.tr
import de.girocrab.wallet.ui.components.SpendingDonutChart
import de.girocrab.wallet.ui.components.TopAppBar
import de.girocrab.wallet.ui.components.WalletSegmentedToggle
import de.girocrab.wallet.ui.components.categoryIcon
import de.girocrab.wallet.ui.components.formatCompactAmount
import de.girocrab.wallet.ui.components.formatMoney
import de.girocrab.wallet.ui.components.parseHexColor
import de.girocrab.wallet.ui.components.withDistinctColors
import de.girocrab.wallet.ui.theme.WalletAmber
import de.girocrab.wallet.ui.theme.WalletEmerald
import de.girocrab.wallet.ui.theme.WalletExpenseRed
import de.girocrab.wallet.ui.theme.WalletTransferBlue
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDate

private val shortAxisDateFmt = DatePattern("d MMM")

private fun formatAxisDate(iso: String): String =
    runCatching { LocalDate.parse(iso.take(10)).format(shortAxisDateFmt) }.getOrDefault(iso.take(10))

internal fun statusColor(status: BudgetTrackStatus): Color = when (status) {
    BudgetTrackStatus.ON_TRACK -> WalletEmerald
    BudgetTrackStatus.TRENDING_OVER -> WalletAmber
    BudgetTrackStatus.OVER_BUDGET -> WalletExpenseRed
}

private fun statusLabel(status: BudgetTrackStatus): String = when (status) {
    BudgetTrackStatus.ON_TRACK -> tr("On track", "Im Rahmen")
    BudgetTrackStatus.TRENDING_OVER -> tr("Spending fast", "Wird knapp")
    BudgetTrackStatus.OVER_BUDGET -> tr("Over budget", "Überschritten")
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
    SystemBackHandler(onBack = onDismiss)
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
                                        contentDescription = tr("Back", "Zurück"),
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
                                        contentDescription = tr("Edit budget", "Budget bearbeiten"),
                                        tint = WalletEmerald,
                                    )
                                }
                            },
                        )
                        TabRow(
                            modifier = Modifier.windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)),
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
                                        text = tr("Overview", "Übersicht"),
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
                                    Text(
                                        text = tr("Records", "Buchungen"),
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
        shadowElevation = 4.dp,
    ) {
        Column {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom))
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                IconButton(onClick = onPrevious) {
                    Icon(
                        imageVector = Icons.Rounded.ChevronLeft,
                        contentDescription = tr("Previous period", "Voriger Zeitraum"),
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
                        contentDescription = tr("Next period", "Nächster Zeitraum"),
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
    privacyMode: Boolean,
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(key = "summary") {
            BudgetSummaryCard(
                budget = budget,
                snapshot = snapshot,
                privacyMode = privacyMode,
            )
        }
        item(key = "cumulative") {
            ForecastedCumulativeCard(
                budget = budget,
                snapshot = snapshot,
                privacyMode = privacyMode,
            )
        }
        item(key = "breakdown") {
            SpendBreakdownCard(
                budget = budget,
                snapshot = snapshot,
                categoriesById = remember(state.categories) { state.categories.associateBy { it.id } },
                privacyMode = privacyMode,
            )
        }
        item(key = "trend") {
            SpendTrendCard(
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
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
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
private fun BudgetSummaryCard(
    budget: WalletBudgetStatus,
    snapshot: BudgetAnalysisSnapshot,
    privacyMode: Boolean,
) {
    fun money(cents: Long) = formatMoney(cents, budget.currency, privacyMode)
    val accent = statusColor(snapshot.trackStatus)
    val spentRatio = (snapshot.spentCents.toFloat() / budget.amountCents.coerceAtLeast(1L)).coerceIn(0f, 1f)
    val daysLeft = snapshot.totalDays - snapshot.daysElapsed
    val over = snapshot.remainingCents < 0L

    DetailCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = if (over) tr("Over budget by", "Überschritten um") else tr("Left to spend", "Noch übrig"),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f),
            )
            Text(statusLabel(snapshot.trackStatus), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, color = accent)
        }
        BigAmount(money(abs(snapshot.remainingCents)), if (over) WalletExpenseRed else MaterialTheme.colorScheme.onSurface)
        LinearProgressIndicator(
            progress = { spentRatio },
            drawStopIndicator = {},
            modifier = Modifier.fillMaxWidth().height(10.dp).clip(CircleShape),
            color = accent,
            trackColor = MaterialTheme.colorScheme.surfaceVariant,
        )
        Hint(tr("${money(snapshot.spentCents)} of ${money(budget.amountCents)} spent", "${money(snapshot.spentCents)} von ${money(budget.amountCents)} ausgegeben"))
        if (daysLeft > 0) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            if (!over) {
                SummaryLine(tr("$daysLeft ${if (daysLeft == 1) "day" else "days"} to go", "Noch $daysLeft ${if (daysLeft == 1) "Tag" else "Tage"}"), tr("${money(snapshot.remainingCents / daysLeft)} a day", "${money(snapshot.remainingCents / daysLeft)} pro Tag"))
            }
            SummaryLine(tr("So far", "Bisher"), tr("${money(snapshot.avgDailyCents)} a day", "${money(snapshot.avgDailyCents)} pro Tag"))
            if (snapshot.plannedCents > 0L) SummaryLine(tr("Known payments ahead", "Anstehende Zahlungen"), money(snapshot.plannedCents))
            SummaryLine(tr("Expected in the end", "Voraussichtlich am Ende"), money(snapshot.forecastedTotalCents), accent)
        }
    }
}

@Composable
private fun SummaryLine(label: String, value: String, color: Color = MaterialTheme.colorScheme.onSurface) {
    Row(modifier = Modifier.fillMaxWidth()) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
        Text(value, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, color = color)
    }
}

@Composable
private fun SpendBreakdownCard(
    budget: WalletBudgetStatus,
    snapshot: BudgetAnalysisSnapshot,
    categoriesById: Map<Long, de.girocrab.wallet.core.Category>,
    privacyMode: Boolean,
) {
    var byLabel by rememberSaveable(budget.id) { mutableStateOf(false) }
    var parentId by remember(budget.id, snapshot.periodStartIso) { mutableStateOf<Long?>(null) }
    SystemBackHandler(enabled = parentId != null) { parentId = null }
    val parentName = parentId?.let { id -> categoriesById[id]?.label ?: snapshot.categorySlices.firstOrNull { it.categoryId == id }?.name }
    val slices = when {
        byLabel -> snapshot.labelSlices
        parentId != null -> snapshot.subcategorySlicesByParentId[parentId].orEmpty().withDistinctColors()
        else -> snapshot.categorySlices
    }
    fun canOpen(slice: CategorySpending) = !byLabel && parentId == null &&
        snapshot.subcategorySlicesByParentId[slice.categoryId ?: -1L].orEmpty().isNotEmpty()
    val total = if (parentId == null) snapshot.spentCents else slices.sumOf { it.amountCents }

    DetailCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = parentName ?: tr("What you spent it on", "Wofür du es ausgegeben hast"),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f),
            )
            if (parentId != null) TextButton(onClick = { parentId = null }) { Text(tr("All categories", "Alle Kategorien")) }
        }
        if (snapshot.labelSlices.any { it.categoryId != null } && parentId == null) {
            WalletSegmentedToggle(
                options = listOf(tr("By category", "Nach Kategorie"), tr("By label", "Nach Label")),
                selectedIndex = if (byLabel) 1 else 0,
                onSelect = { byLabel = it == 1 },
            )
        }
        if (slices.isEmpty()) {
            Hint(tr("Nothing spent in this period yet.", "In diesem Zeitraum noch nichts ausgegeben."))
        } else {
            // Records can carry several labels, so labels don't add up to a whole
            if (!byLabel && slices.size > 1) {
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    SpendingDonutChart(
                        items = slices,
                        totalCents = total,
                        currency = budget.currency,
                        privacyMode = privacyMode,
                        size = 176.dp,
                        strokeWidth = 26.dp,
                        centerLabel = parentName ?: tr("Spent", "Ausgegeben"),
                        onSliceClick = { slice -> if (canOpen(slice)) parentId = slice.categoryId },
                        onCenterClick = { parentId = null },
                    )
                }
            }
            Column {
                slices.forEach { slice ->
                    AmountRow(
                        name = slice.name,
                        detail = percent(slice.amountCents, total),
                        amount = formatMoney(slice.amountCents, budget.currency, privacyMode),
                        color = parseHexColor(slice.colorHex),
                        icon = if (byLabel) null else categoryIcon(slice.symbol, slice.name),
                        onClick = if (canOpen(slice)) ({ parentId = slice.categoryId }) else null,
                    )
                }
            }
        }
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
                    text = tr("Earlier periods", "Frühere Zeiträume"),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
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
            LegendItem(color = WalletEmerald, label = tr("On track", "Im Rahmen"))
            LegendItem(color = WalletAmber, label = tr("Spending fast", "Wird knapp"))
            LegendItem(color = WalletExpenseRed, label = tr("Over budget", "Überschritten"))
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
                    text = tr("Day by day", "Tag für Tag"),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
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
                        val suffix = if (pt.isForecast) tr(" (expected)", " (voraussichtlich)") else ""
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
                    text = tr("Not enough data yet", "Noch nicht genug Daten"),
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
            LegendItem(color = WalletEmerald, label = tr("Spent", "Ausgegeben"))
            LegendItem(color = WalletTransferBlue, label = tr("Expected", "Voraussichtlich"))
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
        val q = searchQuery.trim().lowercase()
        if (q.isEmpty()) {
            snapshot.matchingBookings
        } else {
            snapshot.matchingBookings.filter { b ->
                b.merchantName.lowercase().contains(q) ||
                    recordLabel(b.counterparty).lowercase().contains(q) ||
                    categoryLabel(b.categoryName).lowercase().contains(q) ||
                    b.note.lowercase().contains(q) ||
                    b.purpose.lowercase().contains(q) ||
                    b.accountName.lowercase().contains(q) ||
                    b.tags.any { it.name.lowercase().contains(q) }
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
            placeholder = { Text(tr("Search in records", "Buchungen durchsuchen")) },
            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
            trailingIcon = {
                if (searchQuery.isNotEmpty()) {
                    IconButton(onClick = { searchQuery = "" }) {
                        Icon(Icons.Rounded.Close, contentDescription = tr("Clear search", "Suche leeren"))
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
                text = "${filteredBookings.size} ${if (filteredBookings.size == 1) tr("record", "Buchung") else tr("records", "Buchungen")}",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = tr("Total: ${formatMoney(snapshot.spentCents, budget.currency, state.privacyMode)}", "Gesamt: ${formatMoney(snapshot.spentCents, budget.currency, state.privacyMode)}"),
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
                    text = if (searchQuery.isBlank()) tr("No matching records in this period", "Keine passenden Buchungen in diesem Zeitraum") else tr("No records match \"$searchQuery\"", "Keine Buchungen zu „$searchQuery“"),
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
