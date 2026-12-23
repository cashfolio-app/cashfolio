package de.girocrab.wallet.investments

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import kotlin.math.roundToLong

data class TrackedPosition(
    val id: String,
    val accountId: Long,
    val symbol: String, // e.g. "EUNL.DE", "VWCE.DE", "AAPL"
    val isin: String = "",
    val name: String,
    val shares: Double,
    val avgBuyPriceCents: Long, // per share in account currency (EUR)
    val lastPriceCents: Long, // per share in native `currency`
    val previousCloseCents: Long = 0L,
    val currency: String = "EUR",
    val fxRateToEur: Double = 1.0, // native currency -> EUR multiplier
    val purchaseDate: String = "",
    val updatedUnix: Long = 0L,
) {
    val lastPriceEurCents: Long get() = (lastPriceCents * fxRateToEur).roundToLong()
    val marketValueCents: Long get() = (shares * lastPriceCents * fxRateToEur).roundToLong()
    val nativeMarketValueCents: Long get() = (shares * lastPriceCents).roundToLong()
    val costBasisCents: Long get() = (shares * avgBuyPriceCents).roundToLong()
    val gainLossCents: Long get() = marketValueCents - costBasisCents
    val gainLossPercent: Double
        get() = if (costBasisCents > 0L) (gainLossCents.toDouble() / costBasisCents.toDouble()) * 100.0 else 0.0
    val dayChangePercent: Double
        get() = if (previousCloseCents > 0L && lastPriceCents > 0L) {
            ((lastPriceCents - previousCloseCents).toDouble() / previousCloseCents.toDouble()) * 100.0
        } else {
            0.0
        }
}

data class SecuritySearchHit(
    val symbol: String,
    val name: String,
    val exchange: String,
    val quoteType: String,
)

data class LiveQuote(
    val symbol: String,
    val priceCents: Long,
    val previousCloseCents: Long,
    val currency: String,
    val fxRateToEur: Double,
    val updatedUnix: Long,
) {
    val priceEurCents: Long get() = (priceCents * fxRateToEur).roundToLong()
}

data class PortfolioTrade(
    val id: String,
    val accountId: Long,
    val symbol: String,
    val isin: String = "",
    val name: String,
    val isBuy: Boolean,
    val shares: Double,
    val totalCents: Long,
    val dateIso: String,
    val bookingId: Long? = null,
)

data class CsvPortfolioTrade(
    val dateIso: String,
    val isBuy: Boolean,
    val isin: String,
    val symbol: String,
    val name: String,
    val shares: Double,
    val priceEurCents: Long,
    val totalEurCents: Long? = null,
    val feesEurCents: Long,
)

object PortfolioTracker {

    private const val USER_AGENT = "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36"

    fun encodePositions(list: List<TrackedPosition>): String {
        val arr = JSONArray()
        for (p in list) {
            arr.put(
                JSONObject().apply {
                    put("id", p.id)
                    put("accountId", p.accountId)
                    put("symbol", p.symbol)
                    put("isin", p.isin)
                    put("name", p.name)
                    put("shares", p.shares)
                    put("avgBuyPriceCents", p.avgBuyPriceCents)
                    put("lastPriceCents", p.lastPriceCents)
                    put("previousCloseCents", p.previousCloseCents)
                    put("currency", p.currency)
                    put("fxRateToEur", p.fxRateToEur)
                    put("purchaseDate", p.purchaseDate)
                    put("updatedUnix", p.updatedUnix)
                },
            )
        }
        return arr.toString()
    }

    fun encodeTrades(list: List<PortfolioTrade>): String {
        val arr = JSONArray()
        for (t in list) {
            arr.put(
                JSONObject().apply {
                    put("id", t.id)
                    put("accountId", t.accountId)
                    put("symbol", t.symbol)
                    put("isin", t.isin)
                    put("name", t.name)
                    put("isBuy", t.isBuy)
                    put("shares", t.shares)
                    put("totalCents", t.totalCents)
                    put("dateIso", t.dateIso)
                    if (t.bookingId != null) put("bookingId", t.bookingId)
                },
            )
        }
        return arr.toString()
    }

