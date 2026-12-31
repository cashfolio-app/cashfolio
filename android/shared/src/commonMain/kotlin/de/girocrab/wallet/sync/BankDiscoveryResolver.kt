package de.girocrab.wallet.sync

import de.girocrab.wallet.core.FinTsPreset
import de.girocrab.wallet.core.Psd2Bank

enum class PreferredSyncProtocol {
    FINTS,
    PSD2,
}

data class UnifiedBankOption(
    val displayName: String,
    val subtitle: String,
    val preferredProtocol: PreferredSyncProtocol,
    val fintsBankCode: String? = null,
    val fintsUrl: String? = null,
    val psd2AspspName: String? = null,
    val psd2Country: String = "DE",
    val alsoSupportsPsd2: Boolean = false,
)

/**
 * Pure, unit-testable bank discovery & protocol resolution helper.
 *
 * Merges FinTS 3.0 presets, live Enable Banking PSD2 ASPSPs, and a curated
 * European neobank fallback list while preferring direct FinTS 3.0 whenever a
 * bank supports both protocols.
 */
object BankDiscoveryResolver {

    /**
     * What the bank code field holds after an edit: up to 8 digits, or the German
     * IBAN being entered until its bank code (characters 5 to 12) is complete.
     */
    fun bankCodeInput(input: String): String {
        val cleaned = input.filter { it in '0'..'9' || it in 'a'..'z' || it in 'A'..'Z' }.uppercase()
        if (!cleaned.startsWith("D")) return cleaned.filter { it in '0'..'9' }.take(8)
        val blz = cleaned.drop(4).take(8)
        val complete = cleaned.startsWith("DE") && isCompleteBankCode(blz)
        return if (complete) blz else cleaned.take(12)
    }

    fun isCompleteBankCode(code: String): Boolean = code.length == 8 && code.all { it in '0'..'9' }

    private data class CuratedPsd2Bank(
        val displayName: String,
        val aspspName: String,
        val defaultCountry: String,
        val panEuropean: Boolean = true,
    )

    private val curatedPsd2Banks: List<CuratedPsd2Bank> = listOf(
        CuratedPsd2Bank("N26", "N26", "DE", panEuropean = true),
        CuratedPsd2Bank("Revolut", "Revolut", "DE", panEuropean = true),
        CuratedPsd2Bank("bunq", "bunq", "NL", panEuropean = true),
        CuratedPsd2Bank("Wise", "Wise", "DE", panEuropean = true),
        CuratedPsd2Bank("C24 Bank", "C24 Bank", "DE", panEuropean = false),
        CuratedPsd2Bank("Trade Republic", "Trade Republic", "DE", panEuropean = true),
        CuratedPsd2Bank("Vivid Money", "Vivid Money", "DE", panEuropean = true),
        CuratedPsd2Bank("Qonto", "Qonto", "FR", panEuropean = true),
    )

    private val legalSuffixes = setOf(
        "ag", "gmbh", "se", "eg", "kgaa", "nv", "bv", "sa", "ltd", "limited", "plc", "inc",
        "deutschland", "germany", "europe", "eu", "bank",
    )

