package de.girocrab.wallet.model

import uniffi.girocrab_core.BookingDirection
import uniffi.girocrab_core.BookingFilter
import uniffi.girocrab_core.BookingScope
import uniffi.girocrab_core.Category
import uniffi.girocrab_core.CategoryRole
import uniffi.girocrab_core.Vault

data class WalletCategorySeed(
    val name: String,
    val colorHex: String,
    val symbol: String,
    val subcategories: List<Pair<String, String>>, // (name, symbol)
)

/**
 * Default personal finance category & subcategory hierarchy (compatible with Wallet CSV/API imports).
 */
object WalletCategoryCatalog {

    val all: List<WalletCategorySeed> = listOf(
        WalletCategorySeed(
            name = "Food & Drinks",
            colorHex = "#F44336",
            symbol = "restaurant",
            subcategories = listOf(
                "Groceries" to "cart",
                "Restaurant, fast-food" to "restaurant",
                "Bar, cafe" to "cup",
            ),
        ),
        WalletCategorySeed(
            name = "Shopping",
            colorHex = "#29B6F6",
            symbol = "bag",
            subcategories = listOf(
                "Clothes & shoes" to "bag",
                "Health and beauty" to "heart",
                "Drug-store, chemist" to "heart",
                "Home, garden" to "house",
                "Electronics, accessories" to "bolt",
                "Free time" to "tv",
                "Gifts, joy" to "bag",
                "Pets, animals" to "heart",
                "Kids" to "heart",
                "Stationery, tools" to "bag",
                "Jewels, accessories" to "bag",
            ),
        ),
        WalletCategorySeed(
            name = "Housing",
            colorHex = "#FFA726",
            symbol = "house",
            subcategories = listOf(
                "Rent" to "house",
                "Mortgage" to "house",
                "Energy, utilities" to "bolt",
                "Services" to "house",
                "Maintenance, repairs" to "house",
                "Property insurance" to "shield",
            ),
        ),
        WalletCategorySeed(
            name = "Transportation",
            colorHex = "#78909C",
            symbol = "tram",
            subcategories = listOf(
                "Public transport" to "tram",
                "Taxi" to "car",
                "Long distance" to "airplane",
                "Business trips" to "airplane",
            ),
        ),
        WalletCategorySeed(
            name = "Vehicle",
            colorHex = "#AB47BC",
            symbol = "car",
            subcategories = listOf(
                "Fuel" to "car",
                "Parking" to "car",
                "Vehicle maintenance" to "car",
                "Vehicle insurance" to "shield",
                "Leasing" to "car",
                "Rentals" to "car",
            ),
        ),
        WalletCategorySeed(
            name = "Life & Entertainment",
            colorHex = "#66BB6A",
            symbol = "tv",
            subcategories = listOf(
                "Active sport, fitness" to "heart",
                "Culture, sport events" to "tv",
                "Education, development" to "tv",
                "Health care, doctor" to "heart",
                "Hobbies" to "tv",
                "Holiday, trips, hotels" to "airplane",
                "Life events" to "heart",
                "Lottery, gambling" to "tv",
                "TV, Streaming" to "tv",
                "Wellness, beauty" to "heart",
                "Books, audio, subscriptions" to "subscription",
            ),
        ),
        WalletCategorySeed(
            name = "Communication, PC",
            colorHex = "#5C6BC0",
            symbol = "wifi",
            subcategories = listOf(
                "Phone, cell phone" to "wifi",
                "Internet" to "wifi",
                "Software, apps, games" to "wifi",
                "Postal services" to "wifi",
            ),
        ),
        WalletCategorySeed(
            name = "Financial expenses",
            colorHex = "#26A69A",
            symbol = "shield",
            subcategories = listOf(
                "Taxes" to "shield",
                "Insurances" to "shield",
                "Loan, interests" to "shield",
                "Fines" to "shield",
                "Advisory" to "shield",
                "Charges, Fees" to "shield",
                "Child Support" to "shield",
            ),
        ),
        WalletCategorySeed(
            name = "Investments",
            colorHex = "#EC407A",
            symbol = "chart",
            subcategories = listOf(
                "Realty" to "house",
                "Vehicles, chattels" to "car",
                "Financial investments" to "chart",
                "Savings" to "saving",
                "Collections" to "chart",
            ),
        ),
        WalletCategorySeed(
            name = "Income",
            colorHex = "#FFB300",
            symbol = "euro",
            subcategories = listOf(
                "Wage, invoices" to "euro",
                "Interests, dividends" to "chart",
                "Sale" to "euro",
                "Rental income" to "house",
                "Dues & grants" to "euro",
                "Lending, renting" to "euro",
                "Checks, coupons" to "euro",
                "Lottery, gambling" to "euro",
                "Refunds (tax, purchase)" to "euro",
                "Gifts" to "euro",
                "Child Support" to "euro",
            ),
        ),
        WalletCategorySeed(
            name = "Others",
            colorHex = "#9E9E9E",
            symbol = "category",
            subcategories = listOf(
                "Missing" to "category",
            ),
        ),
        WalletCategorySeed(
            name = "Transfer",
            colorHex = "#1E88E5",
            symbol = "arrow.left.arrow.right",
            subcategories = listOf(
                "Transfer, withdraw" to "arrow.left.arrow.right",
            ),
        ),
    )

