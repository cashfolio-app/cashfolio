package de.girocrab.wallet

import de.girocrab.wallet.core.ManualBookingSetup
import de.girocrab.wallet.core.WalletCore
import de.girocrab.wallet.core.Vault
import de.girocrab.wallet.core.TransactionSplitInput
import de.girocrab.wallet.model.StatsTab
import de.girocrab.wallet.model.TimeRange
import de.girocrab.wallet.model.WalletTab
import kotlin.test.assertTrue
import kotlin.math.abs
import de.girocrab.wallet.model.WalletViewModel
import de.girocrab.wallet.core.CategoryRole
import de.girocrab.wallet.core.CoreException
import de.girocrab.wallet.core.BookingScope
import de.girocrab.wallet.core.BookingFilter
import de.girocrab.wallet.core.BookingDirection
import de.girocrab.wallet.core.Booking
import de.girocrab.wallet.core.AccountKind
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.asSkiaBitmap
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.runDesktopComposeUiTest
import de.girocrab.wallet.core.JsonWalletCore
import de.girocrab.wallet.platform.AppFiles
import de.girocrab.wallet.platform.AppPlatform
import de.girocrab.wallet.platform.AppSettings
import de.girocrab.wallet.platform.BackupFolders
import de.girocrab.wallet.platform.VaultKeyStore
import de.girocrab.wallet.platform.germanForTests
import de.girocrab.wallet.platform.today
import de.girocrab.wallet.security.WalletVaultManager
import de.girocrab.wallet.ui.components.LocalIosStyle
import java.io.File
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlinx.coroutines.runBlocking
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image

/** Runs the whole app as on iOS: its styling and its JSON connection to the real Rust core. */
@OptIn(ExperimentalTestApi::class)
class IosAppTest {
    private val dir = kotlin.io.path.createTempDirectory("ios-app").toFile()
    private val keys = mutableMapOf<String, ByteArray>()

    private val realCore = JsonWalletCore(BridgeTransport())

    /** The demo data has no transfer with both sides in synced accounts, so tests can add one. */
    private val treatedAsSynced = mutableSetOf<Long>()

    private val platform = AppPlatform(
        core = object : WalletCore by realCore {
            // The demo data keeps its German names, which the tests tap
            override fun setLanguage(code: String) = Unit

            override fun openVault(path: String, key: ByteArray): Vault {
                val vault = realCore.openVault(path, key)
                return object : Vault by vault {
                    override fun listOfflineAccountIds() = vault.listOfflineAccountIds() - treatedAsSynced

                    // Tests never talk to a bank
                    override fun beginQuietSync(connectionId: Long, secret: String, demo: Boolean) =
                        throw CoreException.Network("offline")
                }
            }
        },
        files = object : AppFiles {
            override fun path(name: String) = File(dir, name).path
            override fun size(name: String) = File(dir, name).length()
            override fun delete(name: String) { File(dir, name).delete() }
            override fun tempPath(name: String) = File(dir, "tmp-$name").path
            override fun readAt(path: String) = File(path).readBytes()
            override fun writeAt(path: String, bytes: ByteArray) = File(path).writeBytes(bytes)
            override fun deleteAt(path: String) { File(path).delete() }
            override fun saveBackup(fileName: String, sourcePath: String) = Unit
        },
        settings = object : AppSettings {
            private val map = mutableMapOf<String, Any>()
            override fun getBoolean(key: String, default: Boolean) = map[key] as? Boolean ?: default
            override fun putBoolean(key: String, value: Boolean) { map[key] = value }
            override fun getInt(key: String, default: Int) = map[key] as? Int ?: default
            override fun putInt(key: String, value: Int) { map[key] = value }
            override fun putString(key: String, value: String) { map[key] = value }
        },
        vaultKeys = object : VaultKeyStore {
            override fun load(name: String) = keys[name]?.copyOf()
            override fun create(name: String) = ByteArray(32) { 9 }.also { keys[name] = it.copyOf() }
            override fun delete(name: String) { keys.remove(name) }
        },
        backupFolders = object : BackupFolders {
            override fun name(folder: String) = "Nextcloud"
            override fun write(folder: String, fileName: String, sourcePath: String) =
                File(sourcePath).copyTo(File(dir, "$folder/$fileName")).path
            override fun delete(file: String) { File(file).delete() }
            override fun release(folder: String) = Unit
        },
    )

