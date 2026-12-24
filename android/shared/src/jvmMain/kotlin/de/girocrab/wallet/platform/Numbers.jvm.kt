package de.girocrab.wallet.platform

import java.text.NumberFormat
import java.util.Currency
import java.util.Locale

actual fun formatCurrency(cents: Long, currency: String): String {
    val nf = NumberFormat.getCurrencyInstance(Locale.GERMANY)
    runCatching { nf.currency = Currency.getInstance(currency) }
    return nf.format(cents / 100.0)
}

actual fun currencySymbol(currency: String): String? =
    runCatching { Currency.getInstance(currency).symbol }.getOrNull()
