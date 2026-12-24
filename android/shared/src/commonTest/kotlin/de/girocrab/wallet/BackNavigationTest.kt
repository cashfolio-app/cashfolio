package de.girocrab.wallet

import de.girocrab.wallet.model.RecordFilterDirection
import de.girocrab.wallet.model.StatsTab
import de.girocrab.wallet.model.WalletTab
import de.girocrab.wallet.model.WalletUiState
import de.girocrab.wallet.model.activeFilters
import de.girocrab.wallet.model.place
import de.girocrab.wallet.model.previous
import de.girocrab.wallet.model.toTab
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class BackNavigationTest {
    private fun WalletUiState.link(tab: WalletTab, categoryId: Long? = null) = copy(
        returnPlaces = returnPlaces + place(categoryId),
        selectedTab = tab,
        filterIncludeCategoryIds = if (categoryId != null) setOf(categoryId) else filterIncludeCategoryIds,
    )

    @Test
    fun backRetracesTheWayFromHomeToTheRecordsOfACategory() {
        val home = WalletUiState(selectedAccountIds = setOf(3L), filterIncludeCategoryIds = setOf(1L))
        val category = home.link(WalletTab.STATS).copy(statsCategoryId = 7L)
        val records = category.link(WalletTab.RECORDS, 8L).copy(searchQuery = "rewe")

        val noSearch = assertNotNull(records.previous())
        assertEquals(WalletTab.RECORDS to "", noSearch.selectedTab to noSearch.searchQuery)
        val back = assertNotNull(noSearch.previous())
        assertEquals(category, back, "The same category with the same filters")
        val spending = assertNotNull(back.previous())
        assertEquals(WalletTab.STATS to null, spending.selectedTab to spending.statsCategoryId)
        val start = assertNotNull(spending.previous())
        assertEquals(home, start)
        val unfiltered = assertNotNull(start.previous())
        assertEquals(emptySet(), unfiltered.selectedAccountIds)
        assertNull(unfiltered.previous(), "Only now back leaves the app")
    }

    @Test
    fun tabsReturnToHomeAndForgetTheWay() {
        val linked = WalletUiState(filterIncludeCategoryIds = setOf(1L)).link(WalletTab.RECORDS, 8L)
        val planning = linked.toTab(WalletTab.PLANNING)
        assertEquals(setOf(1L), planning.filterIncludeCategoryIds, "The filter of the link ends")
        assertEquals(WalletTab.HOME, planning.previous()?.selectedTab)
        val own = linked.copy(filterIncludeCategoryIds = setOf(5L)).toTab(WalletTab.STATS)
        assertEquals(setOf(5L), own.filterIncludeCategoryIds, "The user's own filter stays")
        val netWorth = WalletUiState(selectedTab = WalletTab.STATS, selectedStatsTab = StatsTab.NET_WORTH, statsCategoryId = 7L)
        assertEquals(WalletTab.HOME, netWorth.previous()?.selectedTab, "A category hidden on another view is no step")
    }

    @Test
    fun eachFilterInUseCanBeRemovedOnItsOwn() {
        val state = WalletUiState(
            selectedAccountIds = setOf(1L, 2L, 3L, 4L),
            filterExcludeCategoryIds = setOf(5L, 6L),
            recordDirection = RecordFilterDirection.EXPENSE,
            filterChecked = false,
        )
        val filters = state.activeFilters(forRecords = true)
        assertEquals(listOf("4 accounts", "Deleted entry", "Deleted entry", "Expenses", "New"), filters.map { it.label })
        assertEquals(state.copy(selectedAccountIds = emptySet()), filters[0].remove(state))
        assertEquals(state.copy(filterExcludeCategoryIds = setOf(6L)), filters[1].remove(state))
        assertEquals(WalletUiState(), filters.fold(state) { s, f -> f.remove(s) })
        assertEquals(3, state.activeFilters(forRecords = false).size, "Statistics ignore type and status")
    }
}