    private val host = object : AppHost {
        override fun unlock(onSuccess: () -> Unit) = onSuccess()
        override fun setPrivacyScreen(enabled: Boolean) = Unit
    }

    private fun ComposeUiTest.shot(name: String) {
        waitForIdle()
        val out = File("build/ios-style").apply { mkdirs() }
        val bitmap = onAllNodes(isRoot()).onLast().captureToImage().asSkiaBitmap()
        File(out, "$name.png").writeBytes(Image.makeFromBitmap(bitmap).encodeToData(EncodedImageFormat.PNG)!!.bytes)
    }

    @Test
    fun appShowsVaultDataOnEveryTab() {
        seededVault()
        runDesktopComposeUiTest(width = 393, height = 852) {
            setContent {
                CompositionLocalProvider(LocalIosStyle provides true) { WalletApp(platform, host, CallbackUrls()) }
            }
            waitUntil(timeoutMillis = 20_000) { onAllNodes(hasText("Girokonto", substring = true)).fetchSemanticsNodes().isNotEmpty() }
            shot("1-home")
            for ((i, tab) in listOf("Records", "Planning", "Stats").withIndex()) {
                onAllNodesWithText(tab).onLast().performClick()
                waitForIdle()
                Thread.sleep(700)
                shot("${i + 2}-${tab.lowercase().filter { it.isLetter() }}")
            }
            onAllNodesWithContentDescription("Settings").onFirst().performClick()
            shot("5-settings")
        }
    }

    private fun seededVault(): Vault {
        keys["wallet_personal.key"] = ByteArray(32) { 5 }
        platform.core.openVault(platform.files.path("wallet_personal.sqlite"), ByteArray(32) { 5 }).use { it.seedDemoData() }
        return runBlocking {
            // The open vault is shared process-wide; switching modes drops the one from the previous test
            WalletVaultManager(platform).run {
                openVault(WalletVaultManager.VaultMode.DEMO)
                openVault(WalletVaultManager.VaultMode.PERSONAL)
            }
        }
    }

    @Test
    fun dailyBackupIsTurnedOnInTheSettings() {
        seededVault()
        runDesktopComposeUiTest(width = 393, height = 1400) {
            setContent { WalletApp(platform, host, CallbackUrls()) }
            waitUntil(timeoutMillis = 20_000) { onAllNodes(hasText("Girokonto", substring = true)).fetchSemanticsNodes().isNotEmpty() }
            onAllNodesWithContentDescription("Settings").onFirst().performClick()
            waitForIdle()
            onAllNodesWithText("Daily backup").onFirst().performScrollTo().performClick()
            waitForIdle()
            onAllNodes(hasText("Password, at least 8 characters")).onFirst().performTextInput("correct horse")
            onAllNodes(hasText("Repeat the password")).onFirst().performTextInput("correct horse")
            waitForIdle()
            shot("backup-setup")
            onAllNodesWithText("Choose a folder").onFirst().performScrollTo().performClick()
            waitUntil(timeoutMillis = 20_000) { onAllNodes(hasText("in Nextcloud", substring = true)).fetchSemanticsNodes().isNotEmpty() }
            shot("backup-on")
        }
        assertEquals(1, File(dir, "test-folder").listFiles()!!.size)
    }

    /** Syncing is automatic, so home only speaks up for a bank that waits for the user. */
    @Test
    fun homeShowsTheBankThatNeedsTheUser() {
        val v = seededVault()
        val bank = v.listBankConnections().first { !it.allAccountsArchived }
        v.setSetting("cashfolio.auto_sync.stopped.${bank.id}", "1")
        runDesktopComposeUiTest(width = 393, height = 852) {
            setContent { WalletApp(platform, host, CallbackUrls()) }
            waitUntil(timeoutMillis = 20_000) { onAllNodesWithText("${bank.displayName} needs you").fetchSemanticsNodes().isNotEmpty() }
            assertTrue(onAllNodesWithContentDescription("Bank Sync").fetchSemanticsNodes().isEmpty())
            shot("bank-needs-you")
            onAllNodesWithContentDescription("Settings").onFirst().performClick()
            waitForIdle()
            onAllNodesWithText("Banks and investments").onFirst().performClick()
            waitUntil(timeoutMillis = 10_000) { onAllNodesWithText("Sync once, then it runs by itself").fetchSemanticsNodes().isNotEmpty() }
            shot("banks-automatic")
        }
    }

