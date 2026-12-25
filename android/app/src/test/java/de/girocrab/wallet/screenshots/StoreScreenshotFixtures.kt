package de.girocrab.wallet.screenshots

import de.girocrab.wallet.platform.minusDays
import de.girocrab.wallet.investments.TrackedPosition
import de.girocrab.wallet.model.BudgetAnalysisSnapshot
import de.girocrab.wallet.model.BudgetCumulativePoint
import de.girocrab.wallet.model.BudgetPeriod
import de.girocrab.wallet.model.BudgetPeriodBar
import de.girocrab.wallet.model.BudgetTrackStatus
import de.girocrab.wallet.model.CategorySpending
import de.girocrab.wallet.model.ComparisonMetricSeries
import de.girocrab.wallet.model.PeriodComparisonData
import de.girocrab.wallet.model.SpendingNatureSummary
import de.girocrab.wallet.model.StatsTab
import de.girocrab.wallet.model.TimeRange
import de.girocrab.wallet.model.WalletBudgetStatus
import de.girocrab.wallet.model.WalletTab
import de.girocrab.wallet.model.WalletUiState
import de.girocrab.wallet.security.WalletVaultManager
import de.girocrab.wallet.core.Account
import de.girocrab.wallet.core.AccountKind
import de.girocrab.wallet.core.Booking
import de.girocrab.wallet.core.Category
import de.girocrab.wallet.core.CategoryRole
import de.girocrab.wallet.core.CategorySource
import de.girocrab.wallet.core.DailyBalance
import de.girocrab.wallet.core.FlowKind
import de.girocrab.wallet.core.MerchantInfo
import de.girocrab.wallet.core.MerchantKind
import de.girocrab.wallet.core.PeriodCashflow
import de.girocrab.wallet.core.PlannedKind
import de.girocrab.wallet.core.PlannedPayment
import de.girocrab.wallet.core.RecurrenceInterval
import de.girocrab.wallet.core.RecurringSeries
import de.girocrab.wallet.core.RecurringSource
import de.girocrab.wallet.model.categoryLabel
import de.girocrab.wallet.platform.tr
import kotlinx.datetime.LocalDate
import kotlin.math.roundToLong

/**
 * 100% synthetic, deterministic fixture data for CashFolio store screenshots.
 * Uses only pure Kotlin UniFFI data classes — never touches native .so or real user data.
 */
object StoreScreenshotFixtures {

    private const val GIRO = "Girokonto"

    const val ACCOUNT_GIRO_ID = 1L
    const val ACCOUNT_TAGESGELD_ID = 2L
    const val ACCOUNT_ETF_ID = 3L
    const val ACCOUNT_CASH_ID = 4L

    private const val CAT_GROCERIES_ID = 101L
    private const val CAT_HOUSING_ID = 102L
    private const val CAT_DINING_ID = 103L
    private const val CAT_MOBILITY_ID = 104L
    private const val CAT_SHOPPING_ID = 105L
    private const val CAT_SALARY_ID = 106L
    private const val CAT_LEISURE_ID = 107L
    private const val CAT_SUBSCRIPTIONS_ID = 108L

    // Fixed reference date so screenshots are 100% reproducible across runs
    val referenceDate: LocalDate = LocalDate(2026, 4, 18)

