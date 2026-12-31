package de.girocrab.wallet

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Category
import androidx.compose.material.icons.rounded.QuestionMark
import de.girocrab.wallet.investments.PortfolioTracker
import de.girocrab.wallet.investments.PortfolioTrade
import de.girocrab.wallet.investments.TrackedPosition
import de.girocrab.wallet.model.AutoCategorizer
import de.girocrab.wallet.model.BudgetAnalytics
import de.girocrab.wallet.model.BudgetBakersApiImporter
import de.girocrab.wallet.model.BudgetPeriod
import de.girocrab.wallet.model.BudgetTrackStatus
import de.girocrab.wallet.model.WalletBudgetStatus
import de.girocrab.wallet.model.CsvImport
import de.girocrab.wallet.model.WalletViewModel
import de.girocrab.wallet.sync.BankDiscoveryResolver
import de.girocrab.wallet.sync.PreferredSyncProtocol
import de.girocrab.wallet.ui.components.categoryIcon
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue
import kotlin.test.Test
import kotlinx.datetime.LocalDate

class WalletLogicTest {

    @Test
    fun splitCsvRecords_preservesMultilineQuotedNotes() {
        val csv = """
            account;category;currency;amount;ref_currency_amount;type;payment_type;note;date;transfer;payee;labels
            Cash;Groceries;EUR;12.50;12.50;Expense;Cash;"Line 1
            Line 2
            Line 3";2026-05-01T10:00:00.000Z;false;Supermarket;Food
            Cash;Others;EUR;31.11;31.11;Income;Cash;Simple note;2026-05-02T10:00:00.000Z;false;Friend;
        """.trimIndent()

        val records = CsvImport.splitCsvRecords(csv)
        assertEquals(3, records.size)
        assertTrue(records[1].contains("Line 1\nLine 2\nLine 3"))
        assertTrue(records[2].contains("31.11"))
    }

    @Test
    fun preprocessWalletCsv_mapsLeafCategoriesAndTransfers_andKeepsMultilineRowsIntact() {
        val csv = "account;category;currency;amount;ref_currency_amount;type;payment_type;note;date;transfer;payee;labels\n" +
            "N26;Software, apps, games;EUR;11.15;11.15;Expense;Transfer;\"GITLAB\nINC.\";2026-05-01T00:00:00.000Z;false;GITLAB;\n" +
            "Cash;Transfer, withdraw;EUR;50.00;50.00;Income;Transfer;Save;2026-05-02T00:00:00.000Z;true;Me;\n"

        val outBytes = CsvImport.preprocessWalletCsvIfApplicable(csv.encodeToByteArray(), "export.csv")
        val outText = outBytes.decodeToString()
        val records = CsvImport.splitCsvRecords(outText)

        assertEquals(3, records.size)
        assertTrue(records[1].contains("Free time › Apps & games"), "Expected full category path, got: ${records[1]}")
        assertTrue(records[1].contains("\"GITLAB\nINC.\""), "Expected multiline note to stay quoted, got: ${records[1]}")
        assertTrue(records[2].contains(";Transfer;"), "Expected neutral Transfer category, got: ${records[2]}")
    }

    @Test
    fun portfolioRecompute_handlesBuyPartialSellAndTradeDeletion() {
        val accId = 7L
        val existing = listOf(
            TrackedPosition(
                id = "pos-1",
                accountId = accId,
                symbol = "EUNL.DE",
                isin = "IE00B4L5Y983",
                name = "iShares Core MSCI World",
                shares = 0.0,
                avgBuyPriceCents = 0L,
                lastPriceCents = 105_00L,
                currency = "EUR",
                purchaseDate = "2026-01-01",
                updatedUnix = 1_700_000_000L,
            ),
        )
        val buy1 = PortfolioTrade(
            id = "t1", accountId = accId, symbol = "EUNL.DE", isin = "IE00B4L5Y983",
            name = "iShares Core MSCI World", isBuy = true, shares = 10.0, totalCents = 900_00L,
            dateIso = "2026-01-10", bookingId = 101L,
        )
        val buy2 = PortfolioTrade(
            id = "t2", accountId = accId, symbol = "EUNL.DE", isin = "IE00B4L5Y983",
            name = "iShares Core MSCI World", isBuy = true, shares = 10.0, totalCents = 1100_00L,
            dateIso = "2026-02-10", bookingId = 102L,
        )
        val sell1 = PortfolioTrade(
            id = "t3", accountId = accId, symbol = "EUNL.DE", isin = "IE00B4L5Y983",
            name = "iShares Core MSCI World", isBuy = false, shares = 5.0, totalCents = 550_00L,
            dateIso = "2026-03-10", bookingId = 103L,
        )

        val afterTrades = PortfolioTracker.recomputePositionsFromTrades(
            trades = listOf(buy1, buy2, sell1),
            existingPositions = existing,
            affectedKeys = setOf(accId to "EUNL.DE"),
        )
        assertEquals(1, afterTrades.size)
        val pos = afterTrades.first()
        assertEquals(15.0, pos.shares, 0.0001)
        // Weighted average buy cost: (900 + 1100) / 20 = 100.00 EUR = 10000 cents
        assertEquals(100_00L, pos.avgBuyPriceCents)
        // Live price preserved from existing position
        assertEquals(105_00L, pos.lastPriceCents)

        // Deleting all trades removes the position cleanly
        val afterDeleteAll = PortfolioTracker.recomputePositionsFromTrades(
            trades = emptyList(),
            existingPositions = afterTrades,
            affectedKeys = setOf(accId to "EUNL.DE"),
        )
        assertTrue(afterDeleteAll.isEmpty())
    }

    @Test
    fun parsePortfolioTradesCsv_usesExactTotalEurWhenProvided() {
        val csv = """
            date,type,isin,symbol,name,shares,price_eur,total_eur,fees_eur
            2026-04-01,BUY,IE00B4L5Y983,EUNL.DE,MSCI World,3.3333,90.00,300.01,0.00
            2026-04-15,SELL,IE00B4L5Y983,EUNL.DE,MSCI World,1.0000,95.50,95.50,0.00
        """.trimIndent()

        val parsed = PortfolioTracker.parsePortfolioTradesCsv(csv)
        assertEquals(2, parsed.size)
        assertTrue(parsed[0].isBuy)
        assertEquals(300_01L, parsed[0].totalEurCents)
        assertFalse(parsed[1].isBuy)
        assertEquals(95_50L, parsed[1].totalEurCents)
    }

    @Test
    fun matchesCategoryFilters_supportsIncludeExcludeAndMultiLevelHierarchy() {
        fun cat(id: Long, parentId: Long?) = de.girocrab.wallet.core.Category(
            id = id,
            parentId = parentId,
            name = "Cat$id",
            editName = "Cat$id",
            sfSymbol = "",
            colorHex = "#000000",
            sortOrder = 0,
            depth = 0u,
            path = "Cat$id",
            ownTotalCents = 0L,
            totalCents = 0L,
            transactionCount = 0u,
            budgetCents = null,
            role = de.girocrab.wallet.core.CategoryRole.CONSUMPTION,
            effectiveRole = de.girocrab.wallet.core.CategoryRole.CONSUMPTION,
            inheritedRole = de.girocrab.wallet.core.CategoryRole.CONSUMPTION,
        )
        // 3-level tree: 1 (Life) -> 2 (Travel) -> 3 (Flights), plus 4 (Food)
        val map = mapOf(
            1L to cat(1L, null),
            2L to cat(2L, 1L),
            3L to cat(3L, 2L),
            4L to cat(4L, null),
        )

        // Exclude ancestor (2 = Travel) excludes descendant (3 = Flights) but keeps Food (4)
        assertFalse(de.girocrab.wallet.model.WalletViewModel.matchesCategoryFilters(3L, emptySet(), setOf(2L), map))
        assertTrue(de.girocrab.wallet.model.WalletViewModel.matchesCategoryFilters(4L, emptySet(), setOf(2L), map))

        // Include root (1 = Life) while excluding sub (2 = Travel) keeps Life(1) and drops Flights(3)
        assertTrue(de.girocrab.wallet.model.WalletViewModel.matchesCategoryFilters(1L, setOf(1L), setOf(2L), map))
        assertFalse(de.girocrab.wallet.model.WalletViewModel.matchesCategoryFilters(3L, setOf(1L), setOf(2L), map))
        assertFalse(de.girocrab.wallet.model.WalletViewModel.matchesCategoryFilters(4L, setOf(1L), setOf(2L), map))
    }