    private fun bookings(v: Vault) = v.listTransactions(
        BookingFilter(
            accountIds = emptyList(), categoryId = null, includeSubcategories = true, uncategorizedOnly = false,
            search = null, dateFrom = null, dateTo = null, limit = 0u, offset = 0u, scope = BookingScope.ALL,
            merchantKey = null, direction = BookingDirection.ALL, checked = null, wholeDays = false,
        ),
    ).transactions

    private fun WalletViewModel.toTransfer(b: Booking, other: Long, note: String = "mine") {
        val before = uiState.value.snackbarMessage
        val own = b.accountId
        updateTransfer(b, if (b.amountCents < 0) own else other, if (b.amountCents < 0) other else own, abs(b.amountCents), b.bookingDate.take(10), b.counterparty, b.purpose, note, emptyList(), true)
        val end = System.currentTimeMillis() + 15_000
        while (uiState.value.snackbarMessage.let { it == null || it == before } && System.currentTimeMillis() < end) Thread.sleep(20)
        println("Transfer: ${uiState.value.snackbarMessage}")
        clearSnackbar()
    }

    @Test
    fun syncedRecordsBecomeTransfers() {
        val v = seededVault()
        val manual = v.listOfflineAccountIds().toSet() + v.createOfflineAccount("Sparschwein", AccountKind.CASH, "EUR", 0)
        val giro = v.createOfflineAccount("Giro", AccountKind.CHECKING, "EUR", 0)
        val savings = v.createOfflineAccount("Tagesgeld", AccountKind.SAVINGS, "EUR", 0)
        fun record(account: Long, date: String, cents: Long) =
            v.saveManualBooking(account, null, ManualBookingSetup(date, cents, "Max Muster", "Sparen", null, "from the bank"))
        val giroSide = record(giro, "2026-12-10", -77_700)
        val savingsSide = record(savings, "2026-12-11", 77_700)
        treatedAsSynced += listOf(giro, savings)
        val vm = WalletViewModel(platform)
        while (vm.uiState.value.isLoading) Thread.sleep(20)
        val synced = bookings(v).filter { it.accountId !in manual && it.splitCount == 0u }
        val neutral = { id: Long -> v.listCategories(null, null).single { it.id == bookings(v).single { b -> b.id == id }.categoryId }.effectiveRole == CategoryRole.NEUTRAL }

        // Synced to synced: links the record that is already there
        val out = synced.single { it.id == giroSide }
        val into = synced.single { it.id == savingsSide }
        val count = bookings(v).size
        vm.toTransfer(out, into.accountId)
        assertEquals(count, bookings(v).size, "nothing may be created between synced accounts")
        assertEquals(setOf(out.id, into.id), v.listTransferPairs().single { it.aBookingId == out.id || it.bBookingId == out.id }.let { setOf(it.aBookingId, it.bBookingId) })
        assertTrue(neutral(out.id) && neutral(into.id))
        assertEquals(into.note, bookings(v).single { it.id == into.id }.note, "the other record keeps its note")
        assertEquals("mine", bookings(v).single { it.id == out.id }.note)

        // And back: both records are normal again and no longer linked
        val saved = bookings(v).single { it.id == out.id }
        vm.saveRecordFull(saved, saved.amountCents, saved.bookingDate, null, saved.counterparty, saved.purpose, saved.note, emptyList(), true, null)
        while (vm.uiState.value.snackbarMessage == null) Thread.sleep(20)
        assertEquals("Record updated", vm.uiState.value.snackbarMessage)
        vm.clearSnackbar()
        assertTrue(v.listTransferPairs().none { it.aBookingId == out.id || it.bBookingId == out.id })
        assertTrue(bookings(v).filter { it.id == out.id || it.id == into.id }.all { it.categoryId == null })

        // Other account not in CashFolio
        val lonely = synced.first { it.id != out.id && it.id != into.id && it.accountId != savings && it.categoryId != null && !neutral(it.id) }
        vm.toTransfer(lonely, 0L)
        assertTrue(neutral(lonely.id))
        assertEquals(count, bookings(v).size)

        // Synced to manual: creates the other side once, also when saved again
        val piggy = v.listAccounts().single { it.name == "Sparschwein" }.id
        val cash = synced.first { it.id !in setOf(out.id, into.id, lonely.id) && !neutral(it.id) }
        vm.toTransfer(cash, piggy)
        vm.toTransfer(cash, piggy, note = "again")
        assertEquals(count + 1, bookings(v).size)
        assertEquals(-cash.amountCents, bookings(v).single { it.accountId == piggy }.amountCents)

        // Nothing the bank sent has changed
        for (b in synced) {
            val now = bookings(v).single { it.id == b.id }
            assertEquals(listOf(b.amountCents, b.bookingDate, b.counterparty, b.purpose, b.accountId), listOf(now.amountCents, now.bookingDate, now.counterparty, now.purpose, now.accountId))
        }

        // Only clear matches are linked
        fun match(vararg days: String) = WalletViewModel.findTransferCounterpart(
            days.mapIndexed { i, d -> into.copy(id = 900L + i, bookingDate = d) }, into.amountCents, into.currency, "2026-03-10", emptySet(),
        )?.id
        assertEquals(901L, match("2026-03-13", "2026-03-11"))
        assertEquals(900L, match("2026-03-17"))
        assertNull(match("2026-03-18"))
        assertNull(match("2026-03-09", "2026-03-11"))
    }