    fun decodeTrades(json: String?): List<PortfolioTrade> {
        if (json.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(json)
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                PortfolioTrade(
                    id = o.optString("id"),
                    accountId = o.optLong("accountId"),
                    symbol = o.optString("symbol"),
                    isin = o.optString("isin"),
                    name = o.optString("name"),
                    isBuy = o.optBoolean("isBuy", true),
                    shares = o.optDouble("shares", 0.0),
                    totalCents = o.optLong("totalCents", 0L),
                    dateIso = o.optString("dateIso", ""),
                    bookingId = if (o.has("bookingId") && !o.isNull("bookingId")) o.optLong("bookingId") else null,
                )
            }
        }.getOrDefault(emptyList())
    }

    /**
     * Recomputes positions for all `(accountId, symbol)` pairs that have trades in [trades],
     * preserving live quote metadata from [existingPositions] and keeping any legacy positions
     * that had no linked trades.
     */
    fun recomputePositionsFromTrades(
        trades: List<PortfolioTrade>,
        existingPositions: List<TrackedPosition>,
        affectedKeys: Set<Pair<Long, String>> = emptySet(),
    ): List<TrackedPosition> {
        val existingByKey = existingPositions.associateBy { it.accountId to it.symbol.uppercase() }
        val grouped = trades.groupBy { it.accountId to it.symbol.uppercase() }
        val allManagedKeys = grouped.keys + affectedKeys

        val result = mutableListOf<TrackedPosition>()
        // Preserve legacy positions that are not managed by any trade in `allManagedKeys`
        for (pos in existingPositions) {
            val key = pos.accountId to pos.symbol.uppercase()
            if (key !in allManagedKeys) {
                result.add(pos)
            }
        }

        for ((key, keyTrades) in grouped) {
            val sorted = keyTrades.sortedBy { it.dateIso }
            var shares = 0.0
            var totalCostCents = 0.0
            var earliestDate = ""
            var latestName = ""
            var latestIsin = ""
            for (t in sorted) {
                if (t.name.isNotBlank()) latestName = t.name
                if (t.isin.isNotBlank()) latestIsin = t.isin
                if (t.isBuy) {
                    if (earliestDate.isBlank() || (t.dateIso.isNotBlank() && t.dateIso < earliestDate)) {
                        earliestDate = t.dateIso
                    }
                    shares += t.shares
                    totalCostCents += t.totalCents.toDouble()
                } else {
                    if (shares > 0.0) {
                        val sold = t.shares.coerceAtMost(shares)
                        val ratio = (shares - sold) / shares
                        shares = (shares - sold).coerceAtLeast(0.0)
                        totalCostCents *= ratio
                    }
                }
            }
            if (shares <= 0.000001) continue
            val avgBuyCents = (totalCostCents / shares).roundToLong().coerceAtLeast(0L)
            val prev = existingByKey[key]
            result.add(
                TrackedPosition(
                    id = prev?.id ?: java.util.UUID.randomUUID().toString(),
                    accountId = key.first,
                    symbol = key.second,
                    isin = latestIsin.ifBlank { prev?.isin.orEmpty() },
                    name = latestName.ifBlank { prev?.name ?: key.second },
                    shares = shares,
                    avgBuyPriceCents = avgBuyCents,
                    lastPriceCents = prev?.lastPriceCents?.takeIf { it > 0L } ?: avgBuyCents,
                    previousCloseCents = prev?.previousCloseCents?.takeIf { it > 0L } ?: (prev?.lastPriceCents ?: avgBuyCents),
                    currency = prev?.currency ?: "EUR",
                    fxRateToEur = prev?.fxRateToEur ?: 1.0,
                    purchaseDate = earliestDate.ifBlank { prev?.purchaseDate.orEmpty() },
                    updatedUnix = prev?.updatedUnix ?: (System.currentTimeMillis() / 1000L),
                ),
            )
        }
        return result
    }

    fun decodePositions(json: String?): List<TrackedPosition> {
        if (json.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(json)
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                TrackedPosition(
                    id = o.optString("id"),
                    accountId = o.optLong("accountId"),
                    symbol = o.optString("symbol"),
                    isin = o.optString("isin"),
                    name = o.optString("name"),
                    shares = o.optDouble("shares", 0.0),
                    avgBuyPriceCents = o.optLong("avgBuyPriceCents", 0L),
                    lastPriceCents = o.optLong("lastPriceCents", 0L),
                    previousCloseCents = o.optLong("previousCloseCents", 0L),
                    currency = o.optString("currency", "EUR").ifBlank { "EUR" },
                    fxRateToEur = o.optDouble("fxRateToEur", 1.0).takeIf { !it.isNaN() && it > 0.0 } ?: 1.0,
                    purchaseDate = o.optString("purchaseDate", ""),
                    updatedUnix = o.optLong("updatedUnix", 0L),
                )
            }
        }.getOrDefault(emptyList())
    }

    private val ISIN_REGEX = Regex("^[A-Z]{2}[A-Z0-9]{9}[0-9]$")
    private val WKN_REGEX = Regex("^[A-Z0-9]{6}$")

    /**
     * Searches ETFs, stocks, and funds by ISIN, WKN, ticker, or name.
     * For ISIN / German WKN queries, also resolves XETRA (.DE) and Frankfurt (.F) EUR
     * listings via OpenFIGI since Yahoo Finance's ISIN search often only returns London (.L).
     * Sends only the search query—zero personal or portfolio data leaves the device.
     */
    suspend fun searchSecurities(query: String): Result<List<SecuritySearchHit>> = withContext(Dispatchers.IO) {
        runCatching {
            val trimmed = query.trim()
            if (trimmed.isBlank()) return@runCatching emptyList()
            val upper = trimmed.uppercase()

            val bySymbol = linkedMapOf<String, SecuritySearchHit>()

            // 1. OpenFIGI resolution for ISIN or German WKN (finds XETRA .DE / Frankfurt .F in EUR)
            val figiHits = when {
                ISIN_REGEX.matches(upper) -> runCatching { lookupOpenFigi("ID_ISIN", upper) }.getOrDefault(emptyList())
                WKN_REGEX.matches(upper) && upper.any { it.isDigit() } ->
                    runCatching { lookupOpenFigi("ID_WERTPAPIER", upper) }.getOrDefault(emptyList())
                else -> emptyList()
            }
            for (hit in figiHits) {
                bySymbol.putIfAbsent(hit.symbol.uppercase(), hit)
            }

            // 2. Yahoo Finance search (names, tickers, and fallback)
            val yahooHits = runCatching {
                val q = URLEncoder.encode(trimmed, "UTF-8")
                val body = httpGet("https://query1.finance.yahoo.com/v1/finance/search?q=$q&quotesCount=10&newsCount=0")
                val root = JSONObject(body)
                val quotes = root.optJSONArray("quotes") ?: return@runCatching emptyList()
                buildList {
                    for (i in 0 until quotes.length()) {
                        val item = quotes.getJSONObject(i)
                        val sym = item.optString("symbol")
                        if (sym.isBlank()) continue
                        val name = item.optString("shortname").ifBlank { item.optString("longname").ifBlank { sym } }
                        val exch = item.optString("exchDisp").ifBlank { item.optString("exchange") }
                        val type = item.optString("quoteType")
                        add(SecuritySearchHit(symbol = sym, name = name, exchange = exch, quoteType = type))
                    }
                }
            }.getOrDefault(emptyList())

            for (hit in yahooHits) {
                bySymbol.putIfAbsent(hit.symbol.uppercase(), hit)
            }

            // Prefer German/European EUR listings (.DE XETRA, .F Frankfurt, .SG, .AS) at the top
            bySymbol.values.sortedByDescending { hit ->
                val sym = hit.symbol.uppercase()
                when {
                    sym.endsWith(".DE") -> 5
                    sym.endsWith(".F") -> 4
                    sym.endsWith(".SG") || sym.endsWith(".AS") || sym.endsWith(".MI") || sym.endsWith(".PA") -> 3
                    sym.endsWith(".SW") -> 2
                    else -> 1
                }
            }
        }
    }

    private fun lookupOpenFigi(idType: String, idValue: String): List<SecuritySearchHit> {
        val payload = JSONArray().put(
            JSONObject().apply {
                put("idType", idType)
                put("idValue", idValue)
            },
        ).toString()
        val body = httpPostJson("https://api.openfigi.com/v3/mapping", payload)
        val arr = JSONArray(body)
        if (arr.length() == 0) return emptyList()
        val data = arr.getJSONObject(0).optJSONArray("data") ?: return emptyList()

        val hits = linkedMapOf<String, SecuritySearchHit>()
        for (i in 0 until data.length()) {
            val item = data.getJSONObject(i)
            val ticker = item.optString("ticker").trim()
            val exchCode = item.optString("exchCode").trim().uppercase()
            if (ticker.isBlank() || ticker.contains(' ')) continue
            val (suffix, exchLabel) = when (exchCode) {
                "GR", "GY" -> ".DE" to "XETRA (EUR)"
                "GF" -> ".F" to "Frankfurt (EUR)"
                "GS" -> ".SG" to "Stuttgart (EUR)"
                "NA" -> ".AS" to "Amsterdam (EUR)"
                "IM" -> ".MI" to "Milan (EUR)"
                "FP" -> ".PA" to "Paris (EUR)"
                "SW" -> ".SW" to "SIX Swiss"
                "LN" -> ".L" to "London"
                else -> continue
            }
            val yahooSymbol = "$ticker$suffix"
            val name = item.optString("name").ifBlank { yahooSymbol }
            val secType = item.optString("securityType").ifBlank { "ETF" }
            hits.putIfAbsent(
                yahooSymbol.uppercase(),
                SecuritySearchHit(
                    symbol = yahooSymbol,
                    name = name,
                    exchange = exchLabel,
                    quoteType = secType,
                ),
            )
        }
        return hits.values.toList()
    }

    private val fxCache = java.util.concurrent.ConcurrentHashMap<String, Double>()

    /**
     * Fetches the live FX multiplier from [currency] to EUR via Frankfurter (ECB) with Yahoo fallback.
     */
    suspend fun fetchFxToEur(currency: String): Double = withContext(Dispatchers.IO) {
        val code = currency.trim().uppercase()
        if (code == "EUR" || code.isBlank()) return@withContext 1.0
        fxCache[code]?.let { return@withContext it }

        // 1. Frankfurter (ECB official rates, no API key)
        val fromFrankfurter = runCatching {
            val body = httpGet("https://api.frankfurter.app/latest?from=$code&to=EUR")
            JSONObject(body).getJSONObject("rates").getDouble("EUR")
        }.getOrNull()
        if (fromFrankfurter != null && fromFrankfurter > 0.0) {
            fxCache[code] = fromFrankfurter
            return@withContext fromFrankfurter
        }

        // 2. Fallback: Yahoo FX pair (e.g. USDEUR=X)
        val fromYahoo = runCatching {
            val body = httpGet("https://query1.finance.yahoo.com/v8/finance/chart/${code}EUR=X?interval=1d&range=5d")
            val meta = JSONObject(body).getJSONObject("chart").getJSONArray("result").getJSONObject(0).getJSONObject("meta")
            meta.optDouble("regularMarketPrice", Double.NaN)
        }.getOrNull()
        if (fromYahoo != null && !fromYahoo.isNaN() && fromYahoo > 0.0) {
            fxCache[code] = fromYahoo
            return@withContext fromYahoo
        }
        1.0
    }

    /**
     * Fetches the latest market quote for a single ticker symbol (e.g. `VWCE.DE`, `EUNL.DE`)
     * and resolves its live FX rate to EUR (including GBp/GBX pence normalization).
     */
    suspend fun fetchQuote(symbol: String): Result<LiveQuote> = withContext(Dispatchers.IO) {
        runCatching {
            val encoded = URLEncoder.encode(symbol.trim(), "UTF-8")
            val body = httpGet("https://query1.finance.yahoo.com/v8/finance/chart/$encoded?interval=1d&range=5d")
            val root = JSONObject(body)
            val result = root.getJSONObject("chart").getJSONArray("result").getJSONObject(0)
            val meta = result.getJSONObject("meta")
            var price = meta.optDouble("regularMarketPrice", Double.NaN)
            if (price.isNaN() || price <= 0.0) error("No live price returned for $symbol")
            var prevClose = meta.optDouble("chartPreviousClose", meta.optDouble("previousClose", price))
            var currency = meta.optString("currency", "EUR").ifBlank { "EUR" }
            // London Stock Exchange quotes ETFs in GBp / GBX (pence = 0.01 GBP)
            if (currency == "GBp" || currency == "GBX") {
                price /= 100.0
                prevClose /= 100.0
                currency = "GBP"
            }
            val fxToEur = fetchFxToEur(currency)
            val updated = meta.optLong("regularMarketTime", System.currentTimeMillis() / 1000L)
            LiveQuote(
                symbol = symbol,
                priceCents = (price * 100.0).roundToLong(),
                previousCloseCents = (prevClose * 100.0).roundToLong(),
                currency = currency.uppercase(),
                fxRateToEur = fxToEur,
                updatedUnix = updated,
            )
        }
    }

    /**
     * Parses a general portfolio trades CSV (comma or semicolon separated, UTF-8 with optional BOM).
     * Supported headers (case-insensitive):
     *   date / datum, type / typ / action (BUY/SELL/KAUF/VERKAUF), isin, symbol / ticker,
     *   name / bezeichnung, shares / stueck / stück / quantity, price_eur / price / kurs,
     *   total_eur / total / betrag, fees_eur / fees / gebuehren.
     */
    fun parsePortfolioTradesCsv(csvText: String): List<CsvPortfolioTrade> {
        val cleaned = csvText.removePrefix("\uFEFF")
        val rawLines = cleaned.lines().map { it.trim() }.filter { it.isNotBlank() && !it.startsWith("#") }
        if (rawLines.size < 2) return emptyList()

        // Find header line (first line containing at least one known column keyword)
        val headerIdx = rawLines.indexOfFirst { line ->
            val low = line.lowercase()
            (low.contains("isin") || low.contains("symbol") || low.contains("ticker")) &&
                (low.contains("shares") || low.contains("stueck") || low.contains("stück") || low.contains("quantity") || low.contains("anzahl"))
        }.takeIf { it >= 0 } ?: 0

        val headerLine = rawLines[headerIdx]
        val delim = if (headerLine.count { it == ';' } >= headerLine.count { it == ',' }) ';' else ','
        val headers = splitCsvLine(headerLine, delim).map { it.trim().lowercase() }

        fun col(vararg aliases: String): Int = headers.indexOfFirst { h -> aliases.any { h == it || h.startsWith("$it ") || h.startsWith("${it}_") } }

        val dateCol = col("date", "datum", "ausführungstag", "ausfuehrungstag", "trade_date")
        val typeCol = col("type", "typ", "action", "art", "side")
        val isinCol = col("isin")
        val symCol = col("symbol", "ticker", "wkn")
        val nameCol = col("name", "bezeichnung", "wertpapier", "security", "title")
        val sharesCol = col("shares", "stueck", "stück", "quantity", "qty", "anzahl")
        val priceCol = col("price_eur", "price", "kurs", "kurs_eur", "einstandskurs")
        val totalCol = col("total_eur", "total", "betrag", "amount", "gesamtwert")
        val feesCol = col("fees_eur", "fees", "fee", "gebuehren", "gebühren", "provision")

        val today = java.time.LocalDate.now().toString()
        val out = mutableListOf<CsvPortfolioTrade>()

        for (i in (headerIdx + 1) until rawLines.size) {
            val cols = splitCsvLine(rawLines[i], delim)
            if (cols.isEmpty()) continue
            fun cell(idx: Int): String = if (idx in cols.indices) cols[idx].trim() else ""

            val isin = cell(isinCol).uppercase()
            val symbol = cell(symCol).uppercase()
            if (isin.isBlank() && symbol.isBlank()) continue

            val shares = parseFlexibleNumber(cell(sharesCol)) ?: continue
            if (shares <= 0.0) continue

            val typeRaw = cell(typeCol).uppercase()
            val isBuy = !(typeRaw.startsWith("SELL") || typeRaw.startsWith("VERKAUF") || typeRaw == "S")

            val rawPrice = parseFlexibleNumber(cell(priceCol))
            val rawTotal = parseFlexibleNumber(cell(totalCol))
            val priceEur = when {
                rawPrice != null && rawPrice > 0.0 -> rawPrice
                rawTotal != null && rawTotal > 0.0 -> rawTotal / shares
                else -> 0.0
            }
            val feesEur = parseFlexibleNumber(cell(feesCol))?.coerceAtLeast(0.0) ?: 0.0
            val dateIso = parseFlexibleDate(cell(dateCol)) ?: today
            val name = cell(nameCol)

            out.add(
                CsvPortfolioTrade(
                    dateIso = dateIso,
                    isBuy = isBuy,
                    isin = isin,
                    symbol = symbol,
                    name = name,
                    shares = shares,
                    priceEurCents = (priceEur * 100.0).roundToLong(),
                    totalEurCents = rawTotal?.takeIf { it > 0.0 }?.let { (it * 100.0).roundToLong() },
                    feesEurCents = (feesEur * 100.0).roundToLong(),
                ),
            )
        }
        return out.sortedBy { it.dateIso }
    }

    private fun splitCsvLine(line: String, delim: Char): List<String> {
        val result = mutableListOf<String>()
        val cur = StringBuilder()
        var inQuotes = false
        var i = 0
        while (i < line.length) {
            val c = line[i]
            when {
                c == '"' -> {
                    if (inQuotes && i + 1 < line.length && line[i + 1] == '"') {
                        cur.append('"')
                        i++
                    } else {
                        inQuotes = !inQuotes
                    }
                }
                c == delim && !inQuotes -> {
                    result.add(cur.toString())
                    cur.clear()
                }
                else -> cur.append(c)
            }
            i++
        }
        result.add(cur.toString())
        return result
    }

    private fun parseFlexibleNumber(raw: String): Double? {
        val s = raw.replace("EUR", "", ignoreCase = true)
            .replace("€", "")
            .replace(" ", "")
            .trim()
        if (s.isBlank()) return null
        val normalized = when {
            s.contains(',') && s.contains('.') -> {
                if (s.lastIndexOf(',') > s.lastIndexOf('.')) {
                    s.replace(".", "").replace(',', '.')
                } else {
                    s.replace(",", "")
                }
            }
            s.contains(',') -> s.replace(',', '.')
            else -> s
        }
        return normalized.toDoubleOrNull()
    }

    private fun parseFlexibleDate(raw: String): String? {
        val s = raw.trim().take(10)
        if (s.isBlank()) return null
        // YYYY-MM-DD
        if (Regex("^\\d{4}-\\d{2}-\\d{2}$").matches(s)) return s
        // DD.MM.YYYY
        val de = Regex("^(\\d{2})\\.(\\d{2})\\.(\\d{4})$").matchEntire(s)
        if (de != null) return "${de.groupValues[3]}-${de.groupValues[2]}-${de.groupValues[1]}"
        // DD/MM/YYYY
        val slash = Regex("^(\\d{2})/(\\d{2})/(\\d{4})$").matchEntire(s)
        if (slash != null) return "${slash.groupValues[3]}-${slash.groupValues[2]}-${slash.groupValues[1]}"
        return null
    }

    /**
     * Fetches historical daily closing prices (converted to EUR cents) for a symbol
     * via Yahoo Finance's chart endpoint.
     */
    suspend fun fetchHistoricalDailyPricesEur(symbol: String, range: String = "5y"): Result<Map<String, Long>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val encoded = URLEncoder.encode(symbol.trim(), "UTF-8")
                val url = "https://query1.finance.yahoo.com/v8/finance/chart/$encoded?interval=1d&range=$range"
                val body = httpGet(url)
                val result = JSONObject(body)
                    .getJSONObject("chart")
                    .getJSONArray("result")
                    .getJSONObject(0)
                val meta = result.getJSONObject("meta")
                var currency = meta.optString("currency", "EUR").ifBlank { "EUR" }
                val isPence = currency == "GBp" || currency == "GBX"
                if (isPence) currency = "GBP"
                val fx = fetchFxToEur(currency.uppercase())
                val timestamps = result.optJSONArray("timestamp") ?: return@runCatching emptyMap()
                val closes = result.optJSONObject("indicators")
                    ?.optJSONArray("quote")
                    ?.optJSONObject(0)
                    ?.optJSONArray("close")
                    ?: return@runCatching emptyMap()
                val out = LinkedHashMap<String, Long>(timestamps.length())
                for (i in 0 until minOf(timestamps.length(), closes.length())) {
                    if (closes.isNull(i)) continue
                    val rawClose = closes.optDouble(i, Double.NaN)
                    if (rawClose.isNaN() || rawClose <= 0.0) continue
                    val closeVal = if (isPence) rawClose / 100.0 else rawClose
                    val ts = timestamps.optLong(i, 0L)
                    if (ts <= 0L) continue
                    val isoDate = java.time.Instant.ofEpochSecond(ts)
                        .atZone(java.time.ZoneOffset.UTC)
                        .toLocalDate()
                        .toString()
                    out[isoDate] = (closeVal * fx * 100.0).roundToLong()
                }
                out
            }
        }

    fun encodeDailyPrices(prices: Map<String, Long>): String =
        prices.entries.sortedBy { it.key }.joinToString(";") { "${it.key}:${it.value}" }

    fun decodeDailyPrices(raw: String?): Map<String, Long> {
        if (raw.isNullOrBlank()) return emptyMap()
        val out = LinkedHashMap<String, Long>()
        for (entry in raw.split(';')) {
            val parts = entry.split(':')
            if (parts.size == 2) {
                val cents = parts[1].toLongOrNull() ?: continue
                if (parts[0].length == 10 && cents > 0L) out[parts[0]] = cents
            }
        }
        return out
    }

    /**
     * Computes true historical ETF market value (EUR cents) for each requested ISO date
     * by replaying dated Buy/Sell trades and multiplying by historical daily EUR closing prices
     * (forward-filling weekends/holidays from the nearest prior trading day).
     */
    fun computeHistoricalHoldingsValueByDate(
        dates: List<String>,
        activeAccountIds: Set<Long>,
        positions: List<TrackedPosition>,
        trades: List<PortfolioTrade>,
        dailyPricesEurBySymbol: Map<String, Map<String, Long>>,
    ): Map<String, Long> {
        if (dates.isEmpty()) return emptyMap()
        val activePositions = positions.filter { it.accountId in activeAccountIds }
        val activeTrades = trades.filter { it.accountId in activeAccountIds }.sortedBy { it.dateIso }
        if (activePositions.isEmpty() && activeTrades.isEmpty()) return emptyMap()

        // Pre-sort historical price entries per symbol for fast <= date lookup
        val sortedPricesBySym = dailyPricesEurBySymbol.mapValues { (_, m) ->
            m.entries.sortedBy { it.key }
        }
        val posByKey = activePositions.associateBy { it.accountId to it.symbol.uppercase() }
        val tradeKeys = activeTrades.map { it.accountId to it.symbol.uppercase() }.toSet()
        val legacyPositions = activePositions.filter { (it.accountId to it.symbol.uppercase()) !in tradeKeys }

        fun priceOnOrBefore(symbol: String, isoDate: String, fallbackCents: Long): Long {
            val list = sortedPricesBySym[symbol.uppercase()] ?: return fallbackCents
            if (list.isEmpty()) return fallbackCents
            // Binary search for greatest entry.key <= isoDate
            var lo = 0
            var hi = list.lastIndex
            var best = -1
            while (lo <= hi) {
                val mid = (lo + hi) ushr 1
                if (list[mid].key <= isoDate) {
                    best = mid
                    lo = mid + 1
                } else {
                    hi = mid - 1
                }
            }
            return if (best >= 0) list[best].value else list.first().value
        }

        val sortedDates = dates.distinct().sorted()
        val runningShares = mutableMapOf<Pair<Long, String>, Double>()
        val lastTradePriceCents = mutableMapOf<Pair<Long, String>, Long>()
        var tradeIdx = 0
        val out = LinkedHashMap<String, Long>(sortedDates.size)

        for (d in sortedDates) {
            while (tradeIdx < activeTrades.size && activeTrades[tradeIdx].dateIso.take(10) <= d) {
                val tr = activeTrades[tradeIdx]
                val key = tr.accountId to tr.symbol.uppercase()
                val cur = runningShares[key] ?: 0.0
                val next = if (tr.isBuy) cur + tr.shares else (cur - tr.shares).coerceAtLeast(0.0)
                runningShares[key] = next
                if (tr.shares > 0.0 && tr.totalCents > 0L) {
                    lastTradePriceCents[key] = (tr.totalCents.toDouble() / tr.shares).roundToLong()
                }
                tradeIdx++
            }
            var totalCents = 0L
            for ((key, shares) in runningShares) {
                if (shares <= 0.00001) continue
                val pos = posByKey[key]
                val fallback = lastTradePriceCents[key] ?: pos?.lastPriceEurCents ?: pos?.avgBuyPriceCents ?: 0L
                val px = priceOnOrBefore(key.second, d, fallback)
                totalCents += (shares * px).roundToLong()
            }
            for (lp in legacyPositions) {
                if (lp.shares <= 0.00001) continue
                if (lp.purchaseDate.isNotBlank() && lp.purchaseDate.take(10) > d) continue
                val fallback = lp.lastPriceEurCents.takeIf { it > 0L } ?: lp.avgBuyPriceCents
                val px = priceOnOrBefore(lp.symbol, d, fallback)
                totalCents += (lp.shares * px).roundToLong()
            }
            out[d] = totalCents
        }
        return out
    }

    private fun httpGet(urlStr: String): String {
        val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 8_000
            readTimeout = 8_000
            setRequestProperty("User-Agent", USER_AGENT)
            setRequestProperty("Accept", "application/json")
        }
        return try {
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val text = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
            if (code !in 200..299) error("Quote server returned HTTP $code")
            text
        } finally {
            conn.disconnect()
        }
    }

    private fun httpPostJson(urlStr: String, jsonBody: String): String {
        val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            doOutput = true
            connectTimeout = 8_000
            readTimeout = 8_000
            setRequestProperty("User-Agent", USER_AGENT)
            setRequestProperty("Content-Type", "application/json")
            setRequestProperty("Accept", "application/json")
        }
        return try {
            conn.outputStream.use { it.write(jsonBody.toByteArray(Charsets.UTF_8)) }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val text = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
            if (code !in 200..299) error("Server returned HTTP $code")
            text
        } finally {
            conn.disconnect()
        }
    }
}
