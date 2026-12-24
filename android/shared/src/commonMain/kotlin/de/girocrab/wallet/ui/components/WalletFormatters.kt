package de.girocrab.wallet.ui.components

import de.girocrab.wallet.platform.formatCurrency
import de.girocrab.wallet.platform.currencySymbol
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Category
import androidx.compose.material.icons.rounded.CreditCard
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Flight
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LocalCafe
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.QuestionMark
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Restaurant
import androidx.compose.material.icons.rounded.Savings
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.ShoppingBag
import androidx.compose.material.icons.rounded.ShoppingCart
import androidx.compose.material.icons.rounded.ShowChart
import androidx.compose.material.icons.rounded.Subscriptions
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import de.girocrab.wallet.core.Account
import de.girocrab.wallet.core.AccountKind
import de.girocrab.wallet.platform.DatePattern
import de.girocrab.wallet.platform.format
import de.girocrab.wallet.platform.formatNumber
import de.girocrab.wallet.platform.minusDays
import de.girocrab.wallet.platform.today
import de.girocrab.wallet.platform.tr
import kotlin.math.abs
import kotlinx.datetime.LocalDate

fun formatMoney(
    cents: Long,
    currency: String = "EUR",
    privacyMode: Boolean = false,
    showPlus: Boolean = false,
): String {
    if (privacyMode) return "•••• ${currencySymbol(currency) ?: "€"}"
    val formatted = formatCurrency(cents, currency)
    return if (showPlus && cents > 0) "+$formatted" else formatted
}

fun formatShortDate(isoDate: String): String {
    val date = runCatching { LocalDate.parse(isoDate.take(10)) }.getOrNull() ?: return isoDate
    val today = today()
    return when (date) {
        today -> tr("Today", "Heute")
        today.minusDays(1) -> tr("Yesterday", "Gestern")
        else -> date.format(DatePattern("EEE, d MMM"))
    }
}

/** For days that may be years ago, such as trades. */
fun formatDateWithYear(isoDate: String): String {
    val date = runCatching { LocalDate.parse(isoDate.take(10)) }.getOrNull() ?: return isoDate
    return if (date == today()) tr("Today", "Heute") else date.format(DatePattern("d MMM yyyy"))
}

fun parseHexColor(hex: String?, fallback: Color = Color(0xFF00B87C)): Color {
    if (hex.isNullOrBlank()) return fallback
    val cleaned = hex.trim().removePrefix("#")
    return runCatching {
        when (cleaned.length) {
            6 -> Color(0xFF000000 or cleaned.toLong(16))
            8 -> Color(cleaned.toLong(16))
            else -> fallback
        }
    }.getOrDefault(fallback)
}

private val AccountPalette = listOf(
    Color(0xFF00897B),
    Color(0xFF1E88E5),
    Color(0xFF5E35B1),
    Color(0xFFF4511E),
    Color(0xFF00ACC1),
    Color(0xFF43A047),
    Color(0xFFD81B60),
    Color(0xFF3949AB),
)

fun accountTileColor(account: Account, index: Int): Color {
    if (account.colorHex.isNotBlank()) {
        return parseHexColor(account.colorHex, AccountPalette[index % AccountPalette.size])
    }
    return when (account.kind) {
        AccountKind.CASH -> Color(0xFF00A86B)
        AccountKind.CREDIT_CARD -> Color(0xFF3949AB)
        AccountKind.SAVINGS, AccountKind.TIME_DEPOSIT -> Color(0xFF00897B)
        AccountKind.BROKERAGE -> Color(0xFF5E35B1)
        AccountKind.PAYMENT_SERVICE -> Color(0xFF0277BD)
        AccountKind.LOAN -> Color(0xFFD84315)
        else -> AccountPalette[index % AccountPalette.size]
    }
}

fun accountKindIcon(kind: AccountKind): ImageVector = when (kind) {
    AccountKind.CASH -> Icons.Rounded.AccountBalanceWallet
    AccountKind.CREDIT_CARD -> Icons.Rounded.CreditCard
    AccountKind.SAVINGS, AccountKind.TIME_DEPOSIT, AccountKind.BUILDING_SAVINGS -> Icons.Rounded.Savings
    AccountKind.BROKERAGE -> Icons.Rounded.ShowChart
    AccountKind.PAYMENT_SERVICE -> Icons.Rounded.Payments
    AccountKind.LOAN -> Icons.Rounded.ReceiptLong
    else -> Icons.Rounded.AccountBalance
}