    @Test
    fun homeComparesTheLast30DaysWithThe30Before() {
        val v = seededVault()
        val today = java.time.LocalDate.now()
        val account = v.createOfflineAccount("Nur Test", AccountKind.CHECKING, "EUR", 0)
        fun spend(daysAgo: Long, cents: Long) =
            v.saveManualBooking(account, null, ManualBookingSetup(today.minusDays(daysAgo).toString(), -cents, "Laden", "Einkauf", null, ""))
        spend(0, 1_000)
        spend(29, 2_000) // last day that still counts as now
        val split = spend(30, 10_000) // first day before
        spend(59, 500)
        spend(60, 99_900) // neither
        v.setTransactionSplits(split, listOf(TransactionSplitInput(null, null, -4_000, ""), TransactionSplitInput(null, null, -6_000, "⇄ Sparen")))

        val vm = WalletViewModel(platform)
        fun waitFor(what: () -> Boolean) {
            val end = System.currentTimeMillis() + 15_000
            while (!what() && System.currentTimeMillis() < end) Thread.sleep(20)
            assertTrue(what())
        }
        waitFor { !vm.uiState.value.isLoading }
        vm.selectSingleAccount(account)
        waitFor { vm.uiState.value.periodExpenseCents == 3_000L }
        val home = vm.uiState.value
        assertEquals(4_500L, home.periodComparison.expenses.previousTotalCents, "the part moved to savings is no spending")

        vm.selectRange(TimeRange.THIS_YEAR)
        vm.openStatsTab(StatsTab.SPENDING)
        assertEquals(TimeRange.DAYS_30, vm.uiState.value.selectedRange, "statistics open with the days shown on home")
        waitFor { vm.uiState.value.selectedTab == WalletTab.STATS && vm.uiState.value.activePeriodLabel == home.activePeriodLabel }
        assertEquals(3_000L, vm.uiState.value.periodExpenseCents)
        vm.goBack()
        assertEquals(TimeRange.THIS_YEAR, vm.uiState.value.selectedRange)
    }

