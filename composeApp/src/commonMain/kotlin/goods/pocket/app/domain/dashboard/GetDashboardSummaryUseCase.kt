package goods.pocket.app.domain.dashboard

import goods.pocket.app.domain.collection.CollectionEntry
import goods.pocket.app.domain.collection.CollectionEntryStatus
import goods.pocket.app.domain.money.sumAmountsOrNull
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.minus

class GetDashboardSummaryUseCase {
    operator fun invoke(
        entries: List<CollectionEntry>,
        monthFilter: String,
        recentActivities: List<ActivityRecord> = emptyList(),
        currencyCode: String = "KRW",
    ): HomeSummary {
        val previousMonth = LocalDate.parse(
            "$monthFilter-01",
        ).minus(DatePeriod(months = 1)).toString().take(7)
        val records = entries.filter { it.currencyCode == currencyCode }.mapNotNull { entry ->
            val reservation = entry.reservation
            val date = if (reservation != null) reservation.orderDate else entry.purchaseDate
            val amount = entry.recordedPrice
            date?.let { SpendingRecord(it, amount ?: 0L) }
        }
        val currentRecords = records.filter { it.date.startsWith(monthFilter) }
        val buckets = currentRecords.groupBy { record ->
            val date = LocalDate.parse(record.date)
            ((date.day - 1) / 3).coerceAtMost(8)
        }
        val visible = entries.filter { it.canceledAt == null }
        return HomeSummary(
            monthlySpend = currentRecords.map { it.amount }.sumAmountsOrNull(),
            previousMonthSpend = records.filter {
                it.date.startsWith(previousMonth)
            }.map { it.amount }.sumAmountsOrNull(),
            spendingBuckets = List(9) { index ->
                buckets[index].orEmpty().map { it.amount }.sumAmountsOrNull()
            },
            ownedItemCount = visible.count { it.status == CollectionEntryStatus.OWNED },
            activePreorderCount = visible.count { it.status == CollectionEntryStatus.RESERVED },
            recentActivities = recentActivities,
            currencyCode = currencyCode,
        )
    }
}

private data class SpendingRecord(val date: String, val amount: Long)