    fun buildBaseState(
        selectedTab: WalletTab = WalletTab.HOME,
        selectedStatsTab: StatsTab = StatsTab.SPENDING,
        selectedAccountIds: Set<Long> = emptySet(),
    ): WalletUiState {
        val accounts = listOf(
            makeAccount(
                id = ACCOUNT_GIRO_ID,
                name = GIRO,
                bankName = "Musterbank",
                iban = "DE89 5001 0517 5407 3249 31",
                kind = AccountKind.CHECKING,
                balanceCents = 4_280_50L,
                colorHex = "#FF6200",
                sfSymbol = "building.columns.fill",
                sortOrder = 0,
            ),
            makeAccount(
                id = ACCOUNT_TAGESGELD_ID,
                name = tr("Savings", "Tagesgeld"),
                bankName = "Musterbank",
                iban = "DE44 5001 0517 5407 8812 04",
                kind = AccountKind.SAVINGS,
                balanceCents = 12_450_00L,
                colorHex = "#00B87C",
                sfSymbol = "banknote.fill",
                sortOrder = 1,
            ),
            makeAccount(
                id = ACCOUNT_ETF_ID,
                name = "ETF-Depot",
                bankName = "Musterbank",
                iban = "DE12 5001 0517 5407 9920 11",
                kind = AccountKind.BROKERAGE,
                balanceCents = 18_640_00L,
                colorHex = "#1E88E5",
                sfSymbol = "chart.line.uptrend.xyaxis",
                sortOrder = 2,
            ),
            makeAccount(
                id = ACCOUNT_CASH_ID,
                name = tr("Cash", "Bargeld"),
                bankName = "Wallet",
                iban = "",
                kind = AccountKind.CASH,
                balanceCents = 185_00L,
                colorHex = "#FFA000",
                sfSymbol = "wallet.pass.fill",
                sortOrder = 3,
            ),
        )

        val categories = listOf(
            makeCategory(CAT_GROCERIES_ID, "Groceries", "cart.fill", "#43A047", 0, -286_40L, 450_00L, CategoryRole.CONSUMPTION),
            makeCategory(CAT_HOUSING_ID, "Home", "house.fill", "#5C6BC0", 1, -1_180_00L, null, CategoryRole.CONSUMPTION),
            makeCategory(CAT_DINING_ID, "Eating out", "fork.knife", "#FB8C00", 2, -142_80L, 200_00L, CategoryRole.CONSUMPTION),
            makeCategory(CAT_MOBILITY_ID, "Getting around", "tram.fill", "#00ACC1", 3, -89_50L, 150_00L, CategoryRole.CONSUMPTION),
            makeCategory(CAT_SHOPPING_ID, "Shopping", "bag.fill", "#EC407A", 4, -124_90L, null, CategoryRole.CONSUMPTION),
            makeCategory(CAT_SALARY_ID, "Salary", "banknote.fill", "#00A86B", 5, 3_650_00L, null, CategoryRole.SALARY),
            makeCategory(CAT_LEISURE_ID, "Free time", "sparkles", "#8E24AA", 6, -118_00L, 180_00L, CategoryRole.CONSUMPTION),
            makeCategory(CAT_SUBSCRIPTIONS_ID, "Streaming", "repeat", "#3949AB", 7, -54_90L, null, CategoryRole.CONSUMPTION),
        )

        val bookings = buildBookings()
        val shownBalance = accounts.filter { selectedAccountIds.isEmpty() || it.id in selectedAccountIds }.sumOf { it.balanceCents }
        val dayBalances = buildDailyBalances(days = 60, endBalanceCents = shownBalance)

        val spendingTotal = 1_996_50L
        val spendingByCategory = listOf(
            CategorySpending(CAT_HOUSING_ID, categoryLabel("Home"), "#5C6BC0", "house.fill", 1_180_00L, 1_180_00f / spendingTotal),
            CategorySpending(CAT_GROCERIES_ID, categoryLabel("Groceries"), "#43A047", "cart.fill", 286_40L, 286_40f / spendingTotal),
            CategorySpending(CAT_DINING_ID, categoryLabel("Eating out"), "#FB8C00", "fork.knife", 142_80L, 142_80f / spendingTotal),
            CategorySpending(CAT_SHOPPING_ID, categoryLabel("Shopping"), "#EC407A", "bag.fill", 124_90L, 124_90f / spendingTotal),
            CategorySpending(CAT_LEISURE_ID, categoryLabel("Free time"), "#8E24AA", "sparkles", 118_00L, 118_00f / spendingTotal),
            CategorySpending(CAT_MOBILITY_ID, categoryLabel("Getting around"), "#00ACC1", "tram.fill", 89_50L, 89_50f / spendingTotal),
            CategorySpending(CAT_SUBSCRIPTIONS_ID, categoryLabel("Streaming"), "#3949AB", "repeat", 54_90L, 54_90f / spendingTotal),
        )

        val walletBudgets = listOf(
            WalletBudgetStatus(
                id = "budget-groceries",
                name = categoryLabel("Groceries"),
                period = BudgetPeriod.MONTHLY,
                amountCents = 450_00L,
                currency = "EUR",
                categoryIds = setOf(CAT_GROCERIES_ID),
                notifyTrendingOver = true,
                notifyOverBudget = true,
                spentCents = 286_40L,
                periodLabel = tr("1 Apr – Today", "1. Apr – heute"),
            ),
            WalletBudgetStatus(
                id = "budget-dining",
                name = categoryLabel("Eating out"),
                period = BudgetPeriod.MONTHLY,
                amountCents = 200_00L,
                currency = "EUR",
                categoryIds = setOf(CAT_DINING_ID),
                notifyTrendingOver = true,
                spentCents = 142_80L,
                periodLabel = tr("1 Apr – Today", "1. Apr – heute"),
            ),
            WalletBudgetStatus(
                id = "budget-mobility",
                name = categoryLabel("Getting around"),
                period = BudgetPeriod.MONTHLY,
                amountCents = 150_00L,
                currency = "EUR",
                categoryIds = setOf(CAT_MOBILITY_ID),
                spentCents = 89_50L,
                periodLabel = tr("1 Apr – Today", "1. Apr – heute"),
            ),
            WalletBudgetStatus(
                id = "budget-leisure",
                name = categoryLabel("Free time"),
                period = BudgetPeriod.MONTHLY,
                amountCents = 180_00L,
                currency = "EUR",
                categoryIds = setOf(CAT_LEISURE_ID),
                spentCents = 118_00L,
                periodLabel = tr("1 Apr – Today", "1. Apr – heute"),
            ),
        )

        val cashflow = listOf(
            PeriodCashflow("2025-11", 3_520_00L, 2_210_00L),
            PeriodCashflow("2025-12", 4_180_00L, 2_640_00L),
            PeriodCashflow("2026-01", 3_650_00L, 2_190_00L),
            PeriodCashflow("2026-02", 3_650_00L, 2_085_00L),
            PeriodCashflow("2026-03", 3_790_00L, 2_240_00L),
            PeriodCashflow("2026-04", 3_650_00L, 1_996_50L),
        )

        val periodComparison = PeriodComparisonData(
            cashFlow = ComparisonMetricSeries(
                currentTotalCents = 1_653_50L,
                previousTotalCents = 1_410_00L,
                lastYearTotalCents = 1_240_00L,
                currentCumulative = listOf(2_470_00L, 2_310_00L, 2_180_00L, 2_020_00L, 1_890_00L, 1_760_00L, 1_653_50L),
                previousCumulative = listOf(2_340_00L, 2_190_00L, 1_980_00L, 1_820_00L, 1_680_00L, 1_530_00L, 1_410_00L),
                lastYearCumulative = listOf(2_180_00L, 2_020_00L, 1_840_00L, 1_690_00L, 1_510_00L, 1_360_00L, 1_240_00L),
            ),
            expenses = ComparisonMetricSeries(
                currentTotalCents = 1_996_50L,
                previousTotalCents = 2_240_00L,
                lastYearTotalCents = 2_190_00L,
                currentCumulative = listOf(1_180_00L, 1_320_00L, 1_470_00L, 1_610_00L, 1_750_00L, 1_880_00L, 1_996_50L),
                previousCumulative = listOf(1_210_00L, 1_390_00L, 1_560_00L, 1_740_00L, 1_910_00L, 2_080_00L, 2_240_00L),
                lastYearCumulative = listOf(1_160_00L, 1_340_00L, 1_520_00L, 1_680_00L, 1_850_00L, 2_010_00L, 2_190_00L),
            ),
            income = ComparisonMetricSeries(
                currentTotalCents = 3_650_00L,
                previousTotalCents = 3_650_00L,
                lastYearTotalCents = 3_430_00L,
                currentCumulative = listOf(3_650_00L, 3_650_00L, 3_650_00L, 3_650_00L, 3_650_00L, 3_650_00L, 3_650_00L),
                previousCumulative = listOf(3_650_00L, 3_650_00L, 3_650_00L, 3_650_00L, 3_650_00L, 3_650_00L, 3_650_00L),
                lastYearCumulative = listOf(3_430_00L, 3_430_00L, 3_430_00L, 3_430_00L, 3_430_00L, 3_430_00L, 3_430_00L),
            ),
            startDateIso = "2026-04-01",
            midDateIso = "2026-04-10",
            endDateIso = "2026-04-18",
        )

        val trackedPositions = listOf(
            TrackedPosition(
                id = "pos-msci-world",
                accountId = ACCOUNT_ETF_ID,
                symbol = "EUNL.DE",
                isin = "IE00B4L5Y983",
                name = "iShares Core MSCI World",
                shares = 95.0,
                avgBuyPriceCents = 84_20L,
                lastPriceCents = 101_40L,
                previousCloseCents = 100_55L,
                currency = "EUR",
                purchaseDate = "2023-03-15",
                updatedUnix = 1_776_500_000L,
            ),
            TrackedPosition(
                id = "pos-ftse-allworld",
                accountId = ACCOUNT_ETF_ID,
                symbol = "VWCE.DE",
                isin = "IE00BK5BQT80",
                name = "Vanguard FTSE All-World",
                shares = 48.0,
                avgBuyPriceCents = 106_50L,
                lastPriceCents = 126_25L,
                previousCloseCents = 125_40L,
                currency = "EUR",
                purchaseDate = "2023-09-01",
                updatedUnix = 1_776_500_000L,
            ),
            TrackedPosition(
                id = "pos-stoxx-600",
                accountId = ACCOUNT_ETF_ID,
                symbol = "EXSA.DE",
                isin = "DE0002635307",
                name = "iShares STOXX Europe 600",
                shares = 52.0,
                avgBuyPriceCents = 46_80L,
                lastPriceCents = 51_60L,
                previousCloseCents = 51_20L,
                currency = "EUR",
                purchaseDate = "2024-02-01",
                updatedUnix = 1_776_500_000L,
            ),
        )

        val plannedPayments = listOf(
            PlannedPayment(
                id = "plan-rent",
                kind = PlannedKind.STANDING_ORDER,
                accountId = ACCOUNT_GIRO_ID,
                accountName = GIRO,
                date = "2026-05-01",
                counterparty = "Hausverwaltung Bergmann",
                counterpartyIban = "DE21 7002 0270 0015 4421 09",
                amountCents = -1_180_00L,
                purpose = "Warmmiete Wohnung 4B",
                rhythmUnit = "month",
                rhythmInterval = 1u,
            ),
            PlannedPayment(
                id = "plan-etf",
                kind = PlannedKind.STANDING_ORDER,
                accountId = ACCOUNT_GIRO_ID,
                accountName = GIRO,
                date = "2026-05-02",
                counterparty = "ETF-Sparplan",
                counterpartyIban = "DE12 5001 0517 5407 9920 11",
                amountCents = -500_00L,
                purpose = "MSCI World & FTSE All-World",
                rhythmUnit = "month",
                rhythmInterval = 1u,
            ),
        )

        val recurringSeries = listOf(
            RecurringSeries(
                seriesKey = "rec-salary",
                baseKey = "salary",
                amountSpecific = false,
                name = tr("TechWorks salary", "Gehalt TechWorks"),
                categoryName = "Salary",
                categorySymbol = "banknote.fill",
                merchantDomain = null,
                accountId = ACCOUNT_GIRO_ID,
                interval = RecurrenceInterval.MONTHLY,
                customDates = emptyList(),
                amountCents = 3_650_00L,
                lastDate = "2026-04-01",
                lastBookingId = 1L,
                nextDue = "2026-05-01",
                occurrences = 14u,
                source = RecurringSource.DETECTED,
            ),
            RecurringSeries(
                seriesKey = "rec-electricity",
                baseKey = "electricity",
                amountSpecific = false,
                name = "Naturstrom Ökostrom",
                categoryName = "Home",
                categorySymbol = "house.fill",
                merchantDomain = "naturstrom.de",
                accountId = ACCOUNT_GIRO_ID,
                interval = RecurrenceInterval.MONTHLY,
                customDates = emptyList(),
                amountCents = -78_00L,
                lastDate = "2026-04-05",
                lastBookingId = 4L,
                nextDue = "2026-05-05",
                occurrences = 12u,
                source = RecurringSource.DETECTED,
            ),
            RecurringSeries(
                seriesKey = "rec-spotify",
                baseKey = "spotify",
                amountSpecific = true,
                name = "Spotify Duo",
                categoryName = "Streaming",
                categorySymbol = "repeat",
                merchantDomain = "spotify.com",
                accountId = ACCOUNT_GIRO_ID,
                interval = RecurrenceInterval.MONTHLY,
                customDates = emptyList(),
                amountCents = -14_99L,
                lastDate = "2026-04-12",
                lastBookingId = 8L,
                nextDue = "2026-05-12",
                occurrences = 18u,
                source = RecurringSource.DETECTED,
            ),
        )

        return WalletUiState(
            isLoading = false,
            error = null,
            vaultMode = WalletVaultManager.VaultMode.PERSONAL,
            privacyMode = false,
            screenshotProtection = false,
            biometricLockEnabled = false,
            isLocked = false,
            onboardingDismissed = true,
            selectedTab = selectedTab,
            selectedStatsTab = selectedStatsTab,
            selectedRange = TimeRange.THIS_MONTH,
            periodOffset = 0,
            monthStartDay = 1,
            activePeriodLabel = if (selectedTab == WalletTab.HOME) tr("Last 30D", "Letzte 30 Tage") else "April 2026",
            selectedAccountIds = selectedAccountIds,
            accounts = accounts,
            manualAccountIds = setOf(ACCOUNT_CASH_ID),
            totalBalanceCents = shownBalance,
            primaryCurrency = "EUR",
            bookings = bookings,
            dayBalances = if (selectedTab == WalletTab.HOME) dayBalances.filter { it.date >= "2026-03-20" } else dayBalances,
            periodIncomeCents = 3_650_00L,
            periodExpenseCents = spendingTotal,
            categories = categories,
            spendingByCategory = spendingByCategory,
            spendingNature = SpendingNatureSummary(
                needsCents = 1_555_90L,
                wantsCents = 440_60L,
                savingsCents = 1_653_50L,
            ),
            periodComparison = periodComparison,
            walletBudgets = walletBudgets,
            cashflow = cashflow,
            plannedPayments = plannedPayments,
            recurringSeries = recurringSeries,
            trackedPositions = trackedPositions,
            investmentCashByAccount = mapOf(ACCOUNT_ETF_ID to 263_80L),
        )
    }