    /** Renders every main screen in full length for a design review: build/ios-style/review-*.png */
    @Test
    fun rendersScreensForReview() {
        seededVault()
        runDesktopComposeUiTest(width = 393, height = 2600) {
            setContent { CompositionLocalProvider(LocalIosStyle provides false) { WalletApp(platform, host, CallbackUrls()) } }
            waitUntil(timeoutMillis = 20_000) { onAllNodes(hasText("Girokonto", substring = true)).fetchSemanticsNodes().isNotEmpty() }
            shot("review-home")
            for (tab in listOf("Records", "Planning", "Stats")) {
                onAllNodesWithText(tab).onLast().performClick()
                waitForIdle()
                Thread.sleep(500)
                shot("review-${tab.lowercase().filter { it.isLetter() }}")
            }
            for (tab in listOf("In & out", "Net worth")) {
                val nodes = onAllNodesWithText(tab)
                if (nodes.fetchSemanticsNodes().isEmpty()) continue
                nodes.onFirst().performClick()
                waitForIdle()
                Thread.sleep(300)
                shot("review-stats-${tab.lowercase().filter { it.isLetter() }}")
            }
            onAllNodesWithText("Spending").onFirst().performClick()
            Thread.sleep(300)
            onAllNodesWithText("Lebensmittel").onFirst().performClick()
            Thread.sleep(300)
            shot("review-stats-category")
            onAllNodesWithText("Home").onLast().performClick()
            waitForIdle()
            onAllNodes(hasText("Girokonto", substring = true)).onFirst().performClick()
            Thread.sleep(500)
            shot("review-home-selected")
            onAllNodesWithContentDescription("Settings").onFirst().performClick()
            Thread.sleep(300)
            shot("review-settings")
        }
    }

    @Test
    fun rendersBudgetAndNewRecordForReview() {
        val v = seededVault()
        val food = v.listCategories(null, null).let { all -> all.first { it.editName == "Lebensmittel" && it.parentId == null }.id.let { id -> all.filter { it.id == id || it.parentId == id }.map { it.id } } }
        v.saveWalletBudget(
            de.girocrab.wallet.core.CoreWalletBudget(
                id = "review", name = "Groceries", amountCents = 60_000L, currency = "EUR", period = "MONTHLY",
                categoryIds = food, accountIds = emptyList(), tagIds = emptyList(),
                notifyTrendingOver = false, notifyOverBudget = false,
            ),
        )
        runDesktopComposeUiTest(width = 393, height = 1500) {
            setContent { CompositionLocalProvider(LocalIosStyle provides false) { WalletApp(platform, host, CallbackUrls()) } }
            waitUntil(timeoutMillis = 20_000) { onAllNodesWithText("Groceries").fetchSemanticsNodes().isNotEmpty() }
            onAllNodesWithContentDescription("Add Record").onFirst().performClick()
            Thread.sleep(300)
            shot("review-new-record")
            onAllNodesWithContentDescription("Close").onFirst().performClick()
            waitForIdle()
            onAllNodesWithText("Planning").onLast().performClick()
            waitForIdle()
            onAllNodesWithText("Payments").onFirst().performClick()
            shot("review-payments")
            onAllNodesWithText("Budgets").onFirst().performClick()
            waitForIdle()
            onAllNodesWithText("Groceries").onFirst().performClick()
            waitUntil(timeoutMillis = 10_000) { onAllNodesWithText("Left to spend").fetchSemanticsNodes().isNotEmpty() }
            Thread.sleep(300)
            shot("review-budget")
        }
    }

    @Test
    fun transferCanBeChosenOnASyncedRecord() {
        val v = seededVault()
        val edeka = bookings(v).first { it.counterparty.startsWith("EDEKA") }
        runDesktopComposeUiTest(width = 393, height = 1100) {
            setContent { CompositionLocalProvider(LocalIosStyle provides false) { WalletApp(platform, host, CallbackUrls()) } }
            waitUntil(timeoutMillis = 20_000) { onAllNodesWithText("Accounts").fetchSemanticsNodes().isNotEmpty() }
            onAllNodesWithText("Records").onLast().performClick()
            waitUntil(timeoutMillis = 20_000) { onAllNodesWithText("EDEKA").fetchSemanticsNodes().isNotEmpty() }
            onAllNodesWithText("EDEKA").onFirst().performClick()
            waitUntil(timeoutMillis = 5_000) { onAllNodesWithText("Transfer").fetchSemanticsNodes().isNotEmpty() }
            Thread.sleep(400)
            shot("review-edit")
            onAllNodesWithText("More options").onLast().performClick()
            shot("review-edit-more")
            onAllNodesWithText("Transfer").onLast().performClick()
            shot("review-edit-transfer")
            onAllNodesWithText("Save").onLast().performClick()
            waitUntil(timeoutMillis = 10_000) {
                val now = bookings(v).single { it.id == edeka.id }
                v.listCategories(null, null).any { it.id == now.categoryId && it.effectiveRole == CategoryRole.NEUTRAL }
            }
        }
    }

