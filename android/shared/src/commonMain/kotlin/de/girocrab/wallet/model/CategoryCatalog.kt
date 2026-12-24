package de.girocrab.wallet.model

import de.girocrab.wallet.core.Category
import de.girocrab.wallet.core.CategoryRole
import de.girocrab.wallet.core.Vault
import de.girocrab.wallet.platform.isGerman

/** A default category. [importNames] are names other apps use for the same thing in their exports. */
data class DefaultCategory(
    val name: String,
    val symbol: String,
    val colorHex: String = "",
    val role: CategoryRole? = null,
    val importNames: List<String> = emptyList(),
    val children: List<DefaultCategory> = emptyList(),
)

/** A category name as the user sees it. Names the user chose are shown as they are. */
fun categoryLabel(name: String): String = if (isGerman) CategoryCatalog.germanNames[name] ?: name else name

val Category.label: String get() = categoryLabel(editName.ifBlank { name })
val Category.pathLabel: String get() = path.split(" › ").joinToString(" › ", transform = ::categoryLabel).ifBlank { label }

/** The categories whose German name contains [query]; empty in English, where shown and saved names are the same. */
fun categoriesShownAs(query: String, categories: List<Category>): Set<Long> {
    val text = query.trim()
    if (!isGerman || text.isEmpty()) return emptySet()
    return categories.filter { it.pathLabel.contains(text, ignoreCase = true) }.map { it.id }.toSet()
}

/** The start of names CashFolio itself gives to transfers and trades. They are saved in English. */
private val savedPrefixes = listOf(
    "Transfer → " to "Umbuchung → ", "Transfer ← " to "Umbuchung ← ", "Buy " to "Kauf ", "Sell " to "Verkauf ",
    "Bought " to "Gekauft: ", "Sold " to "Verkauft: ", "Split transfer from " to "Umgebuchter Teil von ",
)
private val savedTexts = mapOf(
    "Expense" to "Ausgabe", "Income" to "Einnahme", "Transfer" to "Umbuchung", "Internal transfer" to "Eigene Umbuchung",
)

/** A payee or description as the user sees it. */
fun recordLabel(text: String): String {
    if (!isGerman) return text
    savedTexts[text]?.let { return it }
    val (en, de) = savedPrefixes.firstOrNull { text.startsWith(it.first) } ?: return text
    return de + text.removePrefix(en)
}

/** CashFolio's default categories and how imported category names map to them. */
object CategoryCatalog {

    private fun sub(name: String, symbol: String, vararg importNames: String) =
        DefaultCategory(name, symbol, importNames = importNames.toList())