    @Test
    fun autoCategorizer_matchesHistoryIbanPayeeTokenAndKeywordFallbacks() {
        fun cat(id: Long, name: String, role: de.girocrab.wallet.core.CategoryRole = de.girocrab.wallet.core.CategoryRole.CONSUMPTION) =
            de.girocrab.wallet.core.Category(
                id = id, parentId = null, name = name, editName = name, sfSymbol = "", colorHex = "#000000",
                sortOrder = 0, depth = 0u, path = name, ownTotalCents = 0L, totalCents = 0L,
                transactionCount = 0u, budgetCents = null, role = role, effectiveRole = role, inheritedRole = role,
            )

        fun booking(
            id: Long,
            amountCents: Long,
            counterparty: String,
            iban: String = "",
            purpose: String = "",
            categoryId: Long? = null,
        ) = de.girocrab.wallet.core.Booking(
            id = id,
            accountId = 1L,
            accountName = "Giro",
            bookingDate = "2026-04-01",
            valueDate = "2026-04-01",
            amountCents = amountCents,
            currency = "EUR",
            counterparty = counterparty,
            counterpartyIban = iban,
            purpose = purpose,
            bookingText = "",
            categoryId = categoryId,
            categoryName = "",
            categoryPath = "",
            categoryColorHex = "",
            categorySymbol = "",
            categorySource = de.girocrab.wallet.core.CategorySource.NONE,
            ruleId = null,
            checked = false,
            merchant = de.girocrab.wallet.core.MerchantInfo(
                key = "", name = "", domain = "", monogram = "", colorHex = "", sfSymbol = "",
                kind = de.girocrab.wallet.core.MerchantKind.SUPERMARKET, known = false, isin = "",
                wkn = "", assetClass = "", svgPath = "", iconSlug = "",
                domainCandidates = emptyList(), domainSource = "", isPerson = false,
            ),
            merchantName = "",
            merchantDomain = null,
            merchantSvgPath = null,
            merchantHexColor = "",
            paymentMethod = "",
            flow = if (amountCents > 0L) de.girocrab.wallet.core.FlowKind.INCOME else de.girocrab.wallet.core.FlowKind.CONSUMPTION,
            cleanPurpose = purpose,
            accountKind = de.girocrab.wallet.core.AccountKind.CHECKING,
            documentCount = 0u,
            note = "",
            purposeCode = "",
            gvc = "",
            salaryFlag = null,
            isSalary = false,
            recurrenceKey = "",
            isPending = false,
            itemRefs = "",
            tags = emptyList(),
            splitCount = 0u,
        )

        val categories = listOf(
            cat(1L, "Groceries"),
            cat(2L, "Insurance"),
            cat(3L, "Apps & games"),
            cat(4L, "Salary", de.girocrab.wallet.core.CategoryRole.INCOME),
            cat(5L, "Rent"),
            cat(6L, "Transfer", de.girocrab.wallet.core.CategoryRole.NEUTRAL),
        )

        val history = listOf(
            // Past IBAN match for Rent
            booking(10L, -950_00L, "Vermieter GmbH", iban = "DE89370400440532013000", categoryId = 5L),
            // Past payee match for REWE
            booking(11L, -42_15L, "REWE SAGT DANKE 1024 Berlin", categoryId = 1L),
            // Neutral transfer in history must be ignored
            booking(12L, -100_00L, "Self Transfer", iban = "DE11111111111111111111", categoryId = 6L),
        )

        val targets = listOf(
            // 1. IBAN match (different counterparty string, same IBAN) -> Rent (5)
            booking(20L, -950_00L, "Miete April", iban = "DE89370400440532013000"),
            // 2. Normalized payee / token match -> Groceries (1)
            booking(21L, -18_90L, "REWE Markt 4123 Hamburg"),
            // 3. Keyword fallback (German insurance) -> Insurances (2)
            booking(22L, -62_10L, "Baloise Lebensversicherung AG", purpose = "Berufsunfähigkeit"),
            // 4. Keyword fallback (Software) -> Software, apps, games (3)
            booking(23L, -11_15L, "GITLAB INC."),
            // 5. Income keyword fallback (positive sign) -> Wage, invoices (4)
            booking(24L, 3200_00L, "ACME Corp", purpose = "Gehalt April 2026"),
            // 6. Positive income with same IBAN as expense Rent must NOT copy expense Rent
            booking(25L, 120_00L, "Nebenkosten Erstattung", iban = "DE89370400440532013000"),
            // 7. Already confirmed (checked = true) uncategorized record must NEVER be modified
            booking(26L, -19_99L, "GITLAB INC.").copy(checked = true),
        )

        val suggestions = de.girocrab.wallet.model.AutoCategorizer.suggestCategories(targets, history, categories)
        assertEquals(5L, suggestions[20L])
        assertEquals(1L, suggestions[21L])
        assertEquals(2L, suggestions[22L])
        assertEquals(3L, suggestions[23L])
        assertEquals(4L, suggestions[24L])
        assertFalse(suggestions[25L] == 5L, "Positive refund should not inherit expense Rent category")
        assertFalse(suggestions.containsKey(26L), "Confirmed (checked) records must never be auto-categorized")
    }

    @Test
    fun historicalHoldingsValuation_replaysTradesAndForwardFillsDailyPrices() {
        val accId = 42L
        val trades = listOf(
            PortfolioTrade(
                id = "t1", accountId = accId, symbol = "EUNL.DE", isin = "IE00B4L5Y983",
                name = "MSCI World", isBuy = true, shares = 10.0, totalCents = 1000_00L,
                dateIso = "2026-01-12", bookingId = 1L,
            ),
            PortfolioTrade(
                id = "t2", accountId = accId, symbol = "EUNL.DE", isin = "IE00B4L5Y983",
                name = "MSCI World", isBuy = false, shares = 4.0, totalCents = 440_00L,
                dateIso = "2026-01-16", bookingId = 2L,
            ),
        )
        val rawPrices = mapOf(
            "2026-01-12" to 100_00L,
            "2026-01-15" to 108_00L,
            "2026-01-16" to 110_00L,
        )
        // Verify encode/decode round-trip
        val encoded = PortfolioTracker.encodeDailyPrices(rawPrices)
        val decoded = PortfolioTracker.decodeDailyPrices(encoded)
        assertEquals(rawPrices, decoded)

        val dates = listOf("2026-01-10", "2026-01-12", "2026-01-14", "2026-01-15", "2026-01-17")
        val values = PortfolioTracker.computeHistoricalHoldingsValueByDate(
            dates = dates,
            activeAccountIds = setOf(accId),
            positions = emptyList(),
            trades = trades,
            dailyPricesEurBySymbol = mapOf("EUNL.DE" to decoded),
        )

        // Before first buy -> 0
        assertEquals(0L, values["2026-01-10"])
        // Day of buy: 10 shares * 100.00 EUR = 1000.00 EUR
        assertEquals(1000_00L, values["2026-01-12"])
        // Forward-filled from 2026-01-12 (no price on 2026-01-14): 10 * 100.00 = 1000.00 EUR
        assertEquals(1000_00L, values["2026-01-14"])
        // Price rose to 108.00 EUR: 10 * 108.00 = 1080.00 EUR
        assertEquals(1080_00L, values["2026-01-15"])
        // Weekend 2026-01-17 after selling 4 shares on 2026-01-16: 6 shares * 110.00 = 660.00 EUR
        assertEquals(660_00L, values["2026-01-17"])
    }

    @Test
    fun densifyDailyBalances_fillsSparseGapsAcrossYearAndPreservesEndpoints() {
        val sparse = listOf(
            de.girocrab.wallet.core.DailyBalance(date = "2026-01-07", balanceCents = 23_000_00L),
            de.girocrab.wallet.core.DailyBalance(date = "2026-09-07", balanceCents = 30_000_00L),
        )
        val dense = de.girocrab.wallet.model.WalletViewModel.densifyDailyBalances(
            raw = sparse,
            endDateIso = "2026-12-22",
            maxPoints = 84,
        )
        assertTrue(dense.size in 60..90, "Expected ~70-86 dense points across the year, got ${dense.size}")
        assertEquals("2026-01-07", dense.first().date)
        assertEquals(23_000_00L, dense.first().balanceCents)
        assertEquals("2026-12-22", dense.last().date)
        assertEquals(30_000_00L, dense.last().balanceCents)
        // A point in May should still hold the Jan cash balance (plateau), not an interpolated diagonal
        val mayPoint = dense.first { it.date.startsWith("2026-05") }
        assertEquals(23_000_00L, mayPoint.balanceCents)
    }

