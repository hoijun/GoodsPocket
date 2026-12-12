package goods.pocket.app.domain

import goods.pocket.app.domain.collection.CollectionEntry
import goods.pocket.app.domain.collection.CollectionEntryStatus
import goods.pocket.app.domain.collection.ReservationDetails
import goods.pocket.app.domain.dashboard.ActivityKind
import goods.pocket.app.domain.dashboard.GetDashboardSummaryUseCase
import goods.pocket.app.domain.dashboard.GetRecentActivitiesUseCase
import kotlin.test.Test
import kotlin.test.assertEquals

class DashboardContractTest {
    private val dashboard = GetDashboardSummaryUseCase()

    @Test
    fun malformedLegacyDatesAffectNeitherMonthAndPreserveInventoryCounts() {
        val purchase = CollectionEntry(
            id = "purchase",
            name = "Goods",
            category = "goods",
            status = CollectionEntryStatus.OWNED,
            purchasePrice = 1000,
            purchaseDate = "2028-02-29",
            createdAt = "2028-02-29T00:00:00Z",
            updatedAt = "2028-02-29T00:00:00Z",
        )
        val reservation = purchase.copy(
            id = "reservation",
            status = CollectionEntryStatus.RESERVED,
            reservation = ReservationDetails(orderDate = "2028-01-31", totalPrice = 5000),
        )
        val entries = listOf(
            purchase,
            reservation,
            purchase.copy(id = "invalid", purchaseDate = "2028-02-30"),
            reservation.copy(
                id = "invalid-order",
                reservation = ReservationDetails(orderDate = "2028-01-32", totalPrice = 8000),
            ),
        )

        val result = dashboard(entries, "2028-02")

        assertEquals(1000L, result.monthlySpend)
        assertEquals(5000L, result.previousMonthSpend)
        assertEquals(List(8) { 0L } + 1000L, result.spendingBuckets)
        assertEquals(2, result.ownedItemCount)
        assertEquals(2, result.activePreorderCount)
    }

    @Test
    fun `planned cleanup is not counted as owned`() {
        val entry = CollectionEntry(
            id = "cleanup",
            name = "Goods",
            category = "goods",
            status = CollectionEntryStatus.PLANNED_CLEANUP,
            createdAt = "2026-10-01T00:00:00Z",
            updatedAt = "2026-10-01T00:00:00Z",
        )
        assertEquals(
            0,
            dashboard(listOf(entry), "2026-10").ownedItemCount,
        )
    }

    @Test
    fun `receipt retains reservation spending month and excludes duplicate purchase amount`() {
        val reservation = CollectionEntry(
            id = "one", name = "Goods", category = "goods", status = CollectionEntryStatus.OWNED,
            purchasePrice = 4000, purchaseDate = "2026-10-04", createdAt = "2026-09-30T00:00:00Z",
            updatedAt = "2026-10-04T00:00:00Z",
            reservation = ReservationDetails(
                orderDate = "2026-09-30",
                totalPrice = 20000,
                receivedAt = "2026-10-04T00:00:00Z",
            ),
        )
        val result = dashboard(listOf(reservation), "2026-10")
        assertEquals(0L, result.monthlySpend)
        assertEquals(20000L, result.previousMonthSpend)
        assertEquals(1, result.ownedItemCount)
    }

    @Test
    fun `canceled reservation remains in historical totals but not active counts`() {
        val canceled = CollectionEntry(
            id = "one",
            name = "Goods",
            category = "goods",
            status = CollectionEntryStatus.RESERVED,
            createdAt = "2025-12-31T00:00:00Z",
            updatedAt = "2026-01-01T00:00:00Z",
            canceledAt = "2026-01-01T00:00:00Z",
            reservation = ReservationDetails(orderDate = "2025-12-31", totalPrice = 10000),
        )
        val result = dashboard(listOf(canceled), "2026-01")
        assertEquals(10000L, result.previousMonthSpend)
        assertEquals(0, result.activePreorderCount)
        val december = dashboard(listOf(canceled), "2025-12")
        assertEquals(10000L, december.spendingBuckets.last())
    }

    @Test
    fun `missing reservation date or amount does not fall back to purchase fields`() {
        val missingDate = CollectionEntry(
            id = "missing-date",
            name = "Goods",
            category = "goods",
            status = CollectionEntryStatus.RESERVED,
            purchaseDate = "2026-10-04",
            purchasePrice = 30000,
            reservation = ReservationDetails(totalPrice = 20000),
            createdAt = "2026-10-04T00:00:00Z",
            updatedAt = "2026-10-04T00:00:00Z",
        )
        val missingAmount = missingDate.copy(
            id = "missing-amount",
            reservation = ReservationDetails(orderDate = "2026-10-04"),
        )

        val result = dashboard(listOf(missingDate, missingAmount), "2026-10")

        assertEquals(0L, result.monthlySpend)
        assertEquals(List(9) { 0L }, result.spendingBuckets)
    }

    @Test
    fun `recent activities preserve identity and receipt metadata while excluding cancellation`() {
        val reserved = CollectionEntry(
            id = "reserved",
            name = "Goods",
            category = "goods",
            status = CollectionEntryStatus.RESERVED,
            reservationStore = "Store",
            seriesName = "Series",
            reservation = ReservationDetails(orderDate = "2026-10-01"),
            createdAt = "2026-10-01T00:00:00Z",
            updatedAt = "2026-10-01T00:00:00Z",
        )
        val received = reserved.copy(
            id = "received",
            status = CollectionEntryStatus.OWNED,
            reservation = reserved.reservation?.copy(receivedAt = "2026-10-04T00:00:00Z"),
            updatedAt = "2026-10-04T00:00:00Z",
        )
        val canceled = reserved.copy(
            id = "canceled",
            canceledAt = "2026-10-05T00:00:00Z",
            updatedAt = "2026-10-05T00:00:00Z",
        )

        val result = GetRecentActivitiesUseCase()(listOf(reserved, canceled, received), 2)

        assertEquals(listOf("received", "reserved"), result.map { it.id })
        assertEquals(listOf(ActivityKind.RECEIVED, ActivityKind.RESERVED), result.map { it.kind })
        assertEquals(received.updatedAt, result.first().happenedAt)
        assertEquals("Store", result.first().storeName)
        assertEquals("Series", result.first().seriesName)
    }
}
