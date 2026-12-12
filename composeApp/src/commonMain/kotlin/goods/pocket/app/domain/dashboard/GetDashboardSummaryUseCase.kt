package goods.pocket.app.domain.dashboard

import goods.pocket.app.domain.collection.CollectionEntry
import goods.pocket.app.domain.collection.InventoryCounts
import goods.pocket.app.domain.money.plusAmountOrNull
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
        val firstDay = LocalDate.parse("$monthFilter-01")
        val totals = monthlyTotals(
            entries = entries,
            month = monthFilter,
            currencyCode = currencyCode,
            previousMonth = firstDay.minus(DatePeriod(months = 1)).toString().take(7),
        )
        return HomeSummary(
            monthlySpend = totals.monthlySpend,
            previousMonthSpend = totals.previousMonthSpend,
            spendingBuckets = totals.spendingBuckets,
            totalItemCount = totals.totalItemCount,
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
        previousMonth: String? = null,
    ): MonthlyTotals {
        val inventory = InventoryCounts()
        var currentSpend: Long? = 0L
        var previousSpend: Long? = 0L
        val buckets = if (previousMonth != null) MutableList<Long?>(9) { 0L } else null

        for (entry in entries) {
            // Canceled orders still contribute to historical spending.
            if (entry.canceledAt == null) inventory.record(entry.status)
            if (entry.currencyCode != currencyCode) continue
            val amount = entry.recordedPrice ?: continue
            val date = entry.recordedDate ?: continue
            val recordedMonth = date.take(7)
            if (recordedMonth != month && recordedMonth != previousMonth) continue
            val day = date.isoCalendarDateOrNull()?.day ?: continue
            if (recordedMonth == previousMonth) {
                previousSpend = previousSpend.plusAmountOrNull(amount)
                continue
            }
            currentSpend = currentSpend.plusAmountOrNull(amount)
            if (buckets != null) {
                val index = ((day - 1) / 3).coerceAtMost(buckets.lastIndex)
                buckets[index] = buckets[index].plusAmountOrNull(amount)
            }
        }
        return MonthlyTotals(
            monthlySpend = currentSpend,
            ownedItemCount = inventory.owned,
            activePreorderCount = inventory.reserved,
            totalItemCount = inventory.total,
            previousMonthSpend = previousSpend,
            spendingBuckets = buckets.orEmpty(),
        )
    }
}

internal data class MonthlyTotals(
    val monthlySpend: Long?,
    val ownedItemCount: Int,
    val activePreorderCount: Int,
    val totalItemCount: Int,
    val previousMonthSpend: Long?,
    val spendingBuckets: List<Long?>,
)