    /**
     * Ensures every default parent category and subcategory exists in [vault]
     * and that Transfer / Income / Investments have the proper [CategoryRole] so transfers
     * never inflate Income or Expenses.
     */
    fun seedInto(vault: Vault): Int {
        val existing = vault.listCategories(null, null)
        val topByName = existing.filter { it.parentId == null }
            .associateBy { it.editName.lowercase() }
            .toMutableMap()
        val subsByParent = existing.filter { it.parentId != null }
            .groupBy { it.parentId!! }
            .mapValues { (_, list) -> list.map { it.editName.lowercase() }.toMutableSet() }
            .toMutableMap()

        var created = 0
        for (parent in all) {
            val existingParent = topByName[parent.name.lowercase()]
            val parentId = existingParent?.id ?: run {
                val id = vault.createCategory(parent.name, null, parent.symbol, parent.colorHex)
                created++
                id
            }
            val desiredRole = when (parent.name) {
                "Transfer" -> CategoryRole.NEUTRAL
                "Income" -> CategoryRole.INCOME
                "Investments" -> CategoryRole.INVESTMENT
                else -> null
            }
            if (desiredRole != null && existingParent?.role != desiredRole) {
                runCatching { vault.setCategoryRole(parentId, desiredRole) }
            }
            val existingSubs = subsByParent.getOrPut(parentId) { mutableSetOf() }
            for ((subName, subSym) in parent.subcategories) {
                if (existingSubs.add(subName.lowercase())) {
                    val subId = vault.createCategory(subName, parentId, subSym, parent.colorHex)
                    if (desiredRole != null) {
                        runCatching { vault.setCategoryRole(subId, desiredRole) }
                    }
                    created++
                }
            }
        }
        return created
    }

    private fun normalizeCategoryName(raw: String): String =
        raw.lowercase().replace(Regex("[^a-z0-9]+"), " ").trim()

    /**
     * Resolves a Wallet by BudgetBakers leaf category name (e.g. "Software, apps, games")
     * to its full "Parent › Subcategory" path so `girocrab-core` places it directly in the
     * proper nested category on import.
     */
    fun resolveFullPath(rawLeaf: String, isIncome: Boolean): String? {
        val trimmed = rawLeaf.trim()
        if (trimmed.isEmpty() || trimmed.contains('›') || trimmed.contains('\\') || trimmed.contains('/')) {
            return null
        }
        val norm = normalizeCategoryName(trimmed)
        if (norm.isEmpty()) return null
        // Already a top-level parent name
        all.firstOrNull { normalizeCategoryName(it.name) == norm }?.let { return it.name }
        // Match against subcategories (prefer Income parent when isIncome == true for shared names)
        val matches = mutableListOf<Pair<String, String>>()
        for (parent in all) {
            for ((subName, _) in parent.subcategories) {
                if (normalizeCategoryName(subName) == norm) {
                    matches.add(parent.name to subName)
                }
            }
        }
        if (matches.isEmpty()) return null
        val chosen = if (matches.size == 1) {
            matches[0]
        } else if (isIncome) {
            matches.firstOrNull { it.first.equals("Income", ignoreCase = true) } ?: matches[0]
        } else {
            matches.firstOrNull { !it.first.equals("Income", ignoreCase = true) } ?: matches[0]
        }
        return "${chosen.first} › ${chosen.second}"
    }