    fun buildGroceriesBudgetSnapshot(state: WalletUiState): BudgetAnalysisSnapshot {
        val groceryBookings = state.bookings.filter { it.categoryId == CAT_GROCERIES_ID }
        val cumulativePoints = listOf(
            BudgetCumulativePoint("2026-04-01", 0L, false),
            BudgetCumulativePoint("2026-04-03", 58_40L, false),
            BudgetCumulativePoint("2026-04-06", 112_90L, false),
            BudgetCumulativePoint("2026-04-09", 156_20L, false),
            BudgetCumulativePoint("2026-04-12", 204_80L, false),
            BudgetCumulativePoint("2026-04-15", 248_10L, false),
            BudgetCumulativePoint("2026-04-18", 286_40L, false),
            // Forecast tail to month end
            BudgetCumulativePoint("2026-04-22", 341_00L, true),
            BudgetCumulativePoint("2026-04-26", 392_00L, true),
            BudgetCumulativePoint("2026-04-30", 434_00L, true),
        )

        val trendBars = listOf(
            BudgetPeriodBar("Nov", 418_00L, 450_00L, BudgetTrackStatus.ON_TRACK),
            BudgetPeriodBar(tr("Dec", "Dez"), 486_00L, 450_00L, BudgetTrackStatus.OVER_BUDGET),
            BudgetPeriodBar("Jan", 394_00L, 450_00L, BudgetTrackStatus.ON_TRACK),
            BudgetPeriodBar("Feb", 412_00L, 450_00L, BudgetTrackStatus.ON_TRACK),
            BudgetPeriodBar(tr("Mar", "Mär"), 438_00L, 450_00L, BudgetTrackStatus.ON_TRACK),
            BudgetPeriodBar("Apr", 286_40L, 450_00L, BudgetTrackStatus.ON_TRACK),
        )

        val categorySlices = listOf(
            CategorySpending(CAT_GROCERIES_ID, tr("Supermarket", "Supermarkt"), "#43A047", "cart.fill", 198_20L, 0.692f),
            CategorySpending(null, tr("Organic & bakery", "Bio & Bäckerei"), "#66BB6A", "cart.fill", 56_40L, 0.197f),
            CategorySpending(null, tr("Market", "Wochenmarkt"), "#26A69A", "cart.fill", 31_80L, 0.111f),
        )

        return BudgetAnalysisSnapshot(
            periodStartIso = "2026-04-01",
            periodEndIso = "2026-04-30",
            periodLabel = tr("1 Apr – Today", "1. Apr – heute"),
            statusDateIso = "2026-04-18",
            daysElapsed = 18,
            totalDays = 30,
            spentCents = 286_40L,
            remainingCents = 163_60L,
            avgDailyCents = 15_91L,
            plannedCents = 0L,
            otherEstimateCents = 147_60L,
            forecastedTotalCents = 434_00L,
            vsPastPeriodPct = -8,
            vsBudgetPct = -4,
            trackStatus = BudgetTrackStatus.ON_TRACK,
            categorySlices = categorySlices,
            labelSlices = emptyList(),
            trendBars = trendBars,
            cumulativePoints = cumulativePoints,
            matchingBookings = groceryBookings,
        )
    }

