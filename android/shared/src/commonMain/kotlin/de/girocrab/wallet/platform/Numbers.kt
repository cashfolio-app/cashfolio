package de.girocrab.wallet.platform

import kotlin.math.roundToLong

/**
 * Same result as Java's `String.format(Locale.US, "%.<digits>f", value)`: rounds the
 * shortest decimal form of the number half up. `plus` matches the `%+` flag.
 */
fun formatDecimal(value: Double, digits: Int, plus: Boolean = false): String {
    if (value.isNaN()) return "NaN"
    val negative = value < 0 || (value == 0.0 && 1.0 / value < 0)
    val sign = if (negative) "-" else if (plus) "+" else ""
    if (value.isInfinite()) return sign + "Infinity"

    val text = kotlin.math.abs(value).toString().lowercase()
    val exponent = text.substringAfter('e', "0").toInt()
    val mantissa = text.substringBefore('e')
    val whole = mantissa.substringBefore('.')
    // All digits plus the position of the decimal point among them.
    val all = whole + mantissa.substringAfter('.', "")
    val point = whole.length + exponent

    val keep = point + digits
    val padded = if (keep < 0) "" else all.padEnd(keep + 1, '0')
    val roundUp = keep >= 0 && padded[keep] >= '5'
    val kept = CharArray(maxOf(keep, 0)) { padded[it] }
    var carry = roundUp
    var i = kept.lastIndex
    while (carry && i >= 0) {
        if (kept[i] == '9') kept[i--] = '0' else { kept[i]++; carry = false }
    }
    val result = ((if (carry) "1" else "") + kept.concatToString()).padStart(digits + 1, '0')
    val intPart = result.dropLast(digits).trimStart('0').ifEmpty { "0" }
    return sign + intPart + if (digits > 0) "." + result.takeLast(digits) else ""
}

/** [formatDecimal] for a number the user sees or edits, with a decimal comma in German. */
fun formatNumber(value: Double, digits: Int, plus: Boolean = false): String =
    formatDecimal(value, digits, plus).let { if (isGerman) it.replace('.', ',') else it }

/** A number of shares without zeros at the end, such as 2.5. */
fun formatShares(value: Double): String =
    formatDecimal(value, 4).trimEnd('0').trimEnd('.').let { if (isGerman) it.replace('.', ',') else it }

/** Amount in German notation, e.g. `1.234,56 €`. */
expect fun formatCurrency(cents: Long, currency: String): String

/** Symbol for a currency code; null if the code is unknown. */
expect fun currencySymbol(currency: String): String?

@OptIn(kotlin.uuid.ExperimentalUuidApi::class)
fun newId(): String = kotlin.uuid.Uuid.random().toString()

/** An amount the user typed, such as 1234,5 or 1.234,50 or 1,234.50; null if it is not a number. */
fun String.toCentsOrNull(): Long? {
    val text = trim()
    // With both signs in it, the last one separates the cents
    val thousands = if (',' in text && '.' in text) (if (text.lastIndexOf(',') > text.lastIndexOf('.')) "." else ",") else null
    val plain = (if (thousands != null) text.replace(thousands, "") else text).replace(',', '.')
    return plain.toDoubleOrNull()?.takeIf { it.isFinite() }?.let { (it * 100.0).roundToLong() }
}