    /**
     * Pre-processes a Wallet by BudgetBakers CSV export before handing it to `girocrab-core`:
     * - Rewrites leaf subcategory names (e.g. "Software, apps, games") to "Parent › Subcategory"
     * - Rewrites rows with `transfer=true` to the neutral "Transfer" category
     */
    fun splitCsvRecords(text: String): List<String> {
        val records = mutableListOf<String>()
        val sb = StringBuilder()
        var inQuotes = false
        var i = 0
        while (i < text.length) {
            val c = text[i]
            when {
                c == '"' -> {
                    sb.append(c)
                    if (inQuotes && i + 1 < text.length && text[i + 1] == '"') {
                        sb.append('"')
                        i++
                    } else {
                        inQuotes = !inQuotes
                    }
                }
                c == '\r' && !inQuotes -> {
                    if (i + 1 < text.length && text[i + 1] == '\n') i++
                    records.add(sb.toString())
                    sb.clear()
                }
                c == '\n' && !inQuotes -> {
                    records.add(sb.toString())
                    sb.clear()
                }
                else -> sb.append(c)
            }
            i++
        }
        if (sb.isNotEmpty()) records.add(sb.toString())
        return records
    }

    /**
     * If `bytes` is a multi-account CSV (e.g. a full Wallet by BudgetBakers export containing
     * rows for multiple accounts in the `account` / `konto` column), splits it into one valid
     * RFC 4180 CSV per account name. Returns `null` for non-CSV or single-account CSVs.
     */
    fun splitWalletCsvByAccount(bytes: ByteArray, fileName: String): Map<String, ByteArray>? {
        if (!fileName.lowercase().endsWith(".csv")) return null
        val text = runCatching { bytes.toString(Charsets.UTF_8) }.getOrNull() ?: return null
        val hasBom = text.startsWith("\uFEFF")
        val clean = if (hasBom) text.removePrefix("\uFEFF") else text
        val records = splitCsvRecords(clean)
        if (records.size < 2) return null
        val headerLine = records.first()
        val delim = if (headerLine.count { it == ';' } >= headerLine.count { it == ',' }) ';' else ','
        val headers = splitSimpleCsv(headerLine, delim).map { it.trim().lowercase().replace("_", "") }
        val accountIdx = headers.indexOfFirst { it == "account" || it == "konto" }
        if (accountIdx < 0) return null

        val grouped = LinkedHashMap<String, MutableList<String>>()
        for (i in 1 until records.size) {
            val row = records[i]
            if (row.isBlank()) continue
            val cells = splitSimpleCsv(row, delim)
            val accName = cells.getOrNull(accountIdx)?.trim().orEmpty()
            if (accName.isEmpty()) continue
            grouped.getOrPut(accName) { mutableListOf() }.add(row)
        }
        if (grouped.size <= 1) return null

        val result = LinkedHashMap<String, ByteArray>(grouped.size)
        for ((accName, rows) in grouped) {
            val sb = StringBuilder(headerLine.length + rows.sumOf { it.length + 1 } + 8)
            if (hasBom) sb.append('\uFEFF')
            sb.append(headerLine)
            for (r in rows) {
                sb.append('\n').append(r)
            }
            result[accName] = sb.toString().toByteArray(Charsets.UTF_8)
        }
        return result
    }

