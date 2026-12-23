package de.girocrab.wallet.model

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import uniffi.girocrab_core.AccountKind
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToLong

data class BbAccount(
    val id: String,
    val name: String,
    val currency: String,
    val colorHex: String?,
    val accountType: String,
    val initialBalanceCents: Long,
    val currentBalanceCents: Long? = null,
    val isInvestmentAccount: Boolean = false,
    val archived: Boolean,
    val excludeFromStats: Boolean,
)

data class BbRecord(
    val id: String,
    val accountId: String,
    val amountCents: Long,
    val currency: String,
    val recordDateIso: String,
    val categoryName: String,
    val note: String,
    val counterparty: String,
    val recordType: String,
    val paymentType: String,
    val isTransfer: Boolean,
    val labels: List<String>,
)

data class BbLabel(
    val id: String,
    val name: String,
    val colorHex: String?,
    val archived: Boolean,
)

data class BbCategory(
    val id: String,
    val name: String,
    val parentId: String?,
    val colorHex: String?,
    val isCustom: Boolean,
)

data class BbBudget(
    val id: String,
    val name: String,
    val period: String,
    val amountCents: Long,
    val currency: String,
    val categoryIds: List<String>,
    val accountIds: List<String>,
    val labelIds: List<String>,
)

/**
 * Direct on-device REST client for Wallet by BudgetBakers.
 * The API token is only kept in memory for the active import call and is NEVER persisted.
 */
object BudgetBakersApiImporter {

    private const val BASE_URL = "https://rest.budgetbakers.com/wallet"
    private const val PAGE_LIMIT = 100
    private const val MAX_RETRIES = 3

    fun mapAccountKind(accountType: String): AccountKind = when (accountType.trim().lowercase().replace(Regex("[\\s_-]+"), "")) {
        "cash" -> AccountKind.CASH
        "saving", "savings", "savingaccount", "bonus", "insurance" -> AccountKind.SAVINGS
        "creditcard" -> AccountKind.CREDIT_CARD
        // girocrab-core's create_offline_account rejects BROKERAGE & LOAN; TIME_DEPOSIT enables
        // CashFolio's offline ETF & Stock portfolio tracker cleanly.
        "investment", "brokerage", "stocks" -> AccountKind.TIME_DEPOSIT
        else -> AccountKind.CHECKING
    }

    internal fun extractNextOffset(json: String): Int? {
        val root = MinimalJson.parse(json) as? Map<*, *> ?: return null
        val nested = (root["pagination"] as? Map<*, *>) ?: (root["meta"] as? Map<*, *>)
        val raw = root["nextOffset"] ?: root["next_offset"] ?: nested?.get("nextOffset") ?: nested?.get("next_offset") ?: return null
        return when (raw) {
            is Number -> raw.toInt()
            is String -> raw.trim().toIntOrNull()
            else -> null
        }
    }

    private fun hasExplicitNullNextOffset(json: String): Boolean {
        val root = MinimalJson.parse(json) as? Map<*, *> ?: return false
        val nested = (root["pagination"] as? Map<*, *>) ?: (root["meta"] as? Map<*, *>)
        return (root.containsKey("nextOffset") && root["nextOffset"] == null) ||
            (root.containsKey("next_offset") && root["next_offset"] == null) ||
            (nested != null && nested.containsKey("nextOffset") && nested["nextOffset"] == null)
    }

    private fun logDebug(msg: String) {
        if (de.girocrab.wallet.BuildConfig.DEBUG) {
            runCatching { android.util.Log.d("BudgetBakersApi", msg) }
        }
    }

