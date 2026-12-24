package de.girocrab.wallet

import de.girocrab.wallet.platform.toCentsOrNull
import de.girocrab.wallet.ui.screens.splitAmounts
import kotlin.test.Test
import kotlin.test.assertEquals

class AmountInputTest {
    @Test
    fun readsTypedAmountsAndNeverTurnsAMistakeIntoZero() {
        val amounts = mapOf(
            "12" to 1200L, " 12,5 " to 1250L, "12.34" to 1234L, "1.234,56" to 123456L, "1,234.56" to 123456L,
            "1.234.567,89" to 123456789L, "-3,10" to -310L, "0" to 0L,
        )
        for ((text, cents) in amounts) assertEquals(cents, text.toCentsOrNull(), text)
        for (text in listOf("", " ", "abc", "12,3,4", "-", "NaN", "Infinity")) assertEquals(null, text.toCentsOrNull(), text)
    }

    @Test
    fun splitPartsAlwaysAddUpToTheRecord() {
        assertEquals(listOf(3500L, 1500L), splitAmounts(5000L, listOf("15")))
        assertEquals(listOf(2050L, 1500L, 1450L), splitAmounts(5000L, listOf("15", "14,50")))
        for (typed in listOf(emptyList(), listOf(""), listOf("15", ""), listOf("0"), listOf("-5"), listOf("50"), listOf("60"))) {
            assertEquals(null, splitAmounts(5000L, typed), typed.toString())
        }
    }
}