    @Test
    fun resolveStatsAccountIds_handlesDefaultClosedExplicitAndAllExcluded() {
        fun account(
            id: Long,
            inTotal: Boolean,
            includeInTotal: Boolean,
            archivedUnix: Long? = null,
        ) = de.girocrab.wallet.core.Account(
            id = id,
            connectionId = null,
            connector = null,
            groupId = 0L,
            name = "Acc$id",
            bankName = "Bank",
            owner = "",
            iban = "",
            ibanEditable = false,
            accountNumber = "",
            currency = "EUR",
            kind = de.girocrab.wallet.core.AccountKind.CHECKING,
            balanceCents = 100_00L,
            balanceDate = "2026-04-01",
            sfSymbol = "",
            customSymbol = false,
            sortOrder = 0,
            transactionCount = 0u,
            uncategorizedCount = 0u,
            newCount = 0u,
            initialBalanceCents = null,
            creditLimitCents = null,
            availableCreditCents = null,
            userGroupUuid = null,
            includeInTotal = includeInTotal,
            inTotal = inTotal,
            inHistory = includeInTotal,
            colorHex = "#00897B",
            archivedUnix = archivedUnix,
            accessRevoked = false,
            openingBalanceCents = null,
            openingBalanceDate = "",
            balanceDerived = false,
            note = "",
            bankLabel = null,
            lastFetchUnix = null,
        )

        val activeIncluded = account(id = 1L, inTotal = true, includeInTotal = true, archivedUnix = null)
        // Matches real girocrab-core output: archived accounts have inTotal = false while includeInTotal = true
        val closedIncluded = account(id = 2L, inTotal = false, includeInTotal = true, archivedUnix = 1_700_000_000L)
        val activeExcluded = account(id = 3L, inTotal = false, includeInTotal = false, archivedUnix = null)
        val closedExcluded = account(id = 4L, inTotal = false, includeInTotal = false, archivedUnix = 1_700_000_000L)
        val allAccounts = listOf(activeIncluded, closedIncluded, activeExcluded, closedExcluded)

        // Default (no selection): includes active AND closed/archived accounts with includeInTotal = true
        // (even when girocrab-core sets inTotal = false on archived accounts), and excludes includeInTotal = false.
        val defaultIds = WalletViewModel.resolveStatsAccountIds(emptySet(), allAccounts)
        assertEquals(listOf(1L, 2L), defaultIds)
        assertTrue(2L in defaultIds, "Closed account with includeInTotal=true must be included")
        assertFalse(4L in defaultIds, "Closed account with includeInTotal=false must be excluded")

        // Explicit selection: returns exact selected IDs even if includeInTotal = false.
        val explicitIds = WalletViewModel.resolveStatsAccountIds(setOf(3L, 4L), allAccounts)
        assertEquals(setOf(3L, 4L), explicitIds.toSet())
        assertEquals(2, explicitIds.size)

        // All accounts have includeInTotal = false: returns empty list and queryAccountIds falls back to listOf(-1L).
        val allExcludedAccounts = listOf(activeExcluded, closedExcluded)
        val emptyIds = WalletViewModel.resolveStatsAccountIds(emptySet(), allExcludedAccounts)
        assertTrue(emptyIds.isEmpty())
        val queryAccountIds = if (emptyIds.isEmpty()) listOf(-1L) else emptyIds
        assertEquals(listOf(-1L), queryAccountIds)
    }

    @Test
    fun billingMonthBounds_handlesPaydayStartDaysAndYearBoundary() {
        // startDay = 1 (calendar month)
        assertEquals(
            LocalDate(2026, 4, 1) to LocalDate(2026, 4, 30),
            WalletViewModel.billingMonthBounds(LocalDate(2026, 4, 1), startDay = 1),
        )
        assertEquals(
            LocalDate(2026, 4, 1) to LocalDate(2026, 4, 30),
            WalletViewModel.billingMonthBounds(LocalDate(2026, 4, 18), startDay = 1),
        )
        assertEquals(
            LocalDate(2026, 12, 1) to LocalDate(2026, 12, 31),
            WalletViewModel.billingMonthBounds(LocalDate(2026, 12, 31), startDay = 1),
        )
        assertEquals(
            LocalDate(2027, 1, 1) to LocalDate(2027, 1, 31),
            WalletViewModel.billingMonthBounds(LocalDate(2027, 1, 1), startDay = 1),
        )

        // startDay = 15 (before payday, on payday, after payday, Dec->Jan boundary)
        assertEquals(
            LocalDate(2026, 3, 15) to LocalDate(2026, 4, 14),
            WalletViewModel.billingMonthBounds(LocalDate(2026, 4, 14), startDay = 15),
        )
        assertEquals(
            LocalDate(2026, 4, 15) to LocalDate(2026, 5, 14),
            WalletViewModel.billingMonthBounds(LocalDate(2026, 4, 15), startDay = 15),
        )
        assertEquals(
            LocalDate(2026, 4, 15) to LocalDate(2026, 5, 14),
            WalletViewModel.billingMonthBounds(LocalDate(2026, 4, 20), startDay = 15),
        )
        assertEquals(
            LocalDate(2026, 12, 15) to LocalDate(2027, 1, 14),
            WalletViewModel.billingMonthBounds(LocalDate(2026, 12, 20), startDay = 15),
        )
        assertEquals(
            LocalDate(2026, 12, 15) to LocalDate(2027, 1, 14),
            WalletViewModel.billingMonthBounds(LocalDate(2027, 1, 10), startDay = 15),
        )

        // startDay = 25 (before payday, on payday, after payday, Dec->Jan boundary)
        assertEquals(
            LocalDate(2026, 4, 25) to LocalDate(2026, 5, 24),
            WalletViewModel.billingMonthBounds(LocalDate(2026, 5, 10), startDay = 25),
        )
        assertEquals(
            LocalDate(2026, 5, 25) to LocalDate(2026, 6, 24),
            WalletViewModel.billingMonthBounds(LocalDate(2026, 5, 25), startDay = 25),
        )
        assertEquals(
            LocalDate(2026, 5, 25) to LocalDate(2026, 6, 24),
            WalletViewModel.billingMonthBounds(LocalDate(2026, 5, 30), startDay = 25),
        )
        assertEquals(
            LocalDate(2026, 12, 25) to LocalDate(2027, 1, 24),
            WalletViewModel.billingMonthBounds(LocalDate(2026, 12, 28), startDay = 25),
        )
        assertEquals(
            LocalDate(2026, 12, 25) to LocalDate(2027, 1, 24),
            WalletViewModel.billingMonthBounds(LocalDate(2027, 1, 10), startDay = 25),
        )
    }

    @Test
    fun categoryIcon_distinguishesUncategorizedFromOthers() {
        assertEquals(Icons.Rounded.QuestionMark, categoryIcon(null, ""))
        assertEquals(Icons.Rounded.QuestionMark, categoryIcon("", ""))
        assertEquals(Icons.Rounded.QuestionMark, categoryIcon("", "Uncategorized"))
        assertEquals(Icons.Rounded.QuestionMark, categoryIcon("", "Ohne Kategorie"))
        assertEquals(Icons.Rounded.Category, categoryIcon("", "Others"))
        assertNotEquals(categoryIcon("", "Uncategorized"), categoryIcon("", "Others"))
        assertNotEquals(categoryIcon("", "Ohne Kategorie"), categoryIcon("", "Others"))
    }

