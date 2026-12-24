package goods.pocket.app.domain

import goods.pocket.app.domain.collection.CollectionEntry
import goods.pocket.app.domain.collection.CollectionEntryStatus
import goods.pocket.app.domain.dashboard.GetDashboardSummaryUseCase
import goods.pocket.app.domain.money.plusAmountOrNull
import goods.pocket.app.presentation.collection.collectionSummary
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class SpendingOverflowTest {
    @Test
    fun signedBoundarySumsDoNotWrapOrReplaceValidZero() {
        assertEquals(0L, 0L.plusAmountOrNull(0L))
        assertEquals(Long.MAX_VALUE, Long.MAX_VALUE.plusAmountOrNull(0L))
        assertEquals(Long.MIN_VALUE, Long.MIN_VALUE.plusAmountOrNull(0L))
        assertNull(Long.MIN_VALUE.plusAmountOrNull(-1L))
        assertNull(Long.MAX_VALUE.plusAmountOrNull(1L))
        assertNull(null.plusAmountOrNull(1L))
    }

    @Test
    fun overflowIsExplicitForTheMonthAndBucketInsteadOfWrappingNegative() {
        val entries = listOf(entry("a", Long.MAX_VALUE), entry("b", 1L))
        val summary = GetDashboardSummaryUseCase()(entries, "2026-11")
        assertNull(summary.monthlySpend)
        assertNull(summary.spendingBuckets.first())
        assertNull(collectionSummary(entries).totalPurchaseAmount)
        assertEquals(0L, summary.previousMonthSpend)
    }

    @Test
    fun overflowingMonthDoesNotTurnIndividuallyValidBucketsIntoNegativeNumbers() {
        val entries = listOf(entry("a", Long.MAX_VALUE), entry("b", 1L, "2026-11-04"))
        val summary = GetDashboardSummaryUseCase()(entries, "2026-11")
        assertNull(summary.monthlySpend)
        assertEquals(Long.MAX_VALUE, summary.spendingBuckets[0])
        assertEquals(1L, summary.spendingBuckets[1])
    }

    @Test
    fun previousMonthOverflowDoesNotInvalidateThisMonthOrLoseTheStoredPrices() {
        val entries = listOf(
            entry("a", Long.MAX_VALUE, "2026-10-01"),
            entry("b", 1L, "2026-10-01"),
            entry("c", 12000L),
        )
        val summary = GetDashboardSummaryUseCase()(entries, "2026-11")
        assertEquals(12000L, summary.monthlySpend)
        assertNull(summary.previousMonthSpend)
        assertEquals(Long.MAX_VALUE, entries.first().purchasePrice)
    }

    @Test
    fun maximumRepresentableSumAndEmptySumRemainValid() {
        val entries = listOf(entry("a", Long.MAX_VALUE - 1), entry("b", 1L))
        assertEquals(Long.MAX_VALUE, GetDashboardSummaryUseCase()(entries, "2026-11").monthlySpend)
        assertEquals(Long.MAX_VALUE, collectionSummary(entries).totalPurchaseAmount)
        assertEquals(0L, GetDashboardSummaryUseCase()(emptyList(), "2026-11").monthlySpend)
    }

    private fun entry(id: String, amount: Long, date: String = "2026-11-01") = CollectionEntry(
        id = id,
        name = "Figure",
        category = "goods",
        status = CollectionEntryStatus.OWNED,
        purchasePrice = amount,
        purchaseDate = date,
        createdAt = "2026-11-01T09:00:00Z",
        updatedAt = "2026-11-01T09:00:00Z",
    )
}
