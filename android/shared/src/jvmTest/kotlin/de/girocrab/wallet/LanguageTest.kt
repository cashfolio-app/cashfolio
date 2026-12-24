package de.girocrab.wallet

import de.girocrab.wallet.model.CategoryCatalog
import de.girocrab.wallet.model.TimeRange
import de.girocrab.wallet.model.categoryLabel
import de.girocrab.wallet.model.recordLabel
import de.girocrab.wallet.platform.DatePattern
import de.girocrab.wallet.platform.format
import de.girocrab.wallet.platform.formatNumber
import de.girocrab.wallet.platform.formatShares
import de.girocrab.wallet.platform.germanForTests
import de.girocrab.wallet.platform.toCentsOrNull
import java.io.File
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.datetime.LocalDate

class LanguageTest {
    private fun <T> inGerman(block: () -> T): T {
        germanForTests = true
        return block()
    }

    @AfterTest
    fun backToEnglish() {
        germanForTests = false
    }

    @Test
    fun datesAndNumbersAreGerman() = inGerman {
        val day = LocalDate(2026, 3, 5)
        assertEquals("Do, 5. Mär", day.format(DatePattern("EEE, d MMM")))
        assertEquals("5. Mär 2026", day.format(DatePattern("d MMM yyyy")))
        assertEquals("März 2026", day.format(DatePattern("MMMM yyyy")))
        assertEquals("+1,5", formatNumber(1.5, 1, plus = true))
        assertEquals("2,5", formatShares(2.5))
        assertEquals("40", formatShares(40.0))
        // What the app fills into a field can be read back
        assertEquals(123_456L, formatNumber(1234.56, 2).toCentsOrNull())
    }

    @Test
    fun labelsFollowTheLanguage() {
        assertEquals("Month", TimeRange.THIS_MONTH.label)
        inGerman { assertEquals("Monat", TimeRange.THIS_MONTH.label) }
    }

    @Test
    fun everyDefaultCategoryHasItsOwnGermanName() {
        val names = CategoryCatalog.all.flatMap { top -> listOf(top.name) + top.children.map { it.name } }.distinct()
        assertEquals(emptyList(), names - CategoryCatalog.germanNames.keys)
        for (top in CategoryCatalog.all) {
            val german = top.children.map { CategoryCatalog.germanNames.getValue(it.name) }
            assertEquals(german.distinct(), german, "under ${top.name}")
        }
    }

    @Test
    fun onlyNamesFromCashFolioAreTranslated() {
        assertEquals("Groceries", categoryLabel("Groceries"))
        inGerman {
            assertEquals("Lebensmittel", categoryLabel("Groceries"))
            assertEquals("Mein Hund", categoryLabel("Mein Hund"))
            assertEquals("Umbuchung → Tagesgeld", recordLabel("Transfer → Tagesgeld"))
            assertEquals("Kauf VWCE.DE", recordLabel("Buy VWCE.DE"))
            assertEquals("REWE", recordLabel("REWE"))
        }
    }

    /** Both versions of a text must use the same values, or one language would show less than the other. */
    @Test
    fun bothLanguagesShowTheSameValues() {
        val pair = Regex("""\btr\("((?:[^"\\$]|\\.|\$\w+)*)", "((?:[^"\\$]|\\.|\$\w+)*)"\)""")
        val value = Regex("""\$\w+""")
        val texts = File("src").walk().filter { it.extension == "kt" }.flatMap { pair.findAll(it.readText()) }.toList()
        assertTrue(texts.size > 500, "found ${texts.size}")
        for (t in texts) {
            val (en, de) = t.destructured
            assertEquals(value.findAll(en).map { it.value }.toSet(), value.findAll(de).map { it.value }.toSet(), t.value)
        }
    }
}
