package goods.pocket.app.presentation.home

import goods.pocket.app.domain.dashboard.HomeSummary
import goods.pocket.app.domain.event.Event

data class HomeUiState(
    val summary: HomeSummary = HomeSummary(
        monthlySpend = 0,
        previousMonthSpend = 0,
        spendingBuckets = List(9) { 0L },
        totalItemCount = 0,
        ownedItemCount = 0,
        activePreorderCount = 0,
        recentActivities = emptyList(),
    ),
    val upcomingEvents: List<Event> = emptyList(),
    val currentDate: String = "",
    val isLoading: Boolean = true,
    val hasLoadFailure: Boolean = false,
    val hasLoaded: Boolean = false,
)