    val all: List<DefaultCategory> = listOf(
        DefaultCategory(
            "Food", "restaurant", "#D9663B", importNames = listOf("Food & Drinks"),
            children = listOf(
                sub("Groceries", "cart"),
                sub("Eating out", "restaurant", "Restaurant, fast-food"),
                sub("Coffee & bars", "cup", "Bar, cafe"),
            ),
        ),
        DefaultCategory(
            "Home", "house", "#B8862B", importNames = listOf("Housing"),
            children = listOf(
                sub("Rent", "house"),
                sub("Home loan", "house", "Mortgage"),
                sub("Electricity & heating", "bolt", "Energy, utilities"),
                sub("Repairs", "house", "Maintenance, repairs"),
                sub("Furniture & garden", "house", "Home, garden"),
                sub("Household services", "house", "Services"),
            ),
        ),
        DefaultCategory(
            "Getting around", "tram", "#3E7CB1", importNames = listOf("Transportation", "Vehicle"),
            children = listOf(
                sub("Bus & train", "tram", "Public transport", "Long distance"),
                sub("Taxi & sharing", "car", "Taxi"),
                sub("Fuel & charging", "car", "Fuel"),
                sub("Parking", "car"),
                sub("Car upkeep", "car", "Vehicle maintenance"),
                sub("Car rental & leasing", "car", "Leasing", "Rentals"),
                sub("Work trips", "airplane", "Business trips"),
            ),
        ),
        DefaultCategory(
            "Shopping", "bag", "#8A5FBF",
            children = listOf(
                sub("Clothing", "bag", "Clothes & shoes", "Jewels, accessories"),
                sub("Electronics", "bolt", "Electronics, accessories"),
                sub("Gifts", "bag", "Gifts, joy"),
                sub("Office & tools", "bag", "Stationery, tools"),
            ),
        ),
        DefaultCategory(
            "Health", "heart", "#C2476B",
            children = listOf(
                sub("Doctor & pharmacy", "heart", "Health care, doctor"),
                sub("Drugstore", "heart", "Drug-store, chemist"),
                sub("Personal care", "heart", "Health and beauty", "Wellness, beauty"),
                sub("Sport", "heart", "Active sport, fitness"),
            ),
        ),
        DefaultCategory(
            "Free time", "tv", "#4C9A5B", importNames = listOf("Life & Entertainment"),
            children = listOf(
                sub("Travel", "airplane", "Holiday, trips, hotels"),
                sub("Events", "tv", "Culture, sport events"),
                sub("Hobbies", "tv", "Free time"),
                sub("Streaming", "tv", "TV, Streaming"),
                sub("Books & music", "subscription", "Books, audio, subscriptions"),
                sub("Apps & games", "tv", "Software, apps, games"),
                sub("Celebrations", "heart", "Life events"),
                sub("Betting", "tv", "Lottery, gambling"),
            ),
        ),
        DefaultCategory(
            "Family", "heart", "#D08A2E",
            children = listOf(
                sub("Children", "heart", "Kids"),
                sub("Pets", "heart", "Pets, animals"),
                sub("Education", "tv", "Education, development"),
                sub("Child support", "heart"),
            ),
        ),
        DefaultCategory(
            "Bills & fees", "shield", "#5B7083", importNames = listOf("Financial expenses", "Communication, PC"),
            children = listOf(
                sub("Phone", "wifi", "Phone, cell phone"),
                sub("Internet", "wifi"),
                sub("Insurance", "shield", "Insurances", "Property insurance", "Vehicle insurance"),
                sub("Taxes", "shield"),
                sub("Loans", "shield", "Loan, interests"),
                sub("Bank fees", "shield", "Charges, Fees"),
                sub("Fines", "shield"),
                sub("Advice", "shield", "Advisory"),
                sub("Post & shipping", "bag", "Postal services"),
            ),
        ),
        DefaultCategory(
            "Savings & investing", "chart", "#2A7F8E", CategoryRole.INVESTMENT, listOf("Investments"),
            children = listOf(
                sub("Savings", "saving"),
                sub("Stocks & funds", "chart", "Financial investments"),
                sub("Property", "house", "Realty"),
                sub("Valuables", "chart", "Vehicles, chattels", "Collections"),
            ),
        ),
        DefaultCategory(
            "Income", "euro", "#1F9D6B", CategoryRole.INCOME,
            children = listOf(
                sub("Salary", "euro", "Wage, invoices"),
                sub("Interest & dividends", "chart", "Interests, dividends"),
                sub("Refunds", "euro", "Refunds (tax, purchase)"),
                sub("Sales", "euro", "Sale"),
                sub("Rent received", "house", "Rental income"),
                sub("Benefits & grants", "euro", "Dues & grants"),
                sub("Money returned", "euro", "Lending, renting"),
                sub("Gifts received", "euro", "Gifts"),
                sub("Child support received", "euro", "Child Support"),
                sub("Vouchers", "euro", "Checks, coupons"),
                sub("Winnings", "euro", "Lottery, gambling"),
            ),
        ),
        DefaultCategory("Other", "category", "#8B8F94", importNames = listOf("Others", "Missing")),
        DefaultCategory("Transfer", "arrow.left.arrow.right", "#1E88E5", CategoryRole.NEUTRAL, listOf("Transfer, withdraw")),
    )