    @Test
    fun autoCategorizer_skipsSplitsTransfersConfirmedAndEnforcesTokenThreshold() {
        fun cat(id: Long, name: String) = de.girocrab.wallet.core.Category(
            id = id, parentId = null, name = name, editName = name, sfSymbol = "", colorHex = "#000000",
            sortOrder = 0, depth = 0u, path = name, ownTotalCents = 0L, totalCents = 0L,
            transactionCount = 0u, budgetCents = null,
            role = de.girocrab.wallet.core.CategoryRole.CONSUMPTION,
            effectiveRole = de.girocrab.wallet.core.CategoryRole.CONSUMPTION,
            inheritedRole = de.girocrab.wallet.core.CategoryRole.CONSUMPTION,
        )

        fun booking(
            id: Long,
            counterparty: String,
            categoryId: Long? = null,
            checked: Boolean = false,
            splitCount: UInt = 0u,
            iban: String = "",
        ) = de.girocrab.wallet.core.Booking(
            id = id,
            accountId = 1L,
            accountName = "Giro",
            bookingDate = "2026-04-01",
            valueDate = "2026-04-01",
            amountCents = -25_00L,
            currency = "EUR",
            counterparty = counterparty,
            counterpartyIban = iban,
            purpose = "",
            bookingText = "",
            categoryId = categoryId,
            categoryName = "",
            categoryPath = "",
            categoryColorHex = "",
            categorySymbol = "",
            categorySource = de.girocrab.wallet.core.CategorySource.NONE,
            ruleId = null,
            checked = checked,
            merchant = de.girocrab.wallet.core.MerchantInfo(
                key = "", name = "", domain = "", monogram = "", colorHex = "", sfSymbol = "",
                kind = de.girocrab.wallet.core.MerchantKind.SUPERMARKET, known = false, isin = "",
                wkn = "", assetClass = "", svgPath = "", iconSlug = "",
                domainCandidates = emptyList(), domainSource = "", isPerson = false,
            ),
            merchantName = "",
            merchantDomain = null,
            merchantSvgPath = null,
            merchantHexColor = "",
            paymentMethod = "",
            flow = de.girocrab.wallet.core.FlowKind.CONSUMPTION,
            cleanPurpose = "",
            accountKind = de.girocrab.wallet.core.AccountKind.CHECKING,
            documentCount = 0u,
            note = "",
            purposeCode = "",
            gvc = "",
            salaryFlag = null,
            isSalary = false,
            recurrenceKey = "",
            isPending = false,
            itemRefs = "",
            tags = emptyList(),
            splitCount = splitCount,
        )

        val categories = listOf(
            cat(1L, "Hobby"),
            cat(2L, "Gifts"),
            cat(3L, "Apps & games"),
        )

        // Token-only fallback test data (distinct normalized payees sharing first token):
        // - "Singlehit": 1 historical hit -> below >= 2 threshold
        // - "Splitvote": 3 historical hits (2 Hobby, 1 Gifts = 66.7%) -> below >= 70% threshold
        // - "Consensus": 4 historical hits (3 Hobby, 1 Gifts = 75.0%) -> meets >= 2 and >= 70%
        val history = listOf(
            booking(100L, "Singlehit Alpha", categoryId = 1L),
            booking(101L, "Splitvote One", categoryId = 1L),
            booking(102L, "Splitvote Two", categoryId = 1L),
            booking(103L, "Splitvote Three", categoryId = 2L),
            booking(104L, "Consensus One", categoryId = 1L),
            booking(105L, "Consensus Two", categoryId = 1L),
            booking(106L, "Consensus Three", categoryId = 1L),
            booking(107L, "Consensus Four", categoryId = 2L),
        )

        val targets = listOf(
            // Split booking must be skipped even though keyword would match Software
            booking(200L, "GITLAB INC.", splitCount = 2u),
            // Outgoing and incoming transfer counterparties must be skipped even if keyword matches
            booking(201L, "Transfer → GITLAB Savings"),
            booking(202L, "Transfer ← GITLAB Checking"),
            // Confirmed (checked = true) booking must be skipped
            booking(203L, "GITLAB INC.", checked = true),
            // Token-only fallback: only 1 hit -> must NOT match
            booking(204L, "Singlehit Beta"),
            // Token-only fallback: 2/3 (66.7% < 70%) -> must NOT match
            booking(205L, "Splitvote Four"),
            // Token-only fallback: 3/4 (75% >= 70%) -> MUST match Hobby (1L)
            booking(206L, "Consensus Five"),
        )

        val suggestions = AutoCategorizer.suggestCategories(targets, history, categories)
        assertFalse(suggestions.containsKey(200L), "Split bookings must be skipped")
        assertFalse(suggestions.containsKey(201L), "Outgoing transfers must be skipped")
        assertFalse(suggestions.containsKey(202L), "Incoming transfers must be skipped")
        assertFalse(suggestions.containsKey(203L), "Confirmed bookings must be skipped")
        assertFalse(suggestions.containsKey(204L), "Token fallback requires >= 2 hits")
        assertFalse(suggestions.containsKey(205L), "Token fallback requires >= 70% agreement")
        assertEquals(1L, suggestions[206L])
    }

    @Test
    fun historicalHoldingsValuation_handlesMultipleAccountsClosedAccountsAndLegacyPositions() {
        val activeAccId = 10L
        val closedAccId = 20L

        val trades = listOf(
            PortfolioTrade(
                id = "t-active", accountId = activeAccId, symbol = "EUNL.DE", isin = "IE00B4L5Y983",
                name = "MSCI World", isBuy = true, shares = 5.0, totalCents = 500_00L,
                dateIso = "2026-01-10", bookingId = 1L,
            ),
            PortfolioTrade(
                id = "t-closed", accountId = closedAccId, symbol = "VWCE.DE", isin = "IE00BK5BQT80",
                name = "FTSE All-World", isBuy = true, shares = 4.0, totalCents = 480_00L,
                dateIso = "2026-01-10", bookingId = 2L,
            ),
        )

        // Legacy position without any linked trades on activeAccId
        val legacyPosition = TrackedPosition(
            id = "legacy-1",
            accountId = activeAccId,
            symbol = "IS3N.DE",
            isin = "IE00BKM4GZ66",
            name = "MSCI EM IMI",
            shares = 10.0,
            avgBuyPriceCents = 30_00L,
            lastPriceCents = 34_00L,
            currency = "EUR",
            fxRateToEur = 1.0,
            purchaseDate = "2026-01-15",
            updatedUnix = 1_700_000_000L,
        )

        // Legacy position without daily price history (uses lastPriceEurCents fallback) on closedAccId
        val legacyClosedNoPriceHistory = TrackedPosition(
            id = "legacy-2",
            accountId = closedAccId,
            symbol = "LEGACY.DE",
            name = "Legacy Fund",
            shares = 2.0,
            avgBuyPriceCents = 50_00L,
            lastPriceCents = 55_00L,
            currency = "EUR",
            fxRateToEur = 1.0,
            purchaseDate = "2026-01-05",
            updatedUnix = 1_700_000_000L,
        )

        val dailyPrices = mapOf(
            "EUNL.DE" to mapOf("2026-01-10" to 100_00L, "2026-01-20" to 110_00L),
            "VWCE.DE" to mapOf("2026-01-10" to 120_00L, "2026-01-20" to 125_00L),
            "IS3N.DE" to mapOf("2026-01-15" to 32_00L, "2026-01-20" to 35_00L),
        )

        val dates = listOf("2026-01-10", "2026-01-15", "2026-01-20")

        // 1. Both active and closed ETF accounts included in activeAccountIds
        val withClosed = PortfolioTracker.computeHistoricalHoldingsValueByDate(
            dates = dates,
            activeAccountIds = setOf(activeAccId, closedAccId),
            positions = listOf(legacyPosition, legacyClosedNoPriceHistory),
            trades = trades,
            dailyPricesEurBySymbol = dailyPrices,
        )
        // 2026-01-10: EUNL (5*100=500) + VWCE (4*120=480) + LEGACY (2*55=110) = 1090 EUR (IS3N not bought yet)
        assertEquals(1090_00L, withClosed["2026-01-10"])
        // 2026-01-15: EUNL (5*100=500) + VWCE (4*120=480) + LEGACY (2*55=110) + IS3N (10*32=320) = 1410 EUR
        assertEquals(1410_00L, withClosed["2026-01-15"])
        // 2026-01-20: EUNL (5*110=550) + VWCE (4*125=500) + LEGACY (2*55=110) + IS3N (10*35=350) = 1510 EUR
        assertEquals(1510_00L, withClosed["2026-01-20"])

        // 2. Closed ETF account excluded from activeAccountIds
        val activeOnly = PortfolioTracker.computeHistoricalHoldingsValueByDate(
            dates = dates,
            activeAccountIds = setOf(activeAccId),
            positions = listOf(legacyPosition, legacyClosedNoPriceHistory),
            trades = trades,
            dailyPricesEurBySymbol = dailyPrices,
        )
        // 2026-01-10: EUNL (5*100=500) only
        assertEquals(500_00L, activeOnly["2026-01-10"])
        // 2026-01-15: EUNL (5*100=500) + IS3N (10*32=320) = 820 EUR
        assertEquals(820_00L, activeOnly["2026-01-15"])
        // 2026-01-20: EUNL (5*110=550) + IS3N (10*35=350) = 900 EUR
        assertEquals(900_00L, activeOnly["2026-01-20"])
    }

    @Test
    fun budgetBakersApiImporter_parseAccountsJson_handlesActiveArchivedExcludedAndBalances() {
        val json = """
            {
              "accounts": [
                {
                  "id": "acc-1",
                  "name": "Main Checking",
                  "currency": "EUR",
                  "color": "#00B87C",
                  "accountType": "CurrentAccount",
                  "initialBalance": { "value": 1250.50, "currencyCode": "EUR" },
                  "archived": false,
                  "excludeFromStats": false
                },
                {
                  "id": "acc-2",
                  "name": "Old Savings",
                  "currency": { "code": "USD" },
                  "color": "1E88E5",
                  "type": "SavingAccount",
                  "initAmount": 500,
                  "isArchived": true,
                  "excludeFromStats": true
                }
              ]
            }
        """.trimIndent()

        val accounts = BudgetBakersApiImporter.parseAccountsJson(json)
        assertEquals(2, accounts.size)

        val first = accounts[0]
        assertEquals("acc-1", first.id)
        assertEquals("Main Checking", first.name)
        assertEquals("EUR", first.currency)
        assertEquals("#00B87C", first.colorHex)
        assertEquals("CurrentAccount", first.accountType)
        assertEquals(1250_50L, first.initialBalanceCents)
        assertFalse(first.archived)
        assertFalse(first.excludeFromStats)

        val second = accounts[1]
        assertEquals("acc-2", second.id)
        assertEquals("Old Savings", second.name)
        assertEquals("USD", second.currency)
        assertEquals("#1E88E5", second.colorHex)
        assertEquals("SavingAccount", second.accountType)
        assertEquals(500_00L, second.initialBalanceCents)
        assertTrue(second.archived)
        assertTrue(second.excludeFromStats)
    }

