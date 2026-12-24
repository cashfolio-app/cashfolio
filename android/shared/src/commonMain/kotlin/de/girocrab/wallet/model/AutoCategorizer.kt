package de.girocrab.wallet.model

import de.girocrab.wallet.platform.putIfMissing
import de.girocrab.wallet.core.Booking
import de.girocrab.wallet.core.Category
import de.girocrab.wallet.core.CategoryRole

/**
 * 100% on-device, privacy-first intelligent auto-categorizer:
 * 1. Learns from the user's own categorized transaction history:
 *    - Exact counterparty IBAN match (strongest signal)
 *    - Normalized payee/merchant name match
 *    - Merchant prefix/token match (e.g. "REWE Markt 4123" -> past "REWE" bookings)
 * 2. Falls back to a built-in German + English merchant & SEPA keyword dictionary
 *    mapped directly to the user's categories.
 *
 * Auto-categorized transactions are intentionally left `checked = false` so the user
 * can swipe to confirm or tap the category icon to override.
 */
object AutoCategorizer {

    private val NON_ALNUM_RE = Regex("[^a-z0-9äöüß\\s]")
    private val DIGIT_TOKEN_RE = Regex("\\b\\d+\\b")
    private val MULTI_SPACE_RE = Regex("\\s+")

    private val STOP_WORDS = setOf(
        "gmbh", "ag", "kg", "ohg", "ug", "se", "co", "inc", "ltd", "llc", "bv", "nv", "sarl",
        "sagt", "danke", "markt", "filiale", "berlin", "muenchen", "münchen", "hamburg",
        "koeln", "köln", "frankfurt", "stuttgart", "karlsruhe", "deutschland", "germany",
        "europe", "eu", "paypal", "sumup", "zettle", "klarna", "stripe", "visa", "mastercard",
    )

    internal fun normalizePayee(raw: String): String {
        val lower = raw.lowercase()
            .replace(NON_ALNUM_RE, " ")
            .replace(DIGIT_TOKEN_RE, " ")
            .replace(MULTI_SPACE_RE, " ")
            .trim()
        if (lower.isBlank()) return ""
        val tokens = lower.split(' ').filter { it.length >= 2 && it !in STOP_WORDS }
        return tokens.take(3).joinToString(" ")
    }

    internal fun firstSignificantToken(raw: String): String =
        normalizePayee(raw).substringBefore(' ').takeIf { it.length >= 3 }.orEmpty()