    /**
     * German names of the default categories, only for showing them. The vault always holds the
     * English names, because imports, rules and transfers recognize the categories by them.
     */
    val germanNames: Map<String, String> = mapOf(
        "Food" to "Essen & Trinken",
        "Groceries" to "Lebensmittel",
        "Eating out" to "Restaurant & Imbiss",
        "Coffee & bars" to "Café & Bar",
        "Home" to "Wohnen",
        "Rent" to "Miete",
        "Home loan" to "Immobilienkredit",
        "Electricity & heating" to "Strom & Heizung",
        "Repairs" to "Reparaturen",
        "Furniture & garden" to "Möbel & Garten",
        "Household services" to "Dienstleistungen",
        "Getting around" to "Unterwegs",
        "Bus & train" to "Bus & Bahn",
        "Taxi & sharing" to "Taxi & Sharing",
        "Fuel & charging" to "Tanken & Laden",
        "Parking" to "Parken",
        "Car upkeep" to "Werkstatt & Pflege",
        "Car rental & leasing" to "Mietwagen & Leasing",
        "Work trips" to "Dienstreisen",
        "Shopping" to "Shopping",
        "Clothing" to "Kleidung",
        "Electronics" to "Elektronik",
        "Gifts" to "Geschenke",
        "Office & tools" to "Büro & Werkzeug",
        "Health" to "Gesundheit",
        "Doctor & pharmacy" to "Arzt & Apotheke",
        "Drugstore" to "Drogerie",
        "Personal care" to "Körperpflege",
        "Sport" to "Sport",
        "Free time" to "Freizeit",
        "Travel" to "Reisen",
        "Events" to "Veranstaltungen",
        "Hobbies" to "Hobbys",
        "Streaming" to "Streaming",
        "Books & music" to "Bücher & Musik",
        "Apps & games" to "Apps & Spiele",
        "Celebrations" to "Feiern",
        "Betting" to "Lotto & Wetten",
        "Family" to "Familie",
        "Children" to "Kinder",
        "Pets" to "Haustiere",
        "Education" to "Bildung",
        "Child support" to "Kindesunterhalt",
        "Bills & fees" to "Verträge & Gebühren",
        "Phone" to "Handy & Telefon",
        "Internet" to "Internet",
        "Insurance" to "Versicherungen",
        "Taxes" to "Steuern",
        "Loans" to "Kredite",
        "Bank fees" to "Bankgebühren",
        "Fines" to "Bußgelder",
        "Advice" to "Beratung",
        "Post & shipping" to "Post & Versand",
        "Savings & investing" to "Sparen & Anlegen",
        "Savings" to "Sparen",
        "Stocks & funds" to "Aktien & Fonds",
        "Property" to "Immobilien",
        "Valuables" to "Wertsachen",
        "Income" to "Einnahmen",
        "Salary" to "Gehalt",
        "Interest & dividends" to "Zinsen & Dividenden",
        "Refunds" to "Erstattungen",
        "Sales" to "Verkäufe",
        "Rent received" to "Mieteinnahmen",
        "Benefits & grants" to "Zuschüsse & Leistungen",
        "Money returned" to "Zurückgezahltes Geld",
        "Gifts received" to "Geldgeschenke",
        "Child support received" to "Erhaltener Unterhalt",
        "Vouchers" to "Gutscheine",
        "Winnings" to "Gewinne",
        "Other" to "Sonstiges",
        "Transfer" to "Umbuchung",
        "ETF & Stock Trades" to "ETF- & Aktienkäufe",
    )

    /** Colours of the first default set. Only categories still wearing one get a new colour. */
    private val firstColors = setOf(
        "#F44336", "#29B6F6", "#FFA726", "#78909C", "#AB47BC", "#66BB6A",
        "#5C6BC0", "#26A69A", "#EC407A", "#FFB300", "#9E9E9E", "#1E88E5",
    )
    private val firstParents = setOf(
        "Food & Drinks", "Shopping", "Housing", "Transportation", "Vehicle", "Life & Entertainment",
        "Communication, PC", "Financial expenses", "Investments", "Income", "Others", "Transfer",
    ).map(::normalize).toSet()

    private const val KEY_VERSION = "girowallet.category_catalog"
    private const val VERSION = "2"

    fun normalize(raw: String): String = raw.lowercase().replace(Regex("[^a-z0-9]+"), " ").trim()

    private fun DefaultCategory.isCalled(norm: String) = normalize(name) == norm || importNames.any { normalize(it) == norm }

    /** The default category for an imported name: its top-level category and, unless it is one itself, the subcategory. */
    fun forImportedName(raw: String, isIncome: Boolean): Pair<DefaultCategory, DefaultCategory?>? {
        val norm = normalize(raw)
        if (norm.isEmpty()) return null
        val hits = all.flatMap { top ->
            top.children.filter { it.isCalled(norm) }.map { top to it }
        }
        val hit = hits.firstOrNull { (it.first.role == CategoryRole.INCOME) == isIncome }
        // "Free time" and the like are a top-level name here but a subcategory elsewhere: the export's meaning wins
        if (hit != null && hit.second.importNames.any { normalize(it) == norm }) return hit
        all.firstOrNull { it.isCalled(norm) }?.let { return it to null }
        return hit ?: hits.firstOrNull()
    }

    /** Finds the user's category for an imported name, by the name itself or through the mapping. */
    fun findLocal(categories: List<Category>, importedName: String, isIncome: Boolean): Category? {
        val byName = categories.groupBy { normalize(it.editName.ifBlank { it.name }) }
        val (top, sub) = forImportedName(importedName, isIncome) ?: return byName[normalize(importedName)]?.first()
        val parents = byName[normalize(top.name)].orEmpty().filter { it.parentId == null }
        if (sub == null) return parents.firstOrNull()
        val named = byName[normalize(sub.name)].orEmpty()
        return named.firstOrNull { c -> parents.any { it.id == c.parentId } } ?: named.firstOrNull()
    }