    /**
     * Canonicalizes a bank name for deduplication between FinTS presets and PSD2 ASPSPs
     * without collapsing distinct regional banks (e.g. different Sparkassen or Volksbanken).
     */
    internal fun canonicalBankKey(raw: String): String {
        val cleaned = raw
            .lowercase()
            .replace("ä", "ae")
            .replace("ö", "oe")
            .replace("ü", "ue")
            .replace("ß", "ss")
            .replace(Regex("\\([^)]*\\)"), " ")
            .replace(Regex("[^a-z0-9]+"), " ")
            .trim()

        if (cleaned.isEmpty()) return ""

        // Explicit alias normalization for major German / EU banks whose FinTS and PSD2
        // display names differ slightly.
        return when {
            cleaned == "ing" || cleaned == "ing diba" || cleaned == "ing diba ag" || cleaned.startsWith("ing diba ") -> "ing"
            cleaned == "dkb" || cleaned.startsWith("dkb ") || cleaned.startsWith("deutsche kreditbank") -> "dkb"
            cleaned == "comdirect" || cleaned.startsWith("comdirect ") -> "comdirect"
            cleaned == "consorsbank" || cleaned == "consors" || cleaned.startsWith("consorsbank ") -> "consorsbank"
            cleaned == "n26" || cleaned.startsWith("n26 ") -> "n26"
            cleaned == "revolut" || cleaned.startsWith("revolut ") -> "revolut"
            cleaned == "bunq" || cleaned.startsWith("bunq ") -> "bunq"
            cleaned == "wise" || cleaned.startsWith("wise ") || cleaned.startsWith("transferwise") -> "wise"
            cleaned == "c24" || cleaned.startsWith("c24 ") -> "c24"
            cleaned.startsWith("trade republic") -> "trade republic"
            cleaned.startsWith("vivid") -> "vivid money"
            cleaned == "qonto" || cleaned.startsWith("qonto ") -> "qonto"
            cleaned == "postbank" || cleaned == "deutsche postbank" || cleaned.startsWith("postbank ") -> "postbank"
            cleaned == "1822direkt" || cleaned == "1822 direkt" -> "1822direkt"
            cleaned.startsWith("hypovereinsbank") || cleaned.startsWith("unicredit") -> "hypovereinsbank"
            else -> {
                val tokens = cleaned.split(" ").filter { it.isNotBlank() }.toMutableList()
                while (tokens.size > 1 && tokens.last() in legalSuffixes) {
                    tokens.removeAt(tokens.lastIndex)
                }
                tokens.joinToString(" ")
            }
        }
    }

