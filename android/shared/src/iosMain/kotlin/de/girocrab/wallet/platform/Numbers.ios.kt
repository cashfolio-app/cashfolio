package de.girocrab.wallet.platform

import platform.Foundation.NSLocale
import platform.Foundation.NSLocaleCurrencySymbol
import platform.Foundation.NSNumber
import platform.Foundation.NSNumberFormatter
import platform.Foundation.NSNumberFormatterCurrencyStyle
import platform.Foundation.NSNumberFormatterRoundHalfEven
import platform.Foundation.ISOCurrencyCodes
import platform.Foundation.currentLocale

actual fun formatCurrency(cents: Long, currency: String): String {
    val formatter = NSNumberFormatter().apply {
        locale = NSLocale("de_DE")
        numberStyle = NSNumberFormatterCurrencyStyle
        roundingMode = NSNumberFormatterRoundHalfEven
        if (isKnown(currency)) currencyCode = currency
    }
    return formatter.stringFromNumber(NSNumber(cents / 100.0)) ?: (formatDecimal(cents / 100.0, 2) + " " + currency)
}

actual fun currencySymbol(currency: String): String? =
    if (isKnown(currency)) NSLocale.currentLocale.displayNameForKey(NSLocaleCurrencySymbol, currency) else null

private fun isKnown(currency: String) = currency in NSLocale.ISOCurrencyCodes
