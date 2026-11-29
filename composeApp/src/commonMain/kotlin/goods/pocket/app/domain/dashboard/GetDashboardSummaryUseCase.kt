package goods.pocket.app.domain.dashboard

import goods.pocket.app.domain.collection.CollectionEntry
import goods.pocket.app.domain.collection.CollectionEntryStatus
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.minus

class GetDashboardSummaryUseCase {
    operator fun invoke(
        entries: List<CollectionEntry>,
        monthFilter: String,
        recentActivities: List<ActivityRecord> = emptyList(),
    ): HomeSummary {
        val previousMonth = LocalDate.parse(
            "$monthFilter-01",
        ).minus(DatePeriod(months = 1)).toString().take(7)
        val records = entries.mapNotNull { entry ->
            val reservation = entry.reservation
            val date = if (reservation != null) reservation.orderDate else entry.purchaseDate
            val amount = if (reservation != null) reservation.totalPrice else entry.purchasePrice
            date?.let { SpendingRecord(it, amount ?: 0L) }
        }
        val currentRecords = records.filter { it.date.startsWith(monthFilter) }
        val buckets = MutableList(9) { 0L }
        currentRecords.forEach { record ->
            val date = LocalDate.parse(record.date)
            val index = ((date.day - 1) / 3).coerceAtMost(8)
            buckets[index] += record.amount
        }
        val visible = entries.filter { it.canceledAt == null }
        return HomeSummary(
            monthlySpend = currentRecords.sumOf { it.amount },
            previousMonthSpend = records.filter {
                it.date.startsWith(previousMonth)
            }.sumOf { it.amount },
            spendingBuckets = buckets,
            ownedItemCount = visible.count { it.status == CollectionEntryStatus.OWNED },
            activePreorderCount = visible.count { it.status == CollectionEntryStatus.RESERVED },
            recentActivities = recentActivities,
        )
    }
}

private data class SpendingRecord(val date: String, val amount: Long)