    /**
     * Predicts a `categoryId` for each uncategorized booking in `targets`,
     * using `history` (already categorized bookings) and `categories`.
     * Returns `Map<bookingId, suggestedCategoryId>`.
     */
    fun suggestCategories(
        targets: List<Booking>,
        history: List<Booking>,
        categories: List<Category>,
    ): Map<Long, Long> {
        if (targets.isEmpty() || categories.isEmpty()) return emptyMap()
        val catById = categories.associateBy { it.id }
        val neutralIds = categories
            .filter {
                it.role == CategoryRole.NEUTRAL ||
                    it.editName.equals("Transfer", ignoreCase = true) ||
                    it.editName.equals("Transfer, withdraw", ignoreCase = true)
            }
            .map { it.id }
            .toSet()

        // Index user's own categorized history (split by expense vs income sign)
        // Key -> Map<categoryId, count>
        val byIban = mutableMapOf<Pair<String, Boolean>, MutableMap<Long, Int>>()
        val byPayee = mutableMapOf<Pair<String, Boolean>, MutableMap<Long, Int>>()
        val byToken = mutableMapOf<Pair<String, Boolean>, MutableMap<Long, Int>>()

        for (h in history) {
            val cid = h.categoryId ?: continue
            if (cid in neutralIds || catById[cid] == null) continue
            val isIncome = h.amountCents > 0L

            val iban = h.counterpartyIban.trim().uppercase()
            if (iban.length >= 12) {
                val m = byIban.getOrPut(iban to isIncome) { mutableMapOf() }
                m[cid] = (m[cid] ?: 0) + 1
            }

            val rawName = h.merchantName.ifBlank { h.counterparty }
            val norm = normalizePayee(rawName)
            if (norm.length >= 3) {
                val m = byPayee.getOrPut(norm to isIncome) { mutableMapOf() }
                m[cid] = (m[cid] ?: 0) + 1
            }

            val tok = firstSignificantToken(rawName)
            if (tok.length >= 4) {
                val m = byToken.getOrPut(tok to isIncome) { mutableMapOf() }
                m[cid] = (m[cid] ?: 0) + 1
            }
        }

        fun topWinner(counts: Map<Long, Int>?, minShare: Double = 0.55): Long? {
            if (counts.isNullOrEmpty()) return null
            val total = counts.values.sum()
            val best = counts.maxByOrNull { it.value } ?: return null
            return if (best.value.toDouble() / total.toDouble() >= minShare) best.key else null
        }

        // Pre-index category lookup by normalized leaf name
        val catByLeaf = mutableMapOf<String, Long>()
        for (c in categories) {
            if (c.id in neutralIds) continue
            val key = c.editName.ifBlank { c.name }.trim().lowercase()
            catByLeaf.putIfMissing(key, c.id)
        }

        fun findCategory(vararg candidateNames: String): Long? {
            for (name in candidateNames) {
                val k = name.lowercase()
                catByLeaf[k]?.let { return it }
                categories.firstOrNull {
                    it.id !in neutralIds && it.editName.ifBlank { it.name }.lowercase().contains(k)
                }?.let { return it.id }
            }
            return null
        }

        val suggestions = mutableMapOf<Long, Long>()
        for (b in targets) {
            if (b.checked || b.categoryId != null || b.splitCount > 0u) continue
            if (b.counterparty.startsWith("Transfer → ") || b.counterparty.startsWith("Transfer ← ")) continue
            val isIncome = b.amountCents > 0L

            // 1. Exact IBAN history match
            val iban = b.counterpartyIban.trim().uppercase()
            if (iban.length >= 12) {
                val cid = topWinner(byIban[iban to isIncome], minShare = 0.5)
                if (cid != null) {
                    suggestions[b.id] = cid
                    continue
                }
            }

            // 2. Normalized payee history match
            val rawName = b.merchantName.ifBlank { b.counterparty }
            val norm = normalizePayee(rawName)
            if (norm.length >= 3) {
                val cid = topWinner(byPayee[norm to isIncome], minShare = 0.5)
                if (cid != null) {
                    suggestions[b.id] = cid
                    continue
                }
            }

            // 3. First significant merchant token match (requires >= 2 historical hits & 70% agreement)
            val tok = firstSignificantToken(rawName)
            if (tok.length >= 4) {
                val counts = byToken[tok to isIncome]
                if (counts != null && counts.values.sum() >= 2) {
                    val cid = topWinner(counts, minShare = 0.70)
                    if (cid != null) {
                        suggestions[b.id] = cid
                        continue
                    }
                }
            }

            // 4. Built-in German + English merchant & SEPA keyword dictionary
            val haystack = "${b.merchantName} ${b.counterparty} ${b.purpose}".lowercase()
            val matchedCat = matchKeywordCategory(haystack, isIncome, ::findCategory)
            if (matchedCat != null) {
                suggestions[b.id] = matchedCat
            }
        }
        return suggestions
    }