    @Test
    fun budgetBakersApiImporter_parseRecordsJson_handlesExpenseIncomeTransferLabelsAndPayee() {
        val json = """
            {
              "records": [
                {
                  "id": "rec-1",
                  "accountId": "acc-1",
                  "amount": { "value": -12.50, "currencyCode": "EUR" },
                  "recordDate": "2026-05-01T10:15:00.000Z",
                  "category": { "name": "Software, apps, games" },
                  "note": "Line 1\nLine 2",
                  "counterParty": "GITLAB INC.",
                  "recordType": "expense",
                  "paymentType": "DEBIT_CARD",
                  "transfer": false,
                  "labels": [ { "name": "Work" }, { "name": "SaaS" } ]
                },
                {
                  "id": "rec-2",
                  "accountId": "acc-1",
                  "amount": { "value": 3200.00, "currencyCode": "EUR" },
                  "recordDate": "2026-05-02T08:00:00.000Z",
                  "category": { "name": "Wage, invoices" },
                  "note": "May salary",
                  "payee": "ACME GmbH",
                  "recordType": "income",
                  "paymentType": "TRANSFER",
                  "transfer": false,
                  "labels": ["Salary"]
                },
                {
                  "id": "rec-3",
                  "accountId": "acc-1",
                  "amount": { "value": -200.00, "currencyCode": "EUR" },
                  "recordDate": "2026-05-03T12:00:00.000Z",
                  "category": { "name": "Transfer, withdraw" },
                  "note": "Monthly save",
                  "counterparty": "Savings",
                  "recordType": "transfer",
                  "paymentType": "TRANSFER",
                  "transfer": true,
                  "labels": []
                }
              ]
            }
        """.trimIndent()

        val records = BudgetBakersApiImporter.parseRecordsJson(json)
        assertEquals(3, records.size)

        assertEquals(-12_50L, records[0].amountCents)
        assertEquals("EUR", records[0].currency)
        assertEquals("Software, apps, games", records[0].categoryName)
        assertEquals("Line 1\nLine 2", records[0].note)
        assertEquals("GITLAB INC.", records[0].counterparty)
        assertEquals("expense", records[0].recordType)
        assertFalse(records[0].isTransfer)
        assertEquals(listOf("Work", "SaaS"), records[0].labels)

        assertEquals(3200_00L, records[1].amountCents)
        assertEquals("Wage, invoices", records[1].categoryName)
        assertEquals("ACME GmbH", records[1].counterparty)
        assertEquals("income", records[1].recordType)
        assertEquals(listOf("Salary"), records[1].labels)

        assertEquals(-200_00L, records[2].amountCents)
        assertTrue(records[2].isTransfer)
        assertEquals("transfer", records[2].recordType)
    }

    @Test
    fun budgetBakersApiImporter_recordsToWalletCsv_roundTripsThroughWalletPreprocessor() {
        val json = """
            [
              {
                "id": "r1",
                "accountId": "a1",
                "amount": { "value": -14.99, "currencyCode": "EUR" },
                "recordDate": "2026-05-01T10:00:00.000Z",
                "category": { "name": "Software, apps, games" },
                "note": "First line\nSecond; \"quoted\" line",
                "counterParty": "GitLab",
                "recordType": "expense",
                "paymentType": "Debit card",
                "transfer": false,
                "labels": ["Dev", "Tools"]
              },
              {
                "id": "r2",
                "accountId": "a1",
                "amount": { "value": 50.00, "currencyCode": "EUR" },
                "recordDate": "2026-05-02T11:00:00.000Z",
                "category": { "name": "Transfer, withdraw" },
                "note": "Top up",
                "counterParty": "Cash",
                "recordType": "transfer",
                "paymentType": "Transfer",
                "transfer": true,
                "labels": []
              }
            ]
        """.trimIndent()

        val parsed = BudgetBakersApiImporter.parseRecordsJson(json)
        val csvBytes = BudgetBakersApiImporter.recordsToWalletCsv("Main Checking", parsed)
        val preprocessed = CsvImport.preprocessWalletCsvIfApplicable(csvBytes, "Main_Checking.csv")
        val outText = preprocessed.decodeToString()
        val rows = CsvImport.splitCsvRecords(outText)

        assertEquals(3, rows.size)
        assertTrue(
            rows[1].contains("Free time › Apps & games"),
            "Expected nested category path in row 1, got: ${rows[1]}",
        )
        assertTrue(
            rows[1].contains("\"First line\nSecond; \"\"quoted\"\" line\""),
            "Expected multiline & escaped quote note preserved in row 1, got: ${rows[1]}",
        )
        assertTrue(rows[1].contains("Dev, Tools"), "Expected labels in row 1, got: ${rows[1]}")
        assertTrue(rows[1].contains(";Expense;"), "Expected Expense type in row 1, got: ${rows[1]}")
        assertTrue(rows[2].contains(";Transfer;"), "Expected neutral Transfer category in row 2, got: ${rows[2]}")
        assertTrue(rows[2].contains(";true;"), "Expected transfer=true in row 2, got: ${rows[2]}")
    }

    @Test
    fun budgetBakersApiImporter_parseLabelsJson_handlesColorAndArchived() {
        val json = """
            {
              "labels": [
                { "id": "lbl-1", "name": "Work", "color": "#00B87C", "archived": false },
                { "id": "lbl-2", "name": "Old Trip", "colorHex": "1E88E5", "isArchived": true }
              ]
            }
        """.trimIndent()

        val labels = BudgetBakersApiImporter.parseLabelsJson(json)
        assertEquals(2, labels.size)
        assertEquals("lbl-1", labels[0].id)
        assertEquals("Work", labels[0].name)
        assertEquals("#00B87C", labels[0].colorHex)
        assertFalse(labels[0].archived)

        assertEquals("lbl-2", labels[1].id)
        assertEquals("Old Trip", labels[1].name)
        assertEquals("#1E88E5", labels[1].colorHex)
        assertTrue(labels[1].archived)
    }

    @Test
    fun budgetBakersApiImporter_parseCategoriesJson_handlesHierarchyAndCustomFlag() {
        val json = """
            {
              "data": [
                { "id": "cat-parent", "name": "Food & Drinks", "color": "#F44336", "custom": false },
                { "id": "cat-child", "name": "Specialty Coffee", "parent": { "id": "cat-parent" }, "colorHex": "FFA726", "isCustom": true }
              ]
            }
        """.trimIndent()

        val categories = BudgetBakersApiImporter.parseCategoriesJson(json)
        assertEquals(2, categories.size)
        assertEquals("cat-parent", categories[0].id)
        assertEquals(null, categories[0].parentId)
        assertFalse(categories[0].isCustom)

        assertEquals("cat-child", categories[1].id)
        assertEquals("Specialty Coffee", categories[1].name)
        assertEquals("cat-parent", categories[1].parentId)
        assertEquals("#FFA726", categories[1].colorHex)
        assertTrue(categories[1].isCustom)
    }

    @Test
    fun budgetBakersApiImporter_parseBudgetsJson_normalizesPeriodsMoneyAndNestedIds() {
        val json = """
            {
              "budgets": [
                {
                  "id": "b-1",
                  "name": "Groceries",
                  "period": "month",
                  "amount": { "value": 450.00, "currencyCode": "EUR" },
                  "categoryIds": ["cat-1", "cat-2"],
                  "accountIds": ["acc-1"],
                  "labelIds": ["lbl-1"]
                },
                {
                  "id": "b-2",
                  "name": "Weekly Coffee",
                  "interval": "weekly",
                  "limit": 35.50,
                  "currency": "EUR",
                  "categories": [{ "id": "cat-3" }],
                  "accounts": [{ "id": "acc-1" }, { "id": "acc-2" }],
                  "labels": [{ "id": "lbl-2" }]
                },
                {
                  "id": "b-3",
                  "name": "Annual Travel",
                  "recurrence": "yearly",
                  "budgetAmount": { "value": 2400, "currency": "USD" },
                  "categories": [],
                  "accounts": [],
                  "labels": []
                }
              ]
            }
        """.trimIndent()

        val budgets = BudgetBakersApiImporter.parseBudgetsJson(json)
        assertEquals(3, budgets.size)

        assertEquals("b-1", budgets[0].id)
        assertEquals("MONTHLY", budgets[0].period)
        assertEquals(450_00L, budgets[0].amountCents)
        assertEquals("EUR", budgets[0].currency)
        assertEquals(listOf("cat-1", "cat-2"), budgets[0].categoryIds)
        assertEquals(listOf("acc-1"), budgets[0].accountIds)
        assertEquals(listOf("lbl-1"), budgets[0].labelIds)

        assertEquals("b-2", budgets[1].id)
        assertEquals("WEEKLY", budgets[1].period)
        assertEquals(35_50L, budgets[1].amountCents)
        assertEquals("EUR", budgets[1].currency)
        assertEquals(listOf("cat-3"), budgets[1].categoryIds)
        assertEquals(listOf("acc-1", "acc-2"), budgets[1].accountIds)
        assertEquals(listOf("lbl-2"), budgets[1].labelIds)

        assertEquals("b-3", budgets[2].id)
        assertEquals("YEARLY", budgets[2].period)
        assertEquals(2400_00L, budgets[2].amountCents)
        assertEquals("USD", budgets[2].currency)
    }

