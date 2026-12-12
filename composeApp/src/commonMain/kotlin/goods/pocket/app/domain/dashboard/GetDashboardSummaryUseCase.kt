package goods.pocket.app.domain.dashboard

import goods.pocket.app.domain.collection.CollectionEntry
import goods.pocket.app.domain.collection.CollectionEntryStatus
import goods.pocket.app.domain.money.sumAmountsOrNull
import goods.pocket.app.domain.service.isoCalendarDateOrNull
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
        val records = spendingRecords(entries, currencyCode, monthFilter, previousMonth)
        val currentRecords = records.filter { it.month == monthFilter }
        val totals = totals(entries, currentRecords)
        val buckets = currentRecords.groupBy { record ->
            ((record.day - 1) / 3).coerceAtMost(8)
        }
        return HomeSummary(
            monthlySpend = totals.monthlySpend,
            previousMonthSpend = records.filter {
                it.month == previousMonth
            }.map { it.amount }.sumAmountsOrNull(),
            spendingBuckets = List(9) { index ->
                buckets[index].orEmpty().map { it.amount }.sumAmountsOrNull()
            },
            ownedItemCount = totals.ownedItemCount,
            activePreorderCount = totals.activePreorderCount,
            recentActivities = recentActivities,
            currencyCode = currencyCode,
        )
    }

    internal fun monthlyTotals(
        entries: List<CollectionEntry>,
        month: String,
        currencyCode: String,
    ): MonthlyTotals = totals(entries, spendingRecords(entries, currencyCode, month))

    private fun totals(
        entries: List<CollectionEntry>,
        records: List<SpendingRecord>,
    ): MonthlyTotals = MonthlyTotals(
        monthlySpend = records.map { it.amount }.sumAmountsOrNull(),
        ownedItemCount = entries.count {
            it.canceledAt == null && it.status == CollectionEntryStatus.OWNED
        },
        activePreorderCount = entries.count {
            it.canceledAt == null && it.status == CollectionEntryStatus.RESERVED
        },
    )

    private fun spendingRecords(
        entries: List<CollectionEntry>,
        currencyCode: String,
        currentMonth: String,
        previousMonth: String? = null,
    ): List<SpendingRecord> = entries.mapNotNull { entry ->
        if (entry.currencyCode != currencyCode) return@mapNotNull null
        val reservation = entry.reservation
        val date = if (reservation != null) reservation.orderDate else entry.purchaseDate
        val month = date?.take(7) ?: return@mapNotNull null
        if (month != currentMonth && month != previousMonth) return@mapNotNull null
        val parsed = date.isoCalendarDateOrNull() ?: return@mapNotNull null
        SpendingRecord(month, parsed.day, entry.recordedPrice ?: 0L)
    }
}

internal data class MonthlyTotals(
    val monthlySpend: Long?,
    val ownedItemCount: Int,
    val activePreorderCount: Int,
)

private data class SpendingRecord(val month: String, val day: Int, val amount: Long)