fun accountKindLabel(kind: AccountKind): String = when (kind) {
    AccountKind.CHECKING -> tr("Bank account", "Girokonto")
    AccountKind.SAVINGS -> tr("Savings", "Sparkonto")
    AccountKind.TIME_DEPOSIT -> tr("Investments", "Depot")
    AccountKind.BUILDING_SAVINGS -> tr("Building savings", "Bausparvertrag")
    AccountKind.CREDIT_CARD -> tr("Credit card", "Kreditkarte")
    AccountKind.PAYMENT_SERVICE -> tr("Payment service", "Zahlungsdienst")
    AccountKind.BROKERAGE -> tr("Investments", "Depot")
    AccountKind.CASH -> tr("Cash", "Bargeld")
    AccountKind.LOAN -> tr("Loan", "Kredit")
    AccountKind.ORDER -> tr("Orders", "Bestellungen")
}

/**
 * Maps girocrab-core SF Symbols or Material icon names to Material Rounded ImageVectors.
 */
fun categoryIcon(symbol: String?, name: String = ""): ImageVector {
    val s = (symbol ?: "").lowercase()
    val n = name.lowercase()
    return when {
        (s.isBlank() && n.isBlank()) ||
            s.contains("question") ||
            n.contains("uncategoriz") ||
            n.contains("unkategor") ||
            n.contains("ohnekategorie") ||
            n.contains("ohne kategorie") ||
            n.contains("missing") -> Icons.Rounded.QuestionMark
        s.contains("cart") || n.contains("lebensmittel") || n.contains("grocer") || n.contains("supermarkt") -> Icons.Rounded.ShoppingCart
        s.contains("fork") || s.contains("restaurant") || n.contains("restaurant") || n.contains("food") || n.contains("essen") -> Icons.Rounded.Restaurant
        s.contains("cup") || n.contains("café") || n.contains("cafe") || n.contains("coffee") -> Icons.Rounded.LocalCafe
        s.contains("house") || s.contains("home") || n.contains("wohn") || n.contains("miete") || n.contains("rent") -> Icons.Rounded.Home
        s.contains("car") || s.contains("tram") || s.contains("bus") || n.contains("mobil") || n.contains("auto") || n.contains("transport") -> Icons.Rounded.DirectionsCar
        s.contains("bag") || n.contains("shop") || n.contains("kleidung") -> Icons.Rounded.ShoppingBag
        s.contains("bolt") || s.contains("wifi") || n.contains("strom") || n.contains("energie") || n.contains("internet") -> Icons.Rounded.Bolt
        s.contains("airplane") || s.contains("flight") || n.contains("reis") || n.contains("urlaub") || n.contains("travel") -> Icons.Rounded.Flight
        s.contains("heart") || s.contains("cross") || n.contains("gesund") || n.contains("health") || n.contains("apotheke") -> Icons.Rounded.Favorite
        s.contains("shield") || n.contains("versicher") || n.contains("insur") -> Icons.Rounded.Shield
        s.contains("tv") || s.contains("play") || s.contains("subscription") || n.contains("abo") || n.contains("medien") -> Icons.Rounded.Subscriptions
        s.contains("euro") || s.contains("banknote") || s.contains("payment") || n.contains("einkommen") || n.contains("gehalt") || n.contains("income") || n.contains("salary") -> Icons.Rounded.Payments
        s.contains("chart") || s.contains("saving") || n.contains("spar") || n.contains("invest") || n.contains("anlag") -> Icons.Rounded.Savings
        s.contains("arrow") || n.contains("transfer") || n.contains("umbuch") -> Icons.Rounded.SwapHoriz
        else -> Icons.Rounded.Category
    }
}

fun formatCompactAmount(cents: Long, privacyMode: Boolean): String {
    if (privacyMode) return "•••"
    val eur = abs(cents) / 100.0
    val sign = if (cents < 0) "-" else ""
    return when {
        eur >= 1_000_000 -> "${sign}${formatNumber(eur / 1_000_000, 1) + "M"}"
        eur >= 1_000 -> "${sign}${formatNumber(eur / 1_000, 1) + "k"}"
        else -> "${sign}${eur.toInt()}"
    }
}
