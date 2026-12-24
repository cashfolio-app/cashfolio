package de.girocrab.wallet.model

import de.girocrab.wallet.core.BookingDirection
import de.girocrab.wallet.core.BookingFilter
import de.girocrab.wallet.core.BookingScope
import de.girocrab.wallet.core.Vault

/** Reads CSV exports of other finance apps and brings their categories in line with [CategoryCatalog]. */
object CsvImport {

    /** Turns a bare subcategory name from an export into "Parent › Subcategory", or null if it is unknown. */
    fun resolveFullPath(rawLeaf: String, isIncome: Boolean): String? {
        val trimmed = rawLeaf.trim()
        if (trimmed.contains('›') || trimmed.contains('\\') || trimmed.contains('/')) return null
        val (top, sub) = CategoryCatalog.forImportedName(trimmed, isIncome) ?: return null
        return if (sub == null) top.name else "${top.name} › ${sub.name}"
    }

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

    /** Splits a CSV with rows of several accounts into one CSV per account name; null if there is only one. */
    fun splitWalletCsvByAccount(bytes: ByteArray, fileName: String): Map<String, ByteArray>? {
        if (!fileName.lowercase().endsWith(".csv")) return null
        val text = runCatching { bytes.decodeToString() }.getOrNull() ?: return null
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
            result[accName] = sb.toString().encodeToByteArray()
        }
        return result
    }

    /** Rewrites categories to full paths and transfers to the neutral category. Other files stay as they are. */
    fun preprocessWalletCsvIfApplicable(bytes: ByteArray, fileName: String): ByteArray {
        if (!fileName.lowercase().endsWith(".csv")) return bytes
        val text = runCatching { bytes.decodeToString() }.getOrNull() ?: return bytes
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
        return out.toString().encodeToByteArray()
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
     * Exports name only the subcategory, so an import can leave stray top-level categories behind.
     * Moves their records to the matching subcategory and removes them. Returns the number of moved records.
     */
    fun reconcileImportedCategories(vault: Vault): Int {
        val allCats = vault.listCategories(null, null)
        val strayTopLevel = allCats.filter { cat ->
            val match = CategoryCatalog.forImportedName(cat.editName, isIncome = false)
            // Only names that other apps export: a top-level category the user made stays where it is
            cat.parentId == null && match?.second?.importNames?.any {
                CategoryCatalog.normalize(it) == CategoryCatalog.normalize(cat.editName)
            } == true
        }
        if (strayTopLevel.isEmpty()) return 0

        var movedCount = 0
        for (stray in strayTopLevel) {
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
                val target = CategoryCatalog.findLocal(allCats - stray, stray.editName, isIncome = b.amountCents > 0L)
                if (target == null) {
                    failedMoves++
                    continue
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