    @Test
    fun budgetBakersApiImporter_mapAccountKind_neverReturnsDisallowedOfflineKinds() {
        val types = listOf("General", "Cash", "Saving", "Savings", "CreditCard", "Investment", "Brokerage", "Stocks", "Loan", "Mortgage", "Insurance")
        for (t in types) {
            val kind = BudgetBakersApiImporter.mapAccountKind(t)
            assertFalse(kind == de.girocrab.wallet.core.AccountKind.BROKERAGE, "Offline account creation rejects BROKERAGE for $t")
            assertFalse(kind == de.girocrab.wallet.core.AccountKind.LOAN, "Offline account creation rejects LOAN for $t")
        }
        assertEquals(de.girocrab.wallet.core.AccountKind.TIME_DEPOSIT, BudgetBakersApiImporter.mapAccountKind("Investment"))
        assertEquals(de.girocrab.wallet.core.AccountKind.CHECKING, BudgetBakersApiImporter.mapAccountKind("Loan"))
    }

    @Test
    fun splitWalletCsvByAccount_splitsMultiAccountExportAndPreservesMultilineNotes() {
        val multiCsv = """
            account;category;currency;amount;ref_currency_amount;type;payment_type;note;date;transfer;payee;labels
            N26;Groceries;EUR;-12.50;-12.50;Expense;Debit card;"Line 1
            Line 2";2026-05-01T10:00:00.000Z;false;REWE;Food
            ING Giro;Insurances;EUR;-62.10;-62.10;Expense;Transfer;Baloise;2026-05-02T10:00:00.000Z;false;Baloise;
            N26;Others;EUR;50.00;50.00;Income;Transfer;Refund;2026-05-03T10:00:00.000Z;false;Friend;
        """.trimIndent()

        val split = CsvImport.splitWalletCsvByAccount(multiCsv.encodeToByteArray(), "wallet_all.csv")
        assertTrue(split != null && split.size == 2, "Expected multi-account map")
        val n26Rows = CsvImport.splitCsvRecords(split!!["N26"]!!.decodeToString())
        val ingRows = CsvImport.splitCsvRecords(split["ING Giro"]!!.decodeToString())
        assertEquals(3, n26Rows.size) // header + 2 N26 rows
        assertTrue(n26Rows[1].contains("Line 1\nLine 2"))
        assertEquals(2, ingRows.size) // header + 1 ING row

        // Single-account CSV returns null
        val single = CsvImport.splitWalletCsvByAccount(split["ING Giro"]!!, "single.csv")
        assertEquals(null, single)
    }

    @Test
    fun budgetBakersApiImporter_extractNextOffset_andUnsignedExpenseSignHandling() {
        assertEquals(30, BudgetBakersApiImporter.extractNextOffset("""{"records":[],"nextOffset":30}"""))
        assertEquals(null, BudgetBakersApiImporter.extractNextOffset("""{"records":[],"nextOffset":null}"""))
        assertEquals(null, BudgetBakersApiImporter.extractNextOffset("""{"records":[]}"""))

        // Positive amount with recordType="expense" MUST still emit Expense in Wallet CSV
        val unsignedExpense = BudgetBakersApiImporter.parseRecordsJson(
            """[{"id":"u1","accountId":"a1","amount":{"value":19.95,"currencyCode":"EUR"},"recordDate":"2026-05-01T10:00:00Z","category":{"name":"Groceries"},"recordType":"expense","transfer":false}]""",
        )
        val csv = BudgetBakersApiImporter.recordsToWalletCsv("Giro", unsignedExpense).decodeToString()
        assertTrue(csv.contains(";19.95;19.95;Expense;"), "Expected Expense row for unsigned expense, got: $csv")

        // Real BudgetBakers /v1/api/accounts shape with `balance` and `isInvestmentAccount`
        val realAccJson = """
            {"accounts":[{"id":"a-inv","name":"ING Direkt Depot","currencyCode":"EUR","accountType":"General","isInvestmentAccount":true,"archived":false,"excludeFromStats":false,"balance":{"value":31911.28,"currencyCode":"EUR"}}]}
        """.trimIndent()
        val parsedAcc = BudgetBakersApiImporter.parseAccountsJson(realAccJson).single()
        assertEquals(31911_28L, parsedAcc.currentBalanceCents)
        assertTrue(parsedAcc.isInvestmentAccount)
    }

    @Test
    fun bankDiscoveryResolver_mergesFintsAndPsd2WithFintsPreference() {
        val fintsPresets = listOf(
            de.girocrab.wallet.core.FinTsPreset(
                id = "ing",
                name = "ING-DiBa",
                blz = "50010517",
                url = "https://fints.ing.de/fints/",
                note = "",
            ),
            de.girocrab.wallet.core.FinTsPreset(
                id = "dkb",
                name = "DKB (Deutsche Kreditbank)",
                blz = "12030000",
                url = "https://fints.dkb.de/fints",
                note = "",
            ),
        )
        val psd2Banks = listOf(
            de.girocrab.wallet.core.Psd2Bank(
                name = "ING",
                country = "DE",
                aspsp = "ING",
                connector = null,
                live = true,
                tested = "",
            ),
            de.girocrab.wallet.core.Psd2Bank(
                name = "Commerzbank",
                country = "DE",
                aspsp = "Commerzbank",
                connector = null,
                live = true,
                tested = "",
            ),
        )

        // 1. Bank present in both FinTS and PSD2 -> merged into 1 entry with FinTS preferred & alsoSupportsPsd2 = true
        val ingResults = BankDiscoveryResolver.mergeAndSearchBanks(
            query = "ING",
            fintsPresets = fintsPresets,
            psd2Banks = psd2Banks,
            country = "DE",
        )
        assertEquals(1, ingResults.size)
        val ing = ingResults.single()
        assertEquals("ING-DiBa", ing.displayName)
        assertEquals(PreferredSyncProtocol.FINTS, ing.preferredProtocol)
        assertTrue(ing.alsoSupportsPsd2)
        assertEquals("50010517", ing.fintsBankCode)
        assertEquals("https://fints.ing.de/fints/", ing.fintsUrl)
        assertEquals("ING", ing.psd2AspspName)
        assertEquals("DE", ing.psd2Country)
    }

    @Test
    fun bankCodeInput_takesBankCodeOrGermanIban() {
        val input = BankDiscoveryResolver::bankCodeInput
        assertEquals("20041155", input("200 411 55"))
        assertEquals("20041155", input("2004115599"))
        assertEquals("20041155", input("DE10 2004 1155 0123 4567 89"))
        assertEquals("20041155", input("de10200411550123456789"))
        // an IBAN typed by hand stays until its bank code is complete
        assertEquals("D", input("D"))
        assertEquals("DE102004115", input("DE10 2004 115"))
        assertTrue(BankDiscoveryResolver.isCompleteBankCode("20041155"))
        for (code in listOf("", "2004115", "DE102004")) {
            assertTrue(!BankDiscoveryResolver.isCompleteBankCode(code), code)
        }
    }

    @Test
    fun bankDiscoveryResolver_curatedNeobanksBlzSearchAndEmptyQueryOrder() {
        val fintsPresets = listOf(
            de.girocrab.wallet.core.FinTsPreset(
                id = "ing",
                name = "ING",
                blz = "50010517",
                url = "https://fints.ing.de/fints/",
                note = "",
            ),
            de.girocrab.wallet.core.FinTsPreset(
                id = "dkb",
                name = "DKB",
                blz = "12030000",
                url = "https://fints.dkb.de/fints",
                note = "",
            ),
        )

        // 2. PSD2-only neobanks (N26, Revolut) immediately searchable even with empty live psd2Banks
        val n26Results = BankDiscoveryResolver.mergeAndSearchBanks(
            query = "N26",
            fintsPresets = fintsPresets,
            psd2Banks = emptyList(),
            country = "DE",
        )
        assertTrue(n26Results.isNotEmpty())
        assertEquals("N26", n26Results.first().displayName)
        assertEquals(PreferredSyncProtocol.PSD2, n26Results.first().preferredProtocol)
        assertEquals("N26", n26Results.first().psd2AspspName)

        val revolutResults = BankDiscoveryResolver.mergeAndSearchBanks(
            query = "Revolut",
            fintsPresets = fintsPresets,
            psd2Banks = emptyList(),
            country = "DE",
        )
        assertTrue(revolutResults.isNotEmpty())
        assertEquals("Revolut", revolutResults.first().displayName)
        assertEquals(PreferredSyncProtocol.PSD2, revolutResults.first().preferredProtocol)

        // 3. BLZ search finds matching FinTS bank
        val blzResults = BankDiscoveryResolver.mergeAndSearchBanks(
            query = "50010517",
            fintsPresets = fintsPresets,
            psd2Banks = emptyList(),
            country = "DE",
        )
        assertEquals(1, blzResults.size)
        assertEquals("ING", blzResults.single().displayName)
        assertEquals(PreferredSyncProtocol.FINTS, blzResults.single().preferredProtocol)
        assertEquals("50010517", blzResults.single().fintsBankCode)

        // 4. Empty query returns top banks with FinTS entries prioritized before PSD2
        val allResults = BankDiscoveryResolver.mergeAndSearchBanks(
            query = "",
            fintsPresets = fintsPresets,
            psd2Banks = emptyList(),
            country = "DE",
        )
        assertTrue(allResults.size >= fintsPresets.size + 8, "Expected FinTS presets + curated neobanks")
        assertEquals(PreferredSyncProtocol.FINTS, allResults[0].preferredProtocol)
        assertEquals(PreferredSyncProtocol.FINTS, allResults[1].preferredProtocol)
        assertEquals(PreferredSyncProtocol.PSD2, allResults[2].preferredProtocol)
    }