    private suspend fun <T> fetchAllPages(
        path: String,
        token: String,
        idOf: (T) -> String,
        parse: (String) -> List<T>,
        extraQuery: String = "",
        optional: Boolean = false,
        onProgress: (Int) -> Unit = {},
    ): List<T> {
        val cleanToken = token.trim()
        if (cleanToken.isEmpty()) {
            if (optional) return emptyList()
            require(false) { "API token is empty" }
        }
        val seenIds = HashSet<String>()
        val all = mutableListOf<T>()
        var offset = 0
        var pages = 0
        while (pages < 500) {
            val suffix = if (extraQuery.isNotEmpty()) "&$extraQuery" else ""
            val url = "$BASE_URL$path?limit=$PAGE_LIMIT&offset=$offset$suffix"
            val body = if (optional) {
                getOptional(url, cleanToken) ?: break
            } else {
                getWithRetry(url, cleanToken)
            }
            val page = parse(body)
            val nextOffset = extractNextOffset(body)
            val explicitEnd = hasExplicitNullNextOffset(body)
            if (pages == 0) {
                val root = MinimalJson.parse(body) as? Map<*, *>
                val rootKeys = root?.keys?.joinToString(",") ?: "array"
                logDebug("$path page0: rootKeys=[$rootKeys] size=${page.size} nextOffset=$nextOffset explicitEnd=$explicitEnd")
            }
            var addedThisPage = 0
            for (item in page) {
                val id = idOf(item)
                if (id.isEmpty() || seenIds.add(id)) {
                    all.add(item)
                    addedThisPage++
                }
            }
            onProgress(all.size)
            pages++
            if (nextOffset != null && nextOffset > offset) {
                offset = nextOffset
            } else if (explicitEnd) {
                break
            } else if (page.isNotEmpty() && addedThisPage > 0) {
                offset += page.size
            } else {
                break
            }
        }
        logDebug("$path done: pages=$pages total=${all.size}")
        return all
    }

    suspend fun fetchAccounts(token: String): List<BbAccount> =
        fetchAllPages("/v1/api/accounts", token, { it.id }, ::parseAccountsJson)

    suspend fun fetchAllRecords(
        token: String,
        onProgress: (Int) -> Unit = {},
    ): List<BbRecord> =
        fetchAllPages(
            path = "/v1/api/records",
            token = token,
            idOf = { it.id },
            parse = ::parseRecordsJson,
            extraQuery = "recordDate=gte.1990-01-01",
            optional = false,
            onProgress = onProgress,
        )

    suspend fun fetchLabels(token: String): List<BbLabel> =
        fetchAllPages("/v1/api/labels", token, { it.id }, ::parseLabelsJson, optional = true)

    suspend fun fetchCategories(token: String): List<BbCategory> =
        fetchAllPages("/v1/api/categories", token, { it.id }, ::parseCategoriesJson, optional = true)

    suspend fun fetchBudgets(token: String): List<BbBudget> =
        fetchAllPages("/v1/api/budgets", token, { it.id }, ::parseBudgetsJson, optional = true)