    private fun buildBookings(): List<Booking> = listOf(
        makeBooking(10L, ACCOUNT_GIRO_ID, GIRO, "2026-04-18", -38_30L, "REWE Markt", "Weekly groceries", CAT_GROCERIES_ID, "Groceries", "#43A047", "cart.fill", MerchantKind.SUPERMARKET),
        makeBooking(11L, ACCOUNT_GIRO_ID, GIRO, "2026-04-17", -29_50L, "Café Mitte", "Lunch with team", CAT_DINING_ID, "Eating out", "#FB8C00", "fork.knife", MerchantKind.RESTAURANT),
        makeBooking(12L, ACCOUNT_GIRO_ID, GIRO, "2026-04-15", -43_30L, "Alnatura Bio", "Organic groceries", CAT_GROCERIES_ID, "Groceries", "#43A047", "cart.fill", MerchantKind.SUPERMARKET),
        makeBooking(13L, ACCOUNT_GIRO_ID, GIRO, "2026-04-14", -49_00L, "Deutsche Bahn", "Deutschlandticket", CAT_MOBILITY_ID, "Getting around", "#00ACC1", "tram.fill", MerchantKind.MOBILITY),
        makeBooking(14L, ACCOUNT_GIRO_ID, GIRO, "2026-04-12", -48_60L, "EDEKA Center", "Groceries & bakery", CAT_GROCERIES_ID, "Groceries", "#43A047", "cart.fill", MerchantKind.SUPERMARKET),
        makeBooking(15L, ACCOUNT_GIRO_ID, GIRO, "2026-04-12", -14_99L, "Spotify Duo", "Monthly subscription", CAT_SUBSCRIPTIONS_ID, "Streaming", "#3949AB", "repeat", MerchantKind.STREAMING),
        makeBooking(16L, ACCOUNT_GIRO_ID, GIRO, "2026-04-09", -43_30L, "REWE Markt", "Groceries", CAT_GROCERIES_ID, "Groceries", "#43A047", "cart.fill", MerchantKind.SUPERMARKET),
        makeBooking(17L, ACCOUNT_GIRO_ID, GIRO, "2026-04-06", -54_50L, "EDEKA Center", "Weekend groceries", CAT_GROCERIES_ID, "Groceries", "#43A047", "cart.fill", MerchantKind.SUPERMARKET),
        makeBooking(18L, ACCOUNT_GIRO_ID, GIRO, "2026-04-03", -58_40L, "Alnatura Bio", "Groceries & market", CAT_GROCERIES_ID, "Groceries", "#43A047", "cart.fill", MerchantKind.SUPERMARKET),
        makeBooking(19L, ACCOUNT_GIRO_ID, GIRO, "2026-04-02", -1_180_00L, "Hausverwaltung Bergmann", "Warmmiete April", CAT_HOUSING_ID, "Home", "#5C6BC0", "house.fill", MerchantKind.UNKNOWN),
        makeBooking(20L, ACCOUNT_GIRO_ID, GIRO, "2026-04-01", 3_650_00L, "TechWorks GmbH", "Gehalt April 2026", CAT_SALARY_ID, "Salary", "#00A86B", "banknote.fill", MerchantKind.UNKNOWN, isSalary = true, flow = FlowKind.INCOME),
    )

