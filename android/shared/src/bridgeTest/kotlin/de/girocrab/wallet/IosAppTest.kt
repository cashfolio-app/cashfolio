package de.girocrab.wallet

import de.girocrab.wallet.core.ManualBookingSetup
import de.girocrab.wallet.core.WalletCore
import de.girocrab.wallet.core.Vault
import kotlin.test.assertTrue
import kotlin.math.abs
import de.girocrab.wallet.model.WalletViewModel
import de.girocrab.wallet.core.CategoryRole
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
import androidx.compose.ui.test.runDesktopComposeUiTest
import de.girocrab.wallet.core.JsonWalletCore
import de.girocrab.wallet.platform.AppFiles
import de.girocrab.wallet.platform.AppPlatform
import de.girocrab.wallet.platform.AppSettings
import de.girocrab.wallet.platform.VaultKeyStore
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
            override fun openVault(path: String, key: ByteArray): Vault {
                val vault = realCore.openVault(path, key)
                return object : Vault by vault {
                    override fun listOfflineAccountIds() = vault.listOfflineAccountIds() - treatedAsSynced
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
}