    private suspend fun getOptional(urlString: String, token: String): String? = withContext(Dispatchers.IO) {
        val conn = (URL(urlString).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 15_000
            readTimeout = 20_000
            setRequestProperty("Authorization", "Bearer $token")
            setRequestProperty("Accept", "application/json")
        }
        try {
            val code = conn.responseCode
            if (code == 404 || code == 204) return@withContext null
            if (code !in 200..299) return@withContext null
            conn.inputStream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }?.takeIf { it.isNotBlank() }
        } catch (_: Exception) {
            null
        } finally {
            conn.disconnect()
        }
    }

    private suspend fun getWithRetry(urlString: String, token: String): String = withContext(Dispatchers.IO) {
        var attempt = 0
        while (true) {
            val conn = (URL(urlString).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 20_000
                readTimeout = 30_000
                setRequestProperty("Authorization", "Bearer $token")
                setRequestProperty("Accept", "application/json")
            }
            try {
                val code = conn.responseCode
                if (code == 429 && attempt < MAX_RETRIES) {
                    val retryAfterSec = conn.getHeaderField("Retry-After")?.trim()?.toLongOrNull()
                    val waitMs = ((retryAfterSec ?: (2L shl attempt)).coerceIn(1L, 30L)) * 1000L
                    attempt++
                    delay(waitMs)
                    continue
                }
                val stream = if (code in 200..299) conn.inputStream else conn.errorStream
                val text = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
                if (code !in 200..299) {
                    val hint = when (code) {
                        401, 403 -> "Invalid or expired API token (HTTP $code). Generate a new token in Wallet Web App → Settings → API."
                        429 -> "BudgetBakers API rate limit reached (HTTP 429). Please wait a moment and try again."
                        else -> "BudgetBakers API error (HTTP $code): ${text.take(180)}"
                    }
                    throw IOException(hint)
                }
                return@withContext text
            } finally {
                conn.disconnect()
            }
        }
        @Suppress("UNREACHABLE_CODE")
        throw IOException("Unexpected retry loop termination")
    }

    /**
     * Pure JSON parser for `/v1/api/accounts` responses.
     * Supports root array or root object wrapping `"accounts"` or `"data"`.
     */
    fun parseAccountsJson(json: String): List<BbAccount> {
        val root = MinimalJson.parse(json) ?: return emptyList()
        val items: List<Any?> = when (root) {
            is List<*> -> root
            is Map<*, *> -> (root["accounts"] as? List<*>) ?: (root["data"] as? List<*>) ?: emptyList()
            else -> emptyList()
        }
        var loggedAccountKeys = false
        return items.mapNotNull { item ->
            val obj = item as? Map<*, *> ?: return@mapNotNull null
            if (!loggedAccountKeys) {
                loggedAccountKeys = true
                logDebug("/v1/api/accounts sampleKeys=[${obj.keys.joinToString(",")}]")
            }
            val id = obj.str("id").ifBlank { return@mapNotNull null }
            val name = obj.str("name").ifBlank { "Wallet Account" }
            val currency = extractCurrency(obj)
            val colorHex = normalizeColorHex(obj.str("color").ifBlank { obj.str("colorHex") })
            val accountType = obj.str("accountType").ifBlank { obj.str("type") }.ifBlank { "General" }
            val initialBalanceCents = extractMoneyCents(obj["initialBalance"])
                ?: extractMoneyCents(obj["initBalance"])
                ?: extractMoneyCents(obj["initial_balance"])
                ?: extractMoneyCents(obj["initAmount"])
                ?: extractMoneyCents(obj["startingBalance"])
                ?: 0L
            val currentBalanceCents = extractMoneyCents(obj["balance"])
            val isInvestmentAccount = obj.bool("isInvestmentAccount") ?: false
            val statusLower = obj.str("status").trim().lowercase()
            val archived = obj.bool("archived")
                ?: obj.bool("archive")
                ?: obj.bool("isArchived")
                ?: obj.bool("closed")
                ?: obj.bool("isClosed")
                ?: (statusLower == "archived" || statusLower == "closed" || statusLower == "inactive")
            val excludeFromStats = obj.bool("excludeFromStats")
                ?: obj.bool("exclude_from_stats")
                ?: obj.bool("excluded")
                ?: (obj.bool("includeInStats") == false)
                ?: false

            BbAccount(
                id = id,
                name = name,
                currency = currency,
                colorHex = colorHex,
                accountType = accountType,
                initialBalanceCents = initialBalanceCents,
                currentBalanceCents = currentBalanceCents,
                isInvestmentAccount = isInvestmentAccount,
                archived = archived,
                excludeFromStats = excludeFromStats,
            )
        }
    }

    /**
     * Pure JSON parser for `/v1/api/records` responses.
     * Supports root array or root object wrapping `"records"` or `"data"`.
     */
    fun parseRecordsJson(json: String): List<BbRecord> {
        val root = MinimalJson.parse(json) ?: return emptyList()
        val items: List<Any?> = when (root) {
            is List<*> -> root
            is Map<*, *> -> (root["records"] as? List<*>) ?: (root["data"] as? List<*>) ?: emptyList()
            else -> emptyList()
        }
        return items.mapNotNull { item ->
            val obj = item as? Map<*, *> ?: return@mapNotNull null
            val id = obj.str("id")
            val accountId = obj.str("accountId").ifBlank {
                (obj["account"] as? Map<*, *>)?.str("id").orEmpty()
            }
            val amountRaw = obj["amount"]
            val amountCents = extractMoneyCents(amountRaw) ?: 0L
            val currency = when (amountRaw) {
                is Map<*, *> -> amountRaw.str("currencyCode").ifBlank { amountRaw.str("currency") }
                else -> ""
            }.ifBlank { extractCurrency(obj) }

            val recordDateIso = obj.str("recordDate").ifBlank { obj.str("date") }
            val categoryName = when (val cat = obj["category"]) {
                is Map<*, *> -> cat.str("name")
                is String -> cat
                else -> ""
            }.ifBlank { obj.str("categoryName") }

            val note = obj.str("note")
            val counterparty = when (val cp = obj["counterParty"] ?: obj["counterparty"] ?: obj["payee"]) {
                is Map<*, *> -> cp.str("name")
                is String -> cp
                else -> ""
            }
            val rawType = obj.str("recordType").ifBlank { obj.str("type") }.trim().lowercase()
            val isTransfer = (obj.bool("transfer") ?: obj.bool("isTransfer") ?: false) ||
                rawType == "transfer"
            val recordType = when {
                rawType.isNotEmpty() -> rawType
                isTransfer -> "transfer"
                amountCents < 0L -> "expense"
                else -> "income"
            }
            val paymentType = obj.str("paymentType").ifBlank { obj.str("payment_type") }.ifBlank { "Transfer" }

            val labels = when (val rawLabels = obj["labels"]) {
                is List<*> -> rawLabels.mapNotNull { lbl ->
                    when (lbl) {
                        is String -> lbl.trim().takeIf { it.isNotEmpty() }
                        is Map<*, *> -> lbl.str("name").trim().takeIf { it.isNotEmpty() }
                        else -> null
                    }
                }
                else -> emptyList()
            }

            BbRecord(
                id = id,
                accountId = accountId,
                amountCents = amountCents,
                currency = currency,
                recordDateIso = recordDateIso,
                categoryName = categoryName,
                note = note,
                counterparty = counterparty,
                recordType = recordType,
                paymentType = paymentType,
                isTransfer = isTransfer,
                labels = labels,
            )
        }
    }

    /**
     * Pure JSON parser for `/v1/api/labels` responses.
     * Supports root array or root object wrapping `"labels"` or `"data"`.
     */
    fun parseLabelsJson(json: String): List<BbLabel> {
        val root = MinimalJson.parse(json) ?: return emptyList()
        val items: List<Any?> = when (root) {
            is List<*> -> root
            is Map<*, *> -> (root["labels"] as? List<*>) ?: (root["data"] as? List<*>) ?: emptyList()
            else -> emptyList()
        }
        return items.mapNotNull { item ->
            val obj = item as? Map<*, *> ?: return@mapNotNull null
            val name = obj.str("name").trim()
            if (name.isEmpty()) return@mapNotNull null
            val id = obj.str("id").ifBlank { name }
            val colorHex = normalizeColorHex(obj.str("color").ifBlank { obj.str("colorHex") })
            val archived = obj.bool("archived") ?: obj.bool("isArchived") ?: false
            BbLabel(
                id = id,
                name = name,
                colorHex = colorHex,
                archived = archived,
            )
        }
    }

    /**
     * Pure JSON parser for `/v1/api/categories` responses.
     * Supports root array or root object wrapping `"categories"` or `"data"`.
     */
    fun parseCategoriesJson(json: String): List<BbCategory> {
        val root = MinimalJson.parse(json) ?: return emptyList()
        val items: List<Any?> = when (root) {
            is List<*> -> root
            is Map<*, *> -> (root["categories"] as? List<*>) ?: (root["data"] as? List<*>) ?: emptyList()
            else -> emptyList()
        }
        return items.mapNotNull { item ->
            val obj = item as? Map<*, *> ?: return@mapNotNull null
            val name = obj.str("name").trim()
            if (name.isEmpty()) return@mapNotNull null
            val id = obj.str("id").ifBlank { name }
            val parentId = obj.str("parentId").ifBlank {
                (obj["parent"] as? Map<*, *>)?.str("id").orEmpty()
            }.trim().ifEmpty { null }
            val colorHex = normalizeColorHex(obj.str("color").ifBlank { obj.str("colorHex") })
            val isCustom = obj.bool("custom") ?: obj.bool("isCustom") ?: false
            BbCategory(
                id = id,
                name = name,
                parentId = parentId,
                colorHex = colorHex,
                isCustom = isCustom,
            )
        }
    }

    /**
     * Pure JSON parser for `/v1/api/budgets` responses.
     * Supports root array or root object wrapping `"budgets"` or `"data"`.
     */
    fun parseBudgetsJson(json: String): List<BbBudget> {
        val root = MinimalJson.parse(json) ?: return emptyList()
        val items: List<Any?> = when (root) {
            is List<*> -> root
            is Map<*, *> -> (root["budgets"] as? List<*>) ?: (root["data"] as? List<*>) ?: emptyList()
            else -> emptyList()
        }
        return items.mapNotNull { item ->
            val obj = item as? Map<*, *> ?: return@mapNotNull null
            val name = obj.str("name").trim()
            if (name.isEmpty()) return@mapNotNull null
            val id = obj.str("id").ifBlank { name }
            val rawPeriod = obj.str("period")
                .ifBlank { obj.str("interval") }
                .ifBlank { obj.str("recurrence") }
            val period = normalizeBudgetPeriod(rawPeriod)
            val amountRaw = obj["amount"] ?: obj["limit"] ?: obj["budgetAmount"]
            val amountCents = abs(extractMoneyCents(amountRaw) ?: 0L)
            val currency = when (amountRaw) {
                is Map<*, *> -> amountRaw.str("currencyCode").ifBlank { amountRaw.str("currency") }
                else -> ""
            }.ifBlank { extractCurrency(obj) }
            val categoryIds = extractIdList(obj["categoryIds"] ?: obj["categories"])
            val accountIds = extractIdList(obj["accountIds"] ?: obj["accounts"])
            val labelIds = extractIdList(obj["labelIds"] ?: obj["labels"])
            BbBudget(
                id = id,
                name = name,
                period = period,
                amountCents = amountCents,
                currency = currency,
                categoryIds = categoryIds,
                accountIds = accountIds,
                labelIds = labelIds,
            )
        }
    }

    private fun normalizeColorHex(raw: String): String? {
        val trimmed = raw.trim()
        return when {
            trimmed.isEmpty() -> null
            trimmed.startsWith("#") -> trimmed
            trimmed.length == 6 && trimmed.all { it.isDigit() || it.lowercaseChar() in 'a'..'f' } -> "#$trimmed"
            else -> trimmed
        }
    }

    private fun normalizeBudgetPeriod(raw: String): String {
        val norm = raw.trim().lowercase()
        return when {
            norm.startsWith("week") -> "WEEKLY"
            norm.startsWith("year") || norm.startsWith("annual") -> "YEARLY"
            else -> "MONTHLY"
        }
    }

    private fun extractIdList(raw: Any?): List<String> {
        val list = raw as? List<*> ?: return emptyList()
        return list.mapNotNull { entry ->
            when (entry) {
                is String -> entry.trim().takeIf { it.isNotEmpty() }
                is Number -> entry.toString()
                is Map<*, *> -> entry.str("id").trim().takeIf { it.isNotEmpty() }
                else -> null
            }
        }.distinct()
    }

    /**
     * Generates RFC 4180 semicolon-separated Wallet CSV compatible with
     * [WalletCategoryCatalog.preprocessWalletCsvIfApplicable] and `Vault.importMoneymoneyData`.
     */
    fun recordsToWalletCsv(accountName: String, records: List<BbRecord>): ByteArray {
        val sb = StringBuilder(records.size * 128 + 128)
        sb.append("account;category;currency;amount;ref_currency_amount;type;payment_type;note;date;transfer;payee;labels")
        for (r in records) {
            sb.append('\n')
            val isExpense = r.amountCents < 0L || r.recordType.equals("expense", ignoreCase = true)
            val typeStr = if (isExpense) "Expense" else "Income"
            val absAmountStr = String.format(Locale.US, "%.2f", abs(r.amountCents) / 100.0)
            val category = if (r.isTransfer) "Transfer, withdraw" else r.categoryName
            val labelsStr = r.labels.joinToString(", ")
            val cols = listOf(
                accountName,
                category,
                r.currency.ifBlank { "EUR" },
                absAmountStr,
                absAmountStr,
                typeStr,
                r.paymentType.ifBlank { "Transfer" },
                r.note,
                r.recordDateIso,
                if (r.isTransfer) "true" else "false",
                r.counterparty,
                labelsStr,
            )
            sb.append(cols.joinToString(";") { escapeCsvCell(it) })
        }
        return sb.toString().toByteArray(Charsets.UTF_8)
    }

    private fun escapeCsvCell(value: String): String {
        return if (value.contains(';') || value.contains('"') || value.contains('\n') || value.contains('\r')) {
            "\"${value.replace("\"", "\"\"")}\""
        } else {
            value
        }
    }

    private fun extractCurrency(obj: Map<*, *>): String {
        val direct = obj["currency"] ?: obj["currencyCode"]
        return when (direct) {
            is String -> direct.trim()
            is Map<*, *> -> direct.str("code").ifBlank { direct.str("currencyCode") }.trim()
            else -> ""
        }.ifBlank { "EUR" }.uppercase(Locale.US)
    }

    private fun extractMoneyCents(raw: Any?): Long? {
        return when (raw) {
            is Number -> (raw.toDouble() * 100.0).roundToLong()
            is String -> raw.trim().replace(',', '.').toDoubleOrNull()?.let { (it * 100.0).roundToLong() }
            is Map<*, *> -> extractMoneyCents(raw["value"] ?: raw["amount"])
            else -> null
        }
    }

    private fun Map<*, *>.str(key: String): String = when (val v = this[key]) {
        is String -> v
        is Number -> v.toString()
        else -> ""
    }

    private fun Map<*, *>.bool(key: String): Boolean? = when (val v = this[key]) {
        is Boolean -> v
        is String -> when (v.trim().lowercase()) {
            "true", "1" -> true
            "false", "0" -> false
            else -> null
        }
        is Number -> v.toInt() != 0
        else -> null
    }

    /**
     * Minimal RFC 8259 JSON parser with zero external/Android-framework dependencies,
     * ensuring pure JVM unit tests work identically to Android runtime.
     */
    private object MinimalJson {
        fun parse(input: String): Any? {
            val p = Parser(input)
            val v = p.parseValue()
            return v
        }

        private class Parser(private val s: String) {
            private var pos = 0

            fun parseValue(): Any? {
                skipWhitespace()
                if (pos >= s.length) return null
                return when (s[pos]) {
                    '{' -> parseObject()
                    '[' -> parseArray()
                    '"' -> parseString()
                    't' -> parseLiteral("true", true)
                    'f' -> parseLiteral("false", false)
                    'n' -> parseLiteral("null", null)
                    '-', in '0'..'9' -> parseNumber()
                    else -> throw IllegalArgumentException("Unexpected JSON char '${s[pos]}' at $pos")
                }
            }

            private fun parseObject(): Map<String, Any?> {
                pos++ // '{'
                val map = LinkedHashMap<String, Any?>()
                skipWhitespace()
                if (pos < s.length && s[pos] == '}') {
                    pos++
                    return map
                }
                while (pos < s.length) {
                    skipWhitespace()
                    if (pos >= s.length || s[pos] != '"') {
                        throw IllegalArgumentException("Expected string key at $pos")
                    }
                    val key = parseString()
                    skipWhitespace()
                    if (pos >= s.length || s[pos] != ':') {
                        throw IllegalArgumentException("Expected ':' at $pos")
                    }
                    pos++
                    val value = parseValue()
                    map[key] = value
                    skipWhitespace()
                    if (pos < s.length && s[pos] == ',') {
                        pos++
                        continue
                    }
                    if (pos < s.length && s[pos] == '}') {
                        pos++
                        return map
                    }
                    throw IllegalArgumentException("Expected ',' or '}' at $pos")
                }
                throw IllegalArgumentException("Unterminated JSON object")
            }

            private fun parseArray(): List<Any?> {
                pos++ // '['
                val list = ArrayList<Any?>()
                skipWhitespace()
                if (pos < s.length && s[pos] == ']') {
                    pos++
                    return list
                }
                while (pos < s.length) {
                    list.add(parseValue())
                    skipWhitespace()
                    if (pos < s.length && s[pos] == ',') {
                        pos++
                        continue
                    }
                    if (pos < s.length && s[pos] == ']') {
                        pos++
                        return list
                    }
                    throw IllegalArgumentException("Expected ',' or ']' at $pos")
                }
                throw IllegalArgumentException("Unterminated JSON array")
            }

            private fun parseString(): String {
                pos++ // '"'
                val sb = StringBuilder()
                while (pos < s.length) {
                    val c = s[pos++]
                    when (c) {
                        '"' -> return sb.toString()
                        '\\' -> {
                            if (pos >= s.length) throw IllegalArgumentException("Unterminated escape")
                            when (val esc = s[pos++]) {
                                '"', '\\', '/' -> sb.append(esc)
                                'b' -> sb.append('\b')
                                'f' -> sb.append('\u000C')
                                'n' -> sb.append('\n')
                                'r' -> sb.append('\r')
                                't' -> sb.append('\t')
                                'u' -> {
                                    if (pos + 4 > s.length) throw IllegalArgumentException("Invalid unicode escape")
                                    val hex = s.substring(pos, pos + 4)
                                    pos += 4
                                    sb.append(hex.toInt(16).toChar())
                                }
                                else -> sb.append(esc)
                            }
                        }
                        else -> sb.append(c)
                    }
                }
                throw IllegalArgumentException("Unterminated JSON string")
            }

            private fun parseNumber(): Number {
                val start = pos
                if (pos < s.length && s[pos] == '-') pos++
                while (pos < s.length && s[pos].isDigit()) pos++
                var isFloat = false
                if (pos < s.length && s[pos] == '.') {
                    isFloat = true
                    pos++
                    while (pos < s.length && s[pos].isDigit()) pos++
                }
                if (pos < s.length && (s[pos] == 'e' || s[pos] == 'E')) {
                    isFloat = true
                    pos++
                    if (pos < s.length && (s[pos] == '+' || s[pos] == '-')) pos++
                    while (pos < s.length && s[pos].isDigit()) pos++
                }
                val raw = s.substring(start, pos)
                return if (isFloat) raw.toDouble() else raw.toLongOrNull() ?: raw.toDouble()
            }

            private fun parseLiteral(expected: String, value: Any?): Any? {
                if (s.startsWith(expected, pos)) {
                    pos += expected.length
                    return value
                }
                throw IllegalArgumentException("Expected '$expected' at $pos")
            }

            private fun skipWhitespace() {
                while (pos < s.length && s[pos] <= ' ') pos++
            }
        }
    }
}