    @Test
    fun budgetAnalytics_forecastMath_splitsNeutralExclusionAndDeltaPcts() {
        fun cat(
            id: Long,
            name: String,
            parentId: Long? = null,
            role: de.girocrab.wallet.core.CategoryRole = de.girocrab.wallet.core.CategoryRole.CONSUMPTION,
        ) = de.girocrab.wallet.core.Category(
            id = id, parentId = parentId, name = name, editName = name, sfSymbol = "", colorHex = "#00B87C",
            sortOrder = 0, depth = 0u, path = name, ownTotalCents = 0L, totalCents = 0L,
            transactionCount = 0u, budgetCents = null, role = role, effectiveRole = role, inheritedRole = role,
        )

        fun booking(
            id: Long,
            dateIso: String,
            amountCents: Long,
            categoryId: Long?,
            accountId: Long = 1L,
            counterparty: String = "Shop",
            tags: List<de.girocrab.wallet.core.BookingTag> = emptyList(),
            splitCount: UInt = 0u,
        ) = de.girocrab.wallet.core.Booking(
            id = id,
            accountId = accountId,
            accountName = "Giro",
            bookingDate = dateIso,
            valueDate = dateIso,
            amountCents = amountCents,
            currency = "EUR",
            counterparty = counterparty,
            counterpartyIban = "",
            purpose = "",
            bookingText = "",
            categoryId = categoryId,
            categoryName = "",
            categoryPath = "",
            categoryColorHex = "",
            categorySymbol = "",
            categorySource = de.girocrab.wallet.core.CategorySource.MANUAL,
            ruleId = null,
            checked = false,
            merchant = de.girocrab.wallet.core.MerchantInfo(
                key = "", name = "", domain = "", monogram = "", colorHex = "", sfSymbol = "",
                kind = de.girocrab.wallet.core.MerchantKind.SUPERMARKET, known = false, isin = "",
                wkn = "", assetClass = "", svgPath = "", iconSlug = "",
                domainCandidates = emptyList(), domainSource = "", isPerson = false,
            ),
            merchantName = counterparty,
            merchantDomain = null,
            merchantSvgPath = null,
            merchantHexColor = "",
            paymentMethod = "",
            flow = if (amountCents > 0L) de.girocrab.wallet.core.FlowKind.INCOME else de.girocrab.wallet.core.FlowKind.CONSUMPTION,
            cleanPurpose = "",
            accountKind = de.girocrab.wallet.core.AccountKind.CHECKING,
            documentCount = 0u,
            note = "",
            purposeCode = "",
            gvc = "",
            salaryFlag = null,
            isSalary = false,
            recurrenceKey = "",
            isPending = false,
            itemRefs = "",
            tags = tags,
            splitCount = splitCount,
        )

        val categories = listOf(
            cat(1L, "Food"),
            cat(2L, "Groceries", parentId = 1L),
            cat(3L, "Transfer", role = de.girocrab.wallet.core.CategoryRole.NEUTRAL),
            cat(4L, "Other"),
        )
        val tagWork = de.girocrab.wallet.core.BookingTag(
            id = 10L, name = "Essential", colorHex = "#1E88E5",
        )
        // Monthly budget starting day 1: April 2026 has 30 days.
        // today = 2026-04-10 -> daysElapsed = 10, remainingDays = 20.
        val today = LocalDate(2026, 4, 10)
        val budget = WalletBudgetStatus(
            id = "b-food",
            name = "Food Budget",
            period = BudgetPeriod.MONTHLY,
            amountCents = 600_00L, // 600 EUR
            currency = "EUR",
            categoryIds = setOf(1L, 2L),
        )

        val bookings = listOf(
            // Current period matching: 150 EUR + 50 EUR (split part) = 200 EUR
            booking(1L, "2026-04-02", -150_00L, categoryId = 2L, tags = listOf(tagWork)).copy(counterparty = "Meal Box"),
            booking(2L, "2026-04-05", -80_00L, categoryId = null, splitCount = 2u),
            // Positive income -> ignored
            booking(3L, "2026-04-06", 500_00L, categoryId = 2L),
            // Neutral transfer -> ignored
            booking(4L, "2026-04-07", -100_00L, categoryId = 3L),
            // Unrelated category -> ignored
            booking(5L, "2026-04-08", -90_00L, categoryId = 4L),
            // Previous period to-date (March 1..10): 100 EUR -> vsPastPeriodPct = +100%
            booking(6L, "2026-03-04", -100_00L, categoryId = 2L),
        )
        val splits = mapOf(
            2L to listOf(
                de.girocrab.wallet.core.TransactionSplit(
                    id = 1L, uuid = "sp-1", transactionId = 2L, categoryId = 2L, amountCents = -50_00L, note = "Groceries part",
                ),
                de.girocrab.wallet.core.TransactionSplit(
                    id = 2L, uuid = "sp-2", transactionId = 2L, categoryId = 4L, amountCents = -30_00L, note = "Other part",
                ),
            ),
        )
        val planned = listOf(
            // Upcoming in remaining days (Apr 15) -> 120 EUR
            de.girocrab.wallet.core.PlannedPayment(
                id = "p1", kind = de.girocrab.wallet.core.PlannedKind.STANDING_ORDER,
                accountId = 1L, accountName = "Giro", date = "2026-04-15",
                counterparty = "Meal Box", counterpartyIban = "", amountCents = -120_00L,
                purpose = "", rhythmUnit = "M", rhythmInterval = 1u,
            ),
            // Never paid from this budget before (rent, for example) -> ignored
            de.girocrab.wallet.core.PlannedPayment(
                id = "p3", kind = de.girocrab.wallet.core.PlannedKind.STANDING_ORDER,
                accountId = 1L, accountName = "Giro", date = "2026-04-16",
                counterparty = "Landlord", counterpartyIban = "", amountCents = -850_00L,
                purpose = "", rhythmUnit = "M", rhythmInterval = 1u,
            ),
            // Past/today planned payment -> ignored
            de.girocrab.wallet.core.PlannedPayment(
                id = "p2", kind = de.girocrab.wallet.core.PlannedKind.STANDING_ORDER,
                accountId = 1L, accountName = "Giro", date = "2026-04-10",
                counterparty = "Today", counterpartyIban = "", amountCents = -50_00L,
                purpose = "", rhythmUnit = "M", rhythmInterval = 1u,
            ),
        )

        val snap = BudgetAnalytics.computeBudgetAnalysis(
            budget = budget,
            bookings = bookings,
            splitsByBookingId = splits,
            categories = categories,
            plannedPayments = planned,
            today = today,
            monthStartDay = 1,
            periodOffset = 0,
        )

        assertEquals("2026-04-01", snap.periodStartIso)
        assertEquals("2026-04-30", snap.periodEndIso)
        assertEquals(10, snap.daysElapsed)
        assertEquals(30, snap.totalDays)
        assertEquals(200_00L, snap.spentCents)
        assertEquals(400_00L, snap.remainingCents)
        // avgDaily = 20000 / 10 = 2000 (20 EUR/day)
        assertEquals(20_00L, snap.avgDailyCents)
        assertEquals(120_00L, snap.plannedCents)
        // otherEstimate = max(0, 20 EUR * 20 remaining days - 120 EUR) = 280 EUR
        assertEquals(280_00L, snap.otherEstimateCents)
        // forecastedTotal = 200 + 120 + 280 = 600 EUR
        assertEquals(600_00L, snap.forecastedTotalCents)
        assertEquals(BudgetTrackStatus.ON_TRACK, snap.trackStatus)
        assertEquals(100, snap.vsPastPeriodPct)
        assertEquals(0, snap.vsBudgetPct)
        assertEquals(2, snap.matchingBookings.size)
        assertEquals(1, snap.categorySlices.size)
        assertEquals(2, snap.labelSlices.size) // "Essential" + "No label"
    }