    @Test
    fun splittingARecordKeepsItsTotal() {
        val v = seededVault()
        val giro = v.createOfflineAccount("Giro", AccountKind.CHECKING, "EUR", 0)
        val food = v.listCategories(null, null).first { it.editName == "Supermarkt" }.id
        val id = v.saveManualBooking(giro, null, ManualBookingSetup(de.girocrab.wallet.platform.today().toString(), -5_000, "Markthalle", "Einkauf", food, ""))
        treatedAsSynced += giro
        val record = bookings(v).single { it.id == id }
        val leisure = v.listCategories(null, null).first { it.editName == "Freizeit" && it.parentId == null }.id
        runDesktopComposeUiTest(width = 393, height = 1100) {
            setContent { CompositionLocalProvider(LocalIosStyle provides false) { WalletApp(platform, host, CallbackUrls()) } }
            waitUntil(timeoutMillis = 20_000) { onAllNodesWithText("Accounts").fetchSemanticsNodes().isNotEmpty() }
            onAllNodesWithText("Records").onLast().performClick()
            waitUntil(timeoutMillis = 20_000) { onAllNodesWithText("Markthalle").fetchSemanticsNodes().isNotEmpty() }
            // The bank has not booked this one yet, so it can't be split
            onAllNodesWithText("EDEKA").onFirst().performClick()
            waitUntil(timeoutMillis = 5_000) { onAllNodesWithText("Edit record").fetchSemanticsNodes().isNotEmpty() }
            assertTrue(onAllNodesWithText("Split").fetchSemanticsNodes().isEmpty())
            shot("review-edit-pending")
            onAllNodesWithContentDescription("Close").onFirst().performClick()
            waitUntil(timeoutMillis = 5_000) { onAllNodesWithText("Edit record").fetchSemanticsNodes().isEmpty() }
            onAllNodesWithText("Markthalle").onFirst().performClick()
            waitUntil(timeoutMillis = 5_000) { onAllNodesWithText("Split").fetchSemanticsNodes().isNotEmpty() }
            onAllNodesWithText("Split").onLast().performClick()
            onAllNodesWithText("Choose category").onLast().performClick()
            onAllNodesWithText("Freizeit").onLast().performClick()
            waitForIdle()
            onAllNodesWithText("Freizeit in general").onLast().performClick()
            onAllNodesWithText("Amount").onLast().performTextInput("10,50")
            waitForIdle()
            shot("review-split")
            onAllNodesWithText("Save").onLast().performClick()
            waitUntil(timeoutMillis = 10_000) { v.listTransactionSplits(record.id).size == 2 }
        }
        val parts = v.listTransactionSplits(record.id)
        assertEquals(mapOf(record.categoryId to record.amountCents + 1_050, leisure to -1_050L), parts.associate { it.categoryId to it.amountCents })
        assertEquals(record.amountCents, bookings(v).single { it.id == record.id }.amountCents)
    }

    @Test
    fun missingKeyNeverReplacesAnExistingVault() = runBlocking {
        val name = "wallet_personal.sqlite"
        val vaults = WalletVaultManager(platform)
        vaults.openVault(WalletVaultManager.VaultMode.DEMO) // Lets go of a personal vault another test left open
        platform.core.openVault(platform.files.path(name), ByteArray(32) { 5 }).close()
        val before = File(dir, name).readBytes()
        assertFailsWith<IllegalStateException> { vaults.openVault(WalletVaultManager.VaultMode.PERSONAL) }
        assertNull(keys["wallet_personal.key"], "No new key may be created")
        assertContentEquals(before, File(dir, name).readBytes())
    }

    @Test
    fun bankRedirectsAreRecognized() {
        val yes = listOf("https://localhost/girocrab/callback?code=1", "https://localhost:8080/cashfolio/callback", "cashfolio://callback?code=1", "HTTPS://LOCALHOST/girocrab/callback")
        val no = listOf("https://example.com/girocrab/callback", "https://localhost.evil.com/girocrab/callback", "https://bank.de/?next=https://localhost/girocrab/callback", "https://localhost/other")
        assertEquals(yes, (yes + no).filter(CallbackUrls::isCallback))
    }

