package de.girocrab.wallet

import de.girocrab.wallet.platform.plusDays
import de.girocrab.wallet.core.AccountKind
import de.girocrab.wallet.core.BookingDirection
import de.girocrab.wallet.core.BookingFilter
import de.girocrab.wallet.core.BookingScope
import de.girocrab.wallet.core.CategoryRole
import de.girocrab.wallet.core.CoreWalletBudget
import de.girocrab.wallet.core.JsonWalletCore
import de.girocrab.wallet.core.ManualBookingSetup
import de.girocrab.wallet.core.Vault
import de.girocrab.wallet.model.BudgetPeriod
import de.girocrab.wallet.model.CategoryCatalog
import de.girocrab.wallet.model.CsvImport
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class CategoryCatalogTest {
    private fun newVault(): Vault {
        val file = File(kotlin.io.path.createTempDirectory("catalog").toFile(), "v.sqlite")
        return JsonWalletCore(BridgeTransport()).openVault(file.path, ByteArray(32) { 3 })
    }

    private fun Vault.paths() = listCategories(null, null).let { cats ->
        val byId = cats.associateBy { it.id }
        cats.associate { c -> c.id to listOfNotNull(c.parentId?.let { byId.getValue(it).editName }, c.editName).joinToString(" › ") }
    }

    private fun Vault.bookings() = listTransactions(
        BookingFilter(
            accountIds = emptyList(), categoryId = null, includeSubcategories = true, uncategorizedOnly = false,
            search = null, dateFrom = null, dateTo = null, limit = 0u, offset = 0u, scope = BookingScope.ALL,
            merchantKey = null, direction = BookingDirection.ALL, checked = null, wholeDays = false,
        ),
    ).transactions

    @Test
    fun newVaultGetsTheDefaultsOnceAndDeletedOnesStayDeleted() {
        val v = newVault()
        println("Core defaults: ${v.paths().values}")
        CategoryCatalog.prepare(v)
        val paths = v.paths()
        println("After: ${paths.values.filter { "›" !in it }}")
        assertEquals(paths.values.size, paths.values.toSet().size)
        assertTrue("Food › Groceries" in paths.values)
        assertEquals(1, v.listCategories(null, null).count { it.parentId == null && it.role == CategoryRole.NEUTRAL })
        v.deleteCategory(paths.entries.single { it.value == "Free time › Betting" }.key)
        CategoryCatalog.prepare(v)
        assertTrue("Free time › Betting" !in v.paths().values)
    }

    @Test
    fun firstDefaultSetIsRenamedInPlace() {
        val v = newVault()
        val first = mapOf(
            "Food & Drinks" to listOf("Groceries", "Restaurant, fast-food"),
            "Shopping" to listOf("Kids", "Drug-store, chemist", "Jewels, accessories", "Clothes & shoes"),
            "Housing" to listOf("Rent", "Property insurance"),
            "Transportation" to listOf("Public transport"),
            "Vehicle" to listOf("Fuel", "Vehicle insurance"),
            "Life & Entertainment" to listOf("Lottery, gambling", "Hobbies"),
            "Communication, PC" to listOf("Internet", "Software, apps, games"),
            "Financial expenses" to listOf("Insurances", "Child Support"),
            "Investments" to listOf("Savings"),
            "Income" to listOf("Wage, invoices", "Lottery, gambling", "Child Support"),
            "Others" to listOf("Missing"),
            "Transfer" to listOf("Transfer, withdraw"),
        )
        val ids = mutableMapOf<String, Long>()
        for ((top, subs) in first) {
            val topId = v.createCategory(top, null, "x", if (top == "Housing") "#123456" else "#F44336")
            ids[top] = topId
            for (s in subs) ids["$top/$s"] = v.createCategory(s, topId, "x", "#F44336")
        }
        ids["custom"] = v.createCategory("Oldtimer", ids.getValue("Vehicle"), "x", "#F44336")
        ids["mine"] = v.createCategory("Geliehen", null, "x", "#ABCDEF")
        val account = v.createOfflineAccount("Cash", AccountKind.CASH, "EUR", 0)
        val used = listOf("Food & Drinks/Groceries", "Vehicle/Vehicle insurance", "Vehicle", "custom", "mine", "Income/Lottery, gambling", "Others")
        val records = used.associateWith { key ->
            v.saveManualBooking(account, null, ManualBookingSetup("2026-05-01", -1000, key, "", ids.getValue(key), ""))
        }
        v.saveWalletBudget(
            CoreWalletBudget("b", "Budget", BudgetPeriod.MONTHLY.name, 5000, "EUR", listOf(ids.getValue("Shopping/Jewels, accessories"), ids.getValue("Shopping/Kids")), emptyList(), emptyList(), false, false),
        )

        CategoryCatalog.prepare(v)
        val now = v.paths()
        println("Migrated: ${now.values.sorted()}")
        fun at(key: String) = now[ids.getValue(key)]
        assertEquals("Food › Groceries", at("Food & Drinks/Groceries"))
        assertEquals("Food › Eating out", at("Food & Drinks/Restaurant, fast-food"))
        assertEquals("Family › Children", at("Shopping/Kids"))
        assertEquals("Health › Drugstore", at("Shopping/Drug-store, chemist"))
        assertEquals("Free time › Betting", at("Life & Entertainment/Lottery, gambling"))
        assertEquals("Income › Winnings", at("Income/Lottery, gambling"))
        assertEquals("Income › Child support received", at("Income/Child Support"))
        assertEquals("Family › Child support", at("Financial expenses/Child Support"))
        assertEquals("Geliehen", at("mine"))
        assertEquals("Getting around › Oldtimer", at("custom"))
        assertEquals("Transfer", at("Transfer"))
        assertNull(at("Transfer/Transfer, withdraw"), "unused leftovers are removed")
        assertEquals("#123456", v.listCategories(null, null).single { it.editName == "Home" }.colorHex, "own colours stay")
        // Every record keeps its category, and the budget still points to existing ones
        for ((key, id) in records) assertEquals(ids.getValue(key), v.bookings().single { it.id == id }.categoryId, key)
        assertTrue(v.listWalletBudgets().single().categoryIds.all { it in now })
        assertEquals(now.size, now.values.toSet().size, "no duplicates")

        CategoryCatalog.prepare(v)
        assertEquals(now, v.paths())
    }

    @Test
    fun importedNamesFindOurCategories() {
        assertEquals("Income › Winnings", CsvImport.resolveFullPath("Lottery, gambling", true))
        assertEquals("Free time › Betting", CsvImport.resolveFullPath("Lottery, gambling", false))
        assertEquals("Income › Gifts received", CsvImport.resolveFullPath("Gifts", true))
        assertEquals("Shopping › Gifts", CsvImport.resolveFullPath("Gifts, joy", false))
        assertEquals("Free time › Hobbies", CsvImport.resolveFullPath("Free time", false))
        assertEquals("Bills & fees", CsvImport.resolveFullPath("Communication, PC", false))
        assertEquals("Other", CsvImport.resolveFullPath("Others", false))
        assertNull(CsvImport.resolveFullPath("Geliehen", false))
    }

    @Test
    fun balanceForecastAddsPaymentsOnTheirDay() {
        fun pay(inDays: Long, cents: Long) = de.girocrab.wallet.core.PlannedPayment(
            id = "$inDays/$cents", kind = de.girocrab.wallet.core.PlannedKind.entries.first(), accountId = 1L, accountName = "",
            date = de.girocrab.wallet.platform.today().plusDays(inDays).toString(), counterparty = "", counterpartyIban = "",
            amountCents = cents, purpose = "", rhythmUnit = "", rhythmInterval = 0u,
        )
        val days = de.girocrab.wallet.ui.screens.balanceForecast(100L, listOf(pay(2, -150L), pay(2, 20L), pay(4, 500L), pay(9, -1L)), 5)
        assertEquals(listOf(100L, 100L, -30L, -30L, 470L, 470L), days.map { it.balanceCents })
    }
}