    fun mergeAndSearchBanks(
        query: String,
        fintsPresets: List<FinTsPreset>,
        psd2Banks: List<Psd2Bank>,
        country: String = "DE",
    ): List<UnifiedBankOption> {
        val normalizedCountry = country.trim().uppercase().ifBlank { "DE" }
        val q = query.trim().lowercase()

        // Index live PSD2 banks by canonical key for FinTS-first merging.
        val psd2ByKey = linkedMapOf<String, Psd2Bank>()
        for (bank in psd2Banks) {
            val key = canonicalBankKey(bank.name).ifBlank { canonicalBankKey(bank.aspsp) }
            if (key.isNotEmpty() && key !in psd2ByKey) {
                psd2ByKey[key] = bank
            }
        }

        val consumedPsd2Keys = mutableSetOf<String>()
        val emittedKeys = mutableSetOf<String>()
        val merged = mutableListOf<IndexedOption>()
        var orderCounter = 0

        // 1. FinTS 3.0 presets (preferred when present in both FinTS & PSD2).
        // Always include in DE / EU, or whenever the user explicitly searches by name/BLZ.
        val includeFints = normalizedCountry == "DE" || normalizedCountry == "EU" || q.isNotEmpty()
        if (includeFints) {
            for (preset in fintsPresets) {
                val key = canonicalBankKey(preset.name)
                val matchedPsd2 = if (key.isNotEmpty()) psd2ByKey[key] else null
                if (matchedPsd2 != null) {
                    consumedPsd2Keys += key
                }
                if (key.isNotEmpty()) {
                    emittedKeys += key
                }

                val subtitle = when {
                    preset.blz.isNotBlank() -> "BLZ ${preset.blz}"
                    preset.note.isNotBlank() -> preset.note
                    else -> "FinTS 3.0 · DE"
                }

                merged += IndexedOption(
                    option = UnifiedBankOption(
                        displayName = preset.name,
                        subtitle = subtitle,
                        preferredProtocol = PreferredSyncProtocol.FINTS,
                        fintsBankCode = preset.blz.ifBlank { null },
                        fintsUrl = preset.url.ifBlank { null },
                        psd2AspspName = matchedPsd2?.aspsp,
                        psd2Country = matchedPsd2?.country?.ifBlank { "DE" } ?: "DE",
                        alsoSupportsPsd2 = matchedPsd2 != null,
                    ),
                    sourceOrder = orderCounter++,
                )
            }
        }

        // 2. Live PSD2 ASPSPs not already merged into a FinTS entry.
        val seenPsd2Live = mutableSetOf<String>()
        for (bank in psd2Banks) {
            val key = canonicalBankKey(bank.name).ifBlank { canonicalBankKey(bank.aspsp) }
            if (key.isNotEmpty() && key in consumedPsd2Keys) continue
            val bankCountry = bank.country.trim().uppercase().ifBlank {
                if (normalizedCountry == "EU") "DE" else normalizedCountry
            }
            val dedupeKey = "$key|$bankCountry"
            if (!seenPsd2Live.add(dedupeKey)) continue
            if (key.isNotEmpty()) emittedKeys += key

            merged += IndexedOption(
                option = UnifiedBankOption(
                    displayName = bank.name,
                    subtitle = "Open Banking · $bankCountry",
                    preferredProtocol = PreferredSyncProtocol.PSD2,
                    psd2AspspName = bank.aspsp,
                    psd2Country = bankCountry,
                    alsoSupportsPsd2 = false,
                ),
                sourceOrder = orderCounter++,
            )
        }

        // 3. Curated European PSD2-only neobanks (immediately searchable even before live ASPSP fetch).
        for (curated in curatedPsd2Banks) {
            val key = canonicalBankKey(curated.displayName)
            if (key in emittedKeys) continue
            val matchesCountry = normalizedCountry == "EU" ||
                curated.panEuropean ||
                curated.defaultCountry == normalizedCountry
            if (!matchesCountry && q.isEmpty()) continue

            val effectiveCountry = if (normalizedCountry == "EU") {
                curated.defaultCountry
            } else if (curated.panEuropean) {
                normalizedCountry
            } else {
                curated.defaultCountry
            }

            emittedKeys += key
            merged += IndexedOption(
                option = UnifiedBankOption(
                    displayName = curated.displayName,
                    subtitle = "Open Banking · $effectiveCountry",
                    preferredProtocol = PreferredSyncProtocol.PSD2,
                    psd2AspspName = curated.aspspName,
                    psd2Country = effectiveCountry,
                    alsoSupportsPsd2 = false,
                ),
                sourceOrder = orderCounter++,
            )
        }

        if (q.isEmpty()) {
            return merged
                .sortedWith(
                    compareBy<IndexedOption> {
                        if (it.option.preferredProtocol == PreferredSyncProtocol.FINTS) 0 else 1
                    }.thenBy { it.sourceOrder },
                )
                .map { it.option }
        }

        return merged
            .mapNotNull { item ->
                val rank = matchRank(item.option, q) ?: return@mapNotNull null
                RankedOption(item.option, rank, item.sourceOrder)
            }
            .sortedWith(
                compareBy<RankedOption> { it.rank }
                    .thenBy { if (it.option.preferredProtocol == PreferredSyncProtocol.FINTS) 0 else 1 }
                    .thenBy { it.option.displayName.lowercase() }
                    .thenBy { it.sourceOrder },
            )
            .map { it.option }
    }

    private fun matchRank(option: UnifiedBankOption, q: String): Int? {
        val name = option.displayName.lowercase()
        val blz = option.fintsBankCode?.lowercase().orEmpty()
        val searchableSubtitle = option.subtitle
            .lowercase()
            .replace("open banking", "")
            .trim()
        val aspsp = option.psd2AspspName?.lowercase().orEmpty()

        return when {
            name == q || (blz.isNotEmpty() && blz == q) -> 0
            name.startsWith(q) || (blz.isNotEmpty() && blz.startsWith(q)) -> 1
            name.split(Regex("[\\s\\-_/()]+")).any { it.startsWith(q) } -> 2
            name.contains(q) || blz.contains(q) || aspsp.contains(q) || searchableSubtitle.contains(q) -> 3
            else -> null
        }
    }

    private data class IndexedOption(
        val option: UnifiedBankOption,
        val sourceOrder: Int,
    )

    private data class RankedOption(
        val option: UnifiedBankOption,
        val rank: Int,
        val sourceOrder: Int,
    )
}