    fun preprocessWalletCsvIfApplicable(bytes: ByteArray, fileName: String): ByteArray {
        if (!fileName.lowercase().endsWith(".csv")) return bytes
        val text = runCatching { bytes.toString(Charsets.UTF_8) }.getOrNull() ?: return bytes
        val hasBom = text.startsWith("\uFEFF")
        val clean = if (hasBom) text.removePrefix("\uFEFF") else text
        val records = splitCsvRecords(clean)
        if (records.size < 2) return bytes
        val headerLine = records.first()
        val delim = if (headerLine.count { it == ';' } >= headerLine.count { it == ',' }) ';' else ','
        val headers = headerLine.split(delim).map { it.trim().lowercase().replace("_", "") }
        if (!headers.contains("refcurrencyamount") || !headers.contains("paymenttype")) {
            return bytes
        }
        val catIdx = headers.indexOf("category")
        val typeIdx = headers.indexOf("type")
        val transferIdx = headers.indexOf("transfer")
        if (catIdx < 0) return bytes

        val out = StringBuilder(text.length + 1024)
        if (hasBom) out.append('\uFEFF')
        out.append(headerLine)
        for (i in 1 until records.size) {
            val line = records[i]
            out.append('\n')
            if (line.isBlank()) continue
            val cells = splitSimpleCsv(line, delim).toMutableList()
            if (catIdx !in cells.indices) {
                out.append(line)
                continue
            }
            val isTransfer = transferIdx in cells.indices && cells[transferIdx].trim().equals("true", ignoreCase = true)
            val isIncome = typeIdx in cells.indices && cells[typeIdx].trim().equals("income", ignoreCase = true)
            val newCat = when {
                isTransfer -> "Transfer"
                else -> resolveFullPath(cells[catIdx], isIncome)
            }
            if (newCat != null) {
                cells[catIdx] = newCat
                out.append(cells.joinToString(delim.toString()) { cell ->
                    if (cell.contains(delim) || cell.contains('"') || cell.contains('\n') || cell.contains('\r')) {
                        "\"${cell.replace("\"", "\"\"")}\""
                    } else {
                        cell
                    }
                })
            } else {
                out.append(line)
            }
        }
        return out.toString().toByteArray(Charsets.UTF_8)
    }

    private fun splitSimpleCsv(line: String, delim: Char): List<String> {
        val out = mutableListOf<String>()
        val sb = StringBuilder()
        var inQuotes = false
        var i = 0
        while (i < line.length) {
            val c = line[i]
            when {
                c == '"' -> {
                    if (inQuotes && i + 1 < line.length && line[i + 1] == '"') {
                        sb.append('"')
                        i++
                    } else {
                        inQuotes = !inQuotes
                    }
                }
                c == delim && !inQuotes -> {
                    out.add(sb.toString())
                    sb.clear()
                }
                else -> sb.append(c)
            }
            i++
        }
        out.add(sb.toString())
        return out
    }

    /**
     * Wallet by BudgetBakers CSV exports only include the leaf subcategory name (e.g. "Groceries"),
     * not the full "Parent › Subcategory" path. When imported, `girocrab-core` creates stray
     * top-level categories with those leaf names.
     *
     * This idempotent pass:
     * 1. Finds every stray top-level category whose normalized name matches a seeded subcategory.
     * 2. Reassigns all of its bookings to the proper nested subcategory (routing shared names
     *    like "Lottery, gambling" or "Child Support" by sign: positive → Income, negative → Expense).
     * 3. Deletes the duplicate stray top-level category.
     *
     * Returns the number of bookings reassigned.
     */
    fun reconcileImportedCategories(vault: Vault): Int {
        seedInto(vault)
        val allCats = vault.listCategories(null, null)
        val knownParentNorms = all.map { normalizeCategoryName(it.name) }.toSet()
        val incomeParentId = allCats.firstOrNull {
            it.parentId == null && normalizeCategoryName(it.editName) == "income"
        }?.id

        val subTargetsByNorm = mutableMapOf<String, MutableList<Category>>()
        for (cat in allCats) {
            if (cat.parentId != null) {
                val norm = normalizeCategoryName(cat.editName)
                if (norm.isNotEmpty()) {
                    subTargetsByNorm.getOrPut(norm) { mutableListOf() }.add(cat)
                }
            }
        }

        val strayTopLevel = allCats.filter { cat ->
            if (cat.parentId != null) return@filter false
            val norm = normalizeCategoryName(cat.editName)
            norm !in knownParentNorms && norm in subTargetsByNorm
        }
        if (strayTopLevel.isEmpty()) return 0

        var movedCount = 0
        for (stray in strayTopLevel) {
            val targets = subTargetsByNorm[normalizeCategoryName(stray.editName)] ?: continue
            val page = vault.listTransactions(
                BookingFilter(
                    accountIds = emptyList(),
                    categoryId = stray.id,
                    includeSubcategories = false,
                    uncategorizedOnly = false,
                    search = null,
                    dateFrom = null,
                    dateTo = null,
                    limit = 0u,
                    offset = 0u,
                    scope = BookingScope.ALL,
                    merchantKey = null,
                    direction = BookingDirection.ALL,
                    checked = null,
                    wholeDays = false,
                    withBalances = false,
                    respectInTotal = false,
                    excludeArchivedAccounts = false,
                ),
            )
            var failedMoves = 0
            for (b in page.transactions) {
                val target = if (targets.size == 1) {
                    targets[0]
                } else if (b.amountCents > 0L) {
                    targets.firstOrNull { it.parentId == incomeParentId } ?: targets[0]
                } else {
                    targets.firstOrNull { it.parentId != incomeParentId } ?: targets[0]
                }
                val ok = runCatching {
                    vault.setTransactionCategory(b.id, target.id)
                    movedCount++
                }.isSuccess
                if (!ok) failedMoves++
            }
            // Only delete stray category if it has no child subcategories and every booking moved cleanly
            val hasChildren = allCats.any { it.parentId == stray.id }
            if (!hasChildren && failedMoves == 0) {
                runCatching { vault.deleteCategory(stray.id) }
            }
        }
        return movedCount
    }
}