    private fun buildDailyBalances(days: Int, endBalanceCents: Long): List<DailyBalance> {
        val startBalance = endBalanceCents - 3_180_00L
        return (0 until days).map { idx ->
            val date = referenceDate.minusDays((days - 1 - idx).toLong())
            val progress = idx.toDouble() / (days - 1).coerceAtLeast(1)
            // Smooth, natural upward wealth trajectory ending cleanly at endBalanceCents
            val wave = kotlin.math.sin(idx * 0.19) * 340_00.0 + kotlin.math.sin(idx * 0.41) * 110_00.0
            val taper = 1.0 - (progress * progress * progress * 0.65)
            val value = if (idx == days - 1) {
                endBalanceCents
            } else {
                (startBalance + progress * 3_180_00.0 + wave * taper).roundToLong()
            }
            DailyBalance(date = date.toString(), balanceCents = value)
        }
    }

    private fun makeAccount(
        id: Long,
        name: String,
        bankName: String,
        iban: String,
        kind: AccountKind,
        balanceCents: Long,
        colorHex: String,
        sfSymbol: String,
        sortOrder: Int,
    ): Account = Account(
        id = id,
        connectionId = null,
        connector = null,
        groupId = 1L,
        name = name,
        bankName = bankName,
        owner = "Alex Meyer",
        iban = iban,
        ibanEditable = true,
        accountNumber = "",
        currency = "EUR",
        kind = kind,
        balanceCents = balanceCents,
        balanceDate = referenceDate.toString(),
        sfSymbol = sfSymbol,
        customSymbol = false,
        sortOrder = sortOrder,
        transactionCount = 42u,
        uncategorizedCount = 0u,
        newCount = 0u,
        initialBalanceCents = null,
        creditLimitCents = null,
        availableCreditCents = null,
        userGroupUuid = null,
        includeInTotal = true,
        inTotal = true,
        inHistory = true,
        colorHex = colorHex,
        archivedUnix = null,
        accessRevoked = false,
        openingBalanceCents = null,
        openingBalanceDate = "2025-01-01",
        balanceDerived = false,
        note = "",
        bankLabel = bankName,
        lastFetchUnix = System.currentTimeMillis() / 1000L,
    )