    /** Button texts of the app in German, read from its sources, so the tour can tap them in both languages. */
    private val german: Map<String, String> by lazy {
        val pair = Regex("""(?:\btr|[A-Z_0-9]{2,})\("((?:[^"\\]|\\.)*)", "((?:[^"\\]|\\.)*)"\)""")
        File("src/commonMain/kotlin").walk().filter { it.extension == "kt" }.sorted()
            .flatMap { file -> pair.findAll(file.readText()).map { it.groupValues[1] to it.groupValues[2] } }
            .toList().reversed().toMap()
    }

    @Test
    fun germanAppKeepsSavedNamesInEnglish() {
        germanForTests = true
        try {
            val v = seededVault()
            val account = v.listAccounts().first { it.name.contains("Bargeld") }.id
            val id = v.saveManualBooking(
                account, null,
                ManualBookingSetup(today().toString(), -1_250, "Transfer → Sparschwein", "Internal transfer", null, ""),
            )
            runDesktopComposeUiTest(width = 393, height = 852) {
                setContent { WalletApp(platform, host, CallbackUrls()) }
                waitUntil(timeoutMillis = 20_000) { onAllNodes(hasText("Girokonto", substring = true)).fetchSemanticsNodes().isNotEmpty() }
                onAllNodesWithText("Buchungen").onLast().performClick()
                waitUntil(timeoutMillis = 10_000) { onAllNodesWithText("Umbuchung → Sparschwein").fetchSemanticsNodes().isNotEmpty() }
                onAllNodesWithText("Umbuchung → Sparschwein").onFirst().performClick()
                waitForIdle()
                onAllNodesWithText("Speichern").onLast().performClick()
                waitForIdle()
                Thread.sleep(700)
            }
            assertEquals("Transfer → Sparschwein", bookings(v).first { it.id == id }.counterparty)
        } finally {
            germanForTests = false
        }
    }