    private fun matchKeywordCategory(
        text: String,
        isIncome: Boolean,
        findCategory: (Array<out String>) -> Long?,
    ): Long? {
        if (isIncome) {
            return when {
                containsAny(text, "gehalt", "lohn", "entgelt", "salary", "payroll", "bezüge", "vergütung") ->
                    findCategory(arrayOf("wage, invoices", "salary", "income"))
                containsAny(text, "dividende", "zinsen", "ausschüttung", "interest", "dividend", "cashback") ->
                    findCategory(arrayOf("interests, dividends", "income"))
                containsAny(text, "erstattung", "rückzahlung", "refund", "rückerstattung", "steuerrückzahlung") ->
                    findCategory(arrayOf("refunds", "income"))
                else -> null
            }
        }

        return when {
            containsAny(text, "rewe", "edeka", "aldi", "lidl", "penny", "netto", "kaufland", "tegut", "alnatura", "denns", "biomarkt", "supermarkt", "flink", "picnic") ->
                findCategory(arrayOf("groceries", "food & drinks"))
            containsAny(text, "dm-drogerie", "dm drogerie", "rossmann", "müller drogerie", "budni", "drogerie") ->
                findCategory(arrayOf("drug-store, chemist", "groceries"))
            containsAny(text, "apotheke", "pharmacy", "arzt", "zahnarzt", "klinik", "krankenhaus", "doctor", "praxis") ->
                findCategory(arrayOf("health care, doctor", "health"))
            containsAny(text, "bäckerei", "baeckerei", "bakery", "starbucks", "coffee", "café", "cafe", "kaffee", "bar ", "pub ", "kneipe") ->
                findCategory(arrayOf("bar, cafe", "restaurant, fast-food"))
            containsAny(text, "lieferando", "wolt", "uber eats", "mcdonald", "burger king", "subway", "nordsee", "dean&david", "vapiano", "l'osteria", "pizzeria", "döner", "sushi", "restaurant", "bistro", "mensa", "kantine") ->
                findCategory(arrayOf("restaurant, fast-food", "food & drinks"))
            containsAny(text, "aral", "shell", "esso", "totalenergies", "jet tankstelle", "hem ", "tankstelle", "tankpool", "ionity", "enbw mobility", "fastned", "supercharger") ->
                findCategory(arrayOf("fuel", "vehicle"))
            containsAny(text, "db vertrieb", "deutsche bahn", "db fernverkehr", "kvv", "bvg", "mvv", "hvv", "vvs", "vgn", "rmv", "deutschlandticket", "flixbus", "uber trip", "bolt", "tier ", "lime ", "nextbike") ->
                findCategory(arrayOf("public transport", "transportation"))
            containsAny(text, "lufthansa", "ryanair", "easyjet", "eurowings", "booking.com", "airbnb", "hotel", "hostel", "expedia") ->
                findCategory(arrayOf("holiday, trips, hotels", "life & entertainment"))
            containsAny(text, "miete", "kaltmiete", "warmmiete", "hausverwaltung", "wohnung", "nebenkosten") ->
                findCategory(arrayOf("rent", "housing"))
            containsAny(text, "stadtwerke", "strom", "gas", "vattenfall", "e.on", "enbw", "tibber", "octopus energy", "rundfunk", "ard zdf", "gez") ->
                findCategory(arrayOf("energy, utilities", "housing"))
            containsAny(text, "telekom", "vodafone", "o2 ", "telefonica", "1&1", "congstar", "fraenk", "sim.de", "drillisch") ->
                findCategory(arrayOf("phone, mobile phone", "internet", "communication, pc"))
            containsAny(text, "gitlab", "github", "openai", "chatgpt", "claude", "anthropic", "spotify", "netflix", "disney+", "amazon prime", "apple.com/bill", "google play", "google one", "icloud", "steam", "playstation", "nintendo", "dropbox", "notion", "1password") ->
                findCategory(arrayOf("software, apps, games", "communication, pc"))
            containsAny(text, "versicherung", "allianz", "huk-coburg", "huk24", "baloise", "axa ", "ergo ", "debeka", "techniker krankenkasse", "aok ", "barmer", "dak ", "haftpflicht", "hausrat", "berufsunfähigkeit") ->
                findCategory(arrayOf("insurances", "financial expenses"))
            containsAny(text, "finanzamt", "steuer", "kfz-steuer", "grundsteuer") ->
                findCategory(arrayOf("taxes", "financial expenses"))
            containsAny(text, "ikea", "obi ", "bauhaus", "hornbach", "toom ", "hagebau", "roller", "poco ", "dehner") ->
                findCategory(arrayOf("home, garden", "housing"))
            containsAny(text, "zalando", "h&m", "zara", "uniqlo", "nike", "adidas", "about you", "c&a", "peek & cloppenburg", "decathlon") ->
                findCategory(arrayOf("clothes & shoes", "shopping"))
            containsAny(text, "mediamarkt", "saturn", "cyberport", "notebooksbilliger", "alternate", "mindfactory", "apple store") ->
                findCategory(arrayOf("electronics, accessories", "shopping"))
            containsAny(text, "amazon", "amzn", "ebay", "etsy", "otto ") ->
                findCategory(arrayOf("shopping"))
            containsAny(text, "fitx", "mcfit", "john reed", "urban sports", "fitness", "gym", "bouldern", "schwimmbad") ->
                findCategory(arrayOf("active sport, fitness", "life & entertainment"))
            containsAny(text, "thalia", "hugendubel", "audible", "kindle", "kino", "cinemaxx", "cinestar", "eventim") ->
                findCategory(arrayOf("books, audio, subscriptions", "culture, sport events", "life & entertainment"))
            containsAny(text, "kontoführung", "entgeltabrechnung", "jahresgebühr", "kartengebühr", "gebühr") ->
                findCategory(arrayOf("charges, fees", "financial expenses"))
            else -> null
        }
    }

    private fun containsAny(text: String, vararg needles: String): Boolean =
        needles.any { text.contains(it) }
}