    private fun makeCategory(
        id: Long,
        name: String,
        sfSymbol: String,
        colorHex: String,
        sortOrder: Int,
        totalCents: Long,
        budgetCents: Long?,
        role: CategoryRole,
    ): Category = Category(
        id = id,
        parentId = null,
        name = name,
        editName = name,
        sfSymbol = sfSymbol,
        colorHex = colorHex,
        sortOrder = sortOrder,
        depth = 0u,
        path = name,
        ownTotalCents = totalCents,
        totalCents = totalCents,
        transactionCount = 8u,
        budgetCents = budgetCents,
        role = role,
        effectiveRole = role,
        inheritedRole = role,
    )

    private fun makeBooking(
        id: Long,
        accountId: Long,
        accountName: String,
        date: String,
        amountCents: Long,
        counterparty: String,
        purpose: String,
        categoryId: Long,
        categoryName: String,
        categoryColorHex: String,
        categorySymbol: String,
        merchantKind: MerchantKind,
        isSalary: Boolean = false,
        flow: FlowKind = FlowKind.CONSUMPTION,
    ): Booking = Booking(
        id = id,
        accountId = accountId,
        accountName = accountName,
        bookingDate = date,
        valueDate = date,
        amountCents = amountCents,
        currency = "EUR",
        counterparty = counterparty,
        counterpartyIban = "",
        purpose = purpose,
        bookingText = "SEPA",
        categoryId = categoryId,
        categoryName = categoryName,
        categoryPath = categoryName,
        categoryColorHex = categoryColorHex,
        categorySymbol = categorySymbol,
        categorySource = CategorySource.RULE,
        ruleId = null,
        checked = true,
        merchant = MerchantInfo(
            key = counterparty.lowercase().replace(" ", "-"),
            name = counterparty,
            domain = "",
            monogram = counterparty.take(2).uppercase(),
            colorHex = categoryColorHex,
            sfSymbol = categorySymbol,
            kind = merchantKind,
            known = true,
            isin = "",
            wkn = "",
            assetClass = "",
            svgPath = "",
            iconSlug = "",
            domainCandidates = emptyList(),
            domainSource = "",
            isPerson = false,
        ),
        merchantName = counterparty,
        merchantDomain = null,
        merchantSvgPath = null,
        merchantHexColor = categoryColorHex,
        paymentMethod = "Card",
        flow = flow,
        transferReason = null,
        cleanPurpose = purpose,
        accountKind = AccountKind.CHECKING,
        documentCount = 0u,
        note = "",
        purposeCode = "",
        gvc = "",
        salaryFlag = if (isSalary) true else null,
        isSalary = isSalary,
        recurrenceKey = "",
        isPending = false,
        itemRefs = "",
    )
}