    /**
     * Sets up the default categories once per vault. A vault with the first default set gets the
     * new names on its existing categories, so records, budgets and rules stay attached.
     * Categories the user deletes, renames or adds later are left alone.
     */
    fun prepare(vault: Vault) {
        if (vault.getSetting(KEY_VERSION) == VERSION) return
        val existing = vault.listCategories(null, null)
        val tops = existing.filter { it.parentId == null }.map { normalize(it.editName) }.toSet()
        if (tops.count { it in firstParents } >= 8) migrateFirstSet(vault) else create(vault)
        vault.setSetting(KEY_VERSION, VERSION)
    }

    private fun create(vault: Vault) {
        val existing = vault.listCategories(null, null)
        for (top in all) {
            val found = existing.firstOrNull { it.parentId == null && normalize(it.editName) == normalize(top.name) }
                ?: top.role?.let { role -> existing.firstOrNull { it.parentId == null && it.role == role } }
            val topId = found?.id ?: vault.createCategory(top.name, null, top.symbol, top.colorHex)
            if (top.role != null && found?.role != top.role) vault.setCategoryRole(topId, top.role)
            val taken = existing.filter { it.parentId == topId }.map { normalize(it.editName) }.toSet()
            for (child in top.children) {
                if (normalize(child.name) !in taken) vault.createCategory(child.name, topId, child.symbol, top.colorHex)
            }
        }
    }

    private fun migrateFirstSet(vault: Vault) {
        val inUse = vault.listWalletBudgets().flatMap { it.categoryIds }.toSet() +
            vault.listFilterTemplates().flatMap { it.includeCategoryIds + it.excludeCategoryIds }
        fun current() = vault.listCategories(null, null)
        fun find(name: String, parentId: Long?) =
            current().firstOrNull { it.parentId == parentId && normalize(it.editName) == normalize(name) }
        fun color(category: Category, new: String) = if (category.colorHex.uppercase() in firstColors) new else category.colorHex
        fun deleteIfUnused(id: Long) {
            val category = current().firstOrNull { it.id == id } ?: return
            val unused = category.transactionCount == 0u && category.budgetCents == null && id !in inUse &&
                current().none { it.parentId == id }
            if (unused) vault.deleteCategory(id)
        }

        val old = current()
        val oldTops = old.filter { it.parentId == null && normalize(it.editName) in firstParents }
        // 1. Top-level: the first match takes the new name, a second one is dissolved into it below
        val newTopOf = mutableMapOf<Long, Long>()
        for (category in oldTops) {
            val top = all.first { it.isCalled(normalize(category.editName)) }
            val target = find(top.name, null)
            if (target == null || target.id == category.id) {
                vault.updateCategory(category.id, top.name, null, top.symbol, color(category, top.colorHex))
                newTopOf[category.id] = category.id
            } else {
                newTopOf[category.id] = target.id
            }
            if (top.role != null && category.role != top.role) vault.setCategoryRole(newTopOf.getValue(category.id), top.role)
        }
        for (top in all) if (find(top.name, null) == null) {
            val id = vault.createCategory(top.name, null, top.symbol, top.colorHex)
            top.role?.let { vault.setCategoryRole(id, it) }
        }
        // 2. Subcategories: rename and move; where several old ones share a new name, used ones keep their own
        for (category in old.filter { it.parentId in newTopOf }) {
            val oldParent = oldTops.first { it.id == category.parentId }
            val match = forImportedName(category.editName, normalize(oldParent.editName) == "income")
            val top = match?.first
            val sub = match?.second
            val parentId = top?.let { find(it.name, null)?.id } ?: newTopOf.getValue(oldParent.id)
            val parentColor = current().first { it.id == parentId }.colorHex
            val taken = sub?.let { find(it.name, parentId) }
            if (sub != null && (taken == null || taken.id == category.id)) {
                vault.updateCategory(category.id, sub.name, parentId, sub.symbol, color(category, parentColor))
            } else {
                vault.updateCategory(category.id, category.editName, parentId, category.sfSymbol, color(category, parentColor))
                if (match != null) deleteIfUnused(category.id)
            }
        }
        // 3. Old top-level categories that were dissolved
        for ((oldId, newId) in newTopOf) if (oldId != newId) {
            deleteIfUnused(oldId)
            current().firstOrNull { it.id == oldId }?.let { left ->
                if (current().none { it.parentId == oldId }) {
                    val parentColor = current().first { it.id == newId }.colorHex
                    vault.updateCategory(oldId, left.editName, newId, left.sfSymbol, color(left, parentColor))
                }
            }
        }
        // 4. New subcategories the first set did not have
        for (top in all) {
            val id = find(top.name, null)?.id ?: continue
            for (child in top.children) if (find(child.name, id) == null) vault.createCategory(child.name, id, child.symbol, top.colorHex)
        }
    }
}