    @Test
    fun budgetAnalytics_classifyTrackStatus_coversOnTrackTrendingOverAndOverBudget() {
        assertEquals(
            BudgetTrackStatus.ON_TRACK,
            BudgetAnalytics.classifyTrackStatus(spentCents = 250_00L, forecastedTotalCents = 500_00L, budgetCents = 600_00L),
        )
        assertEquals(
            BudgetTrackStatus.TRENDING_OVER,
            BudgetAnalytics.classifyTrackStatus(spentCents = 400_00L, forecastedTotalCents = 750_00L, budgetCents = 600_00L),
        )
        assertEquals(
            BudgetTrackStatus.OVER_BUDGET,
            BudgetAnalytics.classifyTrackStatus(spentCents = 650_00L, forecastedTotalCents = 800_00L, budgetCents = 600_00L),
        )
    }

    @Test
    fun budgetAnalytics_trendBarsAndCumulativePoints_buildFivePeriodsAndForecastTail() {
        fun booking(id: Long, dateIso: String, amountCents: Long) = de.girocrab.wallet.core.Booking(
            id = id, accountId = 1L, accountName = "Giro", bookingDate = dateIso, valueDate = dateIso,
            amountCents = amountCents, currency = "EUR", counterparty = "Merchant", counterpartyIban = "",
            purpose = "", bookingText = "", categoryId = null, categoryName = "General", categoryPath = "General",
            categoryColorHex = "#00B87C", categorySymbol = "", categorySource = de.girocrab.wallet.core.CategorySource.MANUAL,
            ruleId = null, checked = false,
            merchant = de.girocrab.wallet.core.MerchantInfo(
                key = "", name = "", domain = "", monogram = "", colorHex = "", sfSymbol = "",
                kind = de.girocrab.wallet.core.MerchantKind.SUPERMARKET, known = false, isin = "",
                wkn = "", assetClass = "", svgPath = "", iconSlug = "",
                domainCandidates = emptyList(), domainSource = "", isPerson = false,
            ),
            merchantName = "Merchant", merchantDomain = null, merchantSvgPath = null, merchantHexColor = "",
            paymentMethod = "", flow = de.girocrab.wallet.core.FlowKind.CONSUMPTION, cleanPurpose = "",
            accountKind = de.girocrab.wallet.core.AccountKind.CHECKING, documentCount = 0u, note = "",
            purposeCode = "", gvc = "", salaryFlag = null, isSalary = false, recurrenceKey = "",
            isPending = false, itemRefs = "", tags = emptyList(), splitCount = 0u,
        )

        val today = LocalDate(2026, 5, 10) // May 1..31 (31 days), 10 elapsed, 21 remaining
        val budget = WalletBudgetStatus(
            id = "b-all",
            name = "Monthly Living",
            period = BudgetPeriod.MONTHLY,
            amountCents = 500_00L,
            currency = "EUR",
        )
        val bookings = listOf(
            booking(1L, "2026-01-15", -400_00L), // Jan: ON_TRACK
            booking(2L, "2026-02-15", -550_00L), // Feb: OVER_BUDGET
            booking(3L, "2026-03-15", -300_00L), // Mar: ON_TRACK
            booking(4L, "2026-04-15", -600_00L), // Apr: OVER_BUDGET
            booking(5L, "2026-05-03", -100_00L), // May: 200 EUR in 10 days -> avg 20/day -> forecast 620 EUR -> TRENDING_OVER
            booking(6L, "2026-05-08", -100_00L),
        )

        val snap = BudgetAnalytics.computeBudgetAnalysis(
            budget = budget,
            bookings = bookings,
            today = today,
            monthStartDay = 1,
            periodOffset = 0,
        )

        // 5 trend bars: Jan, Feb, Mar, Apr, May
        assertEquals(5, snap.trendBars.size)
        assertEquals(listOf("Jan", "Feb", "Mar", "Apr", "May"), snap.trendBars.map { it.label })
        assertEquals(BudgetTrackStatus.ON_TRACK, snap.trendBars[0].status)
        assertEquals(BudgetTrackStatus.OVER_BUDGET, snap.trendBars[1].status)
        assertEquals(BudgetTrackStatus.ON_TRACK, snap.trendBars[2].status)
        assertEquals(BudgetTrackStatus.OVER_BUDGET, snap.trendBars[3].status)
        assertEquals(BudgetTrackStatus.TRENDING_OVER, snap.trendBars[4].status)

        // Cumulative points: 31 days total (10 actual + 21 forecast tail)
        assertEquals(31, snap.cumulativePoints.size)
        assertEquals(10, snap.cumulativePoints.count { !it.isForecast })
        assertEquals(21, snap.cumulativePoints.count { it.isForecast })
        assertEquals("2026-05-01", snap.cumulativePoints.first().dateIso)
        assertEquals(0L, snap.cumulativePoints.first().spentCents)
        assertEquals(200_00L, snap.cumulativePoints[9].spentCents) // May 10 actual
        assertEquals("2026-05-31", snap.cumulativePoints.last().dateIso)
        assertEquals(snap.forecastedTotalCents, snap.cumulativePoints.last().spentCents)
    }

    @Test
    fun budgetAnalytics_excludesUncheckedSubcategoryWhenParentIsSelected() {
        fun cat(id: Long, name: String, parentId: Long? = null) = de.girocrab.wallet.core.Category(
            id = id, parentId = parentId, name = name, editName = name, sfSymbol = "", colorHex = "#00B87C",
            sortOrder = 0, depth = if (parentId == null) 0u else 1u, path = name, ownTotalCents = 0L, totalCents = 0L,
            transactionCount = 0u, budgetCents = null,
            role = de.girocrab.wallet.core.CategoryRole.CONSUMPTION,
            effectiveRole = de.girocrab.wallet.core.CategoryRole.CONSUMPTION,
            inheritedRole = de.girocrab.wallet.core.CategoryRole.CONSUMPTION,
        )

        fun booking(id: Long, dateIso: String, amountCents: Long, categoryId: Long) = de.girocrab.wallet.core.Booking(
            id = id, accountId = 1L, accountName = "Giro", bookingDate = dateIso, valueDate = dateIso,
            amountCents = amountCents, currency = "EUR", counterparty = "Payee$id", counterpartyIban = "",
            purpose = "", bookingText = "", categoryId = categoryId, categoryName = "", categoryPath = "",
            categoryColorHex = "", categorySymbol = "", categorySource = de.girocrab.wallet.core.CategorySource.MANUAL,
            ruleId = null, checked = false,
            merchant = de.girocrab.wallet.core.MerchantInfo(
                key = "", name = "", domain = "", monogram = "", colorHex = "", sfSymbol = "",
                kind = de.girocrab.wallet.core.MerchantKind.SUPERMARKET, known = false, isin = "",
                wkn = "", assetClass = "", svgPath = "", iconSlug = "",
                domainCandidates = emptyList(), domainSource = "", isPerson = false,
            ),
            merchantName = "Payee$id", merchantDomain = null, merchantSvgPath = null, merchantHexColor = "",
            paymentMethod = "", flow = de.girocrab.wallet.core.FlowKind.CONSUMPTION, cleanPurpose = "",
            accountKind = de.girocrab.wallet.core.AccountKind.CHECKING, documentCount = 0u, note = "",
            purposeCode = "", gvc = "", salaryFlag = null, isSalary = false, recurrenceKey = "",
            isPending = false, itemRefs = "", tags = emptyList(), splitCount = 0u,
        )

        // Parent Housing (1) + child Utilities (2) selected; child Rent (3, parentId=1) unchecked!
        val categories = listOf(
            cat(1L, "Housing", parentId = null),
            cat(2L, "Utilities", parentId = 1L),
            cat(3L, "Rent", parentId = 1L),
        )
        val budget = WalletBudgetStatus(
            id = "b-housing-no-rent",
            name = "Housing excl. Rent",
            period = BudgetPeriod.MONTHLY,
            amountCents = 300_00L,
            currency = "EUR",
            categoryIds = setOf(1L, 2L),
        )
        val bookings = listOf(
            booking(10L, "2026-04-02", -120_00L, categoryId = 2L), // Utilities -> included
            booking(11L, "2026-04-03", -950_00L, categoryId = 3L), // Rent -> MUST be excluded!
        )

        val snap = BudgetAnalytics.computeBudgetAnalysis(
            budget = budget,
            bookings = bookings,
            categories = categories,
            today = LocalDate(2026, 4, 10),
            monthStartDay = 1,
            periodOffset = 0,
        )

        assertEquals(120_00L, snap.spentCents)
        assertEquals(listOf(10L), snap.matchingBookings.map { it.id })
        assertEquals(1, snap.categorySlices.size)
        assertEquals("Housing", snap.categorySlices.single().name)
        assertEquals(120_00L, snap.categorySlices.single().amountCents)
        val subSlices = snap.subcategorySlicesByParentId[1L].orEmpty()
        assertEquals(1, subSlices.size)
        assertEquals("Utilities", subSlices.single().name)
        assertEquals(120_00L, subSlices.single().amountCents)
    }
}