    /**
     * Every screen in light and dark, to look through after design changes: build/ios-style/all-*.png.
     * Only with CASHFOLIO_REVIEW=light or dark, as it checks nothing. German with CASHFOLIO_LANGUAGE=de.
     */
    @Test
    fun rendersEveryScreen() {
        val theme = System.getenv("CASHFOLIO_REVIEW") ?: return
        val v = seededVault()
        val categories = v.listCategories(null, null)
        val food = categories.first { it.editName == "Lebensmittel" && it.parentId == null }.id
        v.saveWalletBudget(
            de.girocrab.wallet.core.CoreWalletBudget(
                id = "review", name = "Groceries", amountCents = 60_000L, currency = "EUR", period = "MONTHLY",
                categoryIds = categories.filter { it.id == food || it.parentId == food }.map { it.id }, accountIds = emptyList(), tagIds = emptyList(),
                notifyTrendingOver = false, notifyOverBudget = false,
            ),
        )
        val depot = v.listAccounts().first { it.name.contains("Welt-Depot") }.id
        val now = System.currentTimeMillis() / 1000
        v.replacePortfolioPositions(
            listOf(
                de.girocrab.wallet.core.CorePortfolioPosition("p1", depot, "VWCE.DE", "IE00BK5BQT80", "Vanguard FTSE All-World UCITS ETF USD Accumulation", 42.5, 10_512, 13_874, "EUR", "2025-03-04", now),
                de.girocrab.wallet.core.CorePortfolioPosition("p2", depot, "SAP.DE", "DE0007164600", "SAP SE", 6.0, 24_010, 21_530, "EUR", "2026-02-12", now),
            ),
        )
        v.replacePortfolioTrades(
            listOf(
                de.girocrab.wallet.core.CorePortfolioTrade("t1", depot, "VWCE.DE", "IE00BK5BQT80", "Vanguard FTSE All-World", true, 30.0, 306_000, "2025-03-04", null),
                de.girocrab.wallet.core.CorePortfolioTrade("t2", depot, "VWCE.DE", "IE00BK5BQT80", "Vanguard FTSE All-World", true, 12.5, 140_760, "2026-07-01", null),
            ),
        )
        // Tap a text, with @ a description, with ~ a part of a text; > takes the picture
        val ways = listOf(
            listOf(">home", "~Girokonto", ">home-selected"),
            listOf("Manage", ">accounts", "~Girokonto", ">account-edit"),
            listOf("Add account", ">account-add", "From a file", ">account-import"),
            listOf("Records", ">records", "@Filters", ">filter", "Categories", "Labels", ">filter-open", "Expenses", "Apply", ">records-filtered"),
            listOf("Records", "@Choose period", ">period-menu"),
            listOf("Records", "EDEKA", ">edit-pending", "@Close", "REWE", ">edit", "Split", ">split", "Add another part", ">split-3"),
            listOf("Records", "EDEKA", "Transfer", ">edit-transfer", "More options", ">edit-more"),
            listOf("Records", "EDEKA", "Category", ">category-picker", "~Lebensmittel", ">category-picker-sub"),
            listOf("Planning", ">budgets", "New budget", ">budget-new"),
            listOf("Planning", "Payments", ">payments"),
            listOf("Planning", "Groceries", ">budget", "Records", ">budget-records", "@Edit budget", ">budget-edit"),
            listOf("Stats", ">stats", "~Lebensmittel", ">stats-category"),
            listOf("Stats", "In & out", ">stats-inout"),
            listOf("Stats", "Net worth", ">stats-networth"),
            listOf("@Settings", ">settings", "Categories", ">categories", "~Lebensmittel", ">category-actions"),
            listOf("@Settings", "Labels", ">labels"),
            listOf("@Settings", "Banks and investments", ">banks"),
            listOf("@Settings", "Banks and investments", "Add bank", ">banks-add", "Postbank", ">banks-fints"),
            listOf("@Settings", "Import from another app", ">import"),
            listOf("@Settings", "Save a backup", ">backup"),
            listOf("@Add Record", ">new", "Transfer", ">new-transfer"),
            listOf("~Welt-Depot", ">home-investments", "Manage", ">portfolio", "~history", ">portfolio-trades", "~Buy VWCE", ">portfolio-buy"),
            listOf("~Welt-Depot", "Manage", "~history", "@Edit trade", ">portfolio-trade", "Cancel", "~Cash", ">portfolio-cash"),
        )
        val missed = mutableListOf<String>()
        val (part, parts) = (System.getenv("CASHFOLIO_REVIEW_PART") ?: "0/1").split("/").map { it.toInt() }
        for (way in ways.filterIndexed { i, _ -> i % parts == part }) runDesktopComposeUiTest(width = 393, height = 852) {
            setContent { ReviewTheme(theme == "dark") { WalletApp(platform, host, CallbackUrls()) } }
            waitUntil(timeoutMillis = 20_000) { onAllNodes(hasText("Girokonto", substring = true)).fetchSemanticsNodes().isNotEmpty() }
            for (english in way) {
                val step = if (germanForTests) inGerman(english) else english
                if (step.startsWith(">")) {
                    Thread.sleep(350)
                    shot("all-$theme-${if (germanForTests) "de-" else ""}${step.drop(1)}")
                    continue
                }
                val nodes = when (step[0]) {
                    '@' -> onAllNodesWithContentDescription(step.drop(1))
                    '~' -> onAllNodes(hasText(step.drop(1), substring = true))
                    else -> onAllNodesWithText(step)
                }
                runCatching { nodes.onLast().performScrollTo() }
                if (nodes.fetchSemanticsNodes().isEmpty()) missed += "$way: $step" else nodes.onLast().performClick()
                waitForIdle()
                Thread.sleep(250)
            }
        }
        println("MISSED " + missed.joinToString("\nMISSED "))
    }

    private fun inGerman(step: String): String = when {
        step[0] == '>' -> step
        step == "Add account" -> "Konto hinzufügen"
        step == "~history" -> "~anzeigen"
        step == "~Buy VWCE" -> "Kaufen"
        step == "~Cash" -> "~Guthaben ·"
        step[0] == '@' || step[0] == '~' -> step.take(1) + (german[step.drop(1)] ?: step.drop(1))
        else -> german[step] ?: step
    }

    @OptIn(androidx.compose.ui.InternalComposeUiApi::class)
    @androidx.compose.runtime.Composable
    private fun ReviewTheme(dark: Boolean, content: @androidx.compose.runtime.Composable () -> Unit) = CompositionLocalProvider(
        LocalIosStyle provides false,
        androidx.compose.ui.LocalSystemTheme provides if (dark) androidx.compose.ui.SystemTheme.Dark else androidx.compose.ui.SystemTheme.Light,
        content = content,
    )
}
