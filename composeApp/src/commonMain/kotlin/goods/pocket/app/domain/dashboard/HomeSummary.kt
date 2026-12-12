package goods.pocket.app.domain.dashboard

data class HomeSummary(
    val monthlySpend: Long?,
    val previousMonthSpend: Long?,
    val spendingBuckets: List<Long?>,
    val totalItemCount: Int,
    val ownedItemCount: Int,
    val activePreorderCount: Int,
    val recentActivities: List<ActivityRecord>,
    val currencyCode: String = "KRW",
)
