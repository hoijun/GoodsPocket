package goods.pocket.app.domain

import goods.pocket.app.domain.collection.CollectionEntry
import goods.pocket.app.domain.collection.CollectionEntryStatus
import goods.pocket.app.domain.collection.ReservationDetails
import goods.pocket.app.domain.dashboard.GetDashboardSummaryUseCase
import goods.pocket.app.presentation.collection.collectionSummary
import kotlin.test.Test
import kotlin.test.assertEquals

class CurrencySummaryTest {
    @Test
    fun dashboardTotalsOnlySelectedCurrencyWhileCountsIncludeAllCurrencies() {
        val entries = listOf(
            entry("won", "KRW", 10000),
            entry("dollar", "USD", 15),
            entry("previous", "USD", 5).copy(purchaseDate = "2026-09-30"),
            entry("reserved", "EUR", 20).copy(status = CollectionEntryStatus.RESERVED),
        )
        val summary = GetDashboardSummaryUseCase()(entries, "2026-10", currencyCode = "USD")
        assertEquals(15L, summary.monthlySpend)
        assertEquals(5L, summary.previousMonthSpend)
        assertEquals(15L, summary.spendingBuckets.sumOf { it ?: 0L })
        assertEquals(3, summary.ownedItemCount)
        assertEquals(1, summary.activePreorderCount)
        assertEquals("USD", summary.currencyCode)
    }

    @Test
    fun collectionTotalKeepsReceivedReservationAmountInItsStoredCurrency() {
        val entries = listOf(
            entry("won", "KRW", 10000),
            entry("received", "USD", 999).copy(
                reservation = ReservationDetails(totalPrice = 25, orderDate = "2026-10-01"),
            ),
        )
        val summary = collectionSummary(entries, "USD")
        assertEquals(25L, summary.totalPurchaseAmount)
        assertEquals(2, summary.ownedCount)
    }

    private fun entry(id: String, currency: String, amount: Long) = CollectionEntry(
        id = id,
        name = "Fixture",
        category = "goods",
        status = CollectionEntryStatus.OWNED,
        currencyCode = currency,
        purchasePrice = amount,
        purchaseDate = "2026-10-01",
        createdAt = "2026-10-01T00:00:00Z",
        updatedAt = "2026-10-01T00:00:00Z",
    )
}
