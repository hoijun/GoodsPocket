package goods.pocket.app.presentation.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import goods.pocket.app.domain.collection.CollectionEntry
import goods.pocket.app.domain.collection.CollectionRepository
import goods.pocket.app.domain.dashboard.ActivityRecord
import goods.pocket.app.domain.dashboard.GetDashboardSummaryUseCase
import goods.pocket.app.domain.dashboard.GetRecentActivitiesUseCase
import goods.pocket.app.domain.event.EventRepository
import goods.pocket.app.domain.event.isUpcomingOn
import goods.pocket.app.domain.service.AppClock
import goods.pocket.app.presentation.common.async.FeatureObservation
import goods.pocket.app.presentation.time.DailyProjection
import goods.pocket.app.presentation.time.MonthlyProjection
import goods.pocket.app.presentation.time.combineForSameMonth
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

class HomeViewModel(
    collectionRepository: CollectionRepository,
    eventRepository: EventRepository,
    clock: AppClock,
    scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate),
    date: StateFlow<String> = MutableStateFlow(clock.currentDate()),
    private val dashboard: GetDashboardSummaryUseCase,
    private val activities: GetRecentActivitiesUseCase,
    currencyCode: StateFlow<String?> = MutableStateFlow("KRW"),
) : ViewModel(scope) {
    private val content =
        FeatureObservation(viewModelScope, HomeUiState(currentDate = clock.currentDate())) {
            val collection = collectionRepository.observeAllEntries().map { entries ->
                HomeCollection(entries, activities.fromNewestFirst(entries, 5))
            }
            val month = date.map { it.take(7) }.distinctUntilChanged()
            val summary = combine(collection, month, currencyCode) { snapshot, currentMonth, code ->
                val totals = dashboard(
                    snapshot.entries,
                    currentMonth,
                    snapshot.recent,
                    code ?: "KRW",
                )
                MonthlyProjection(currentMonth, totals)
            }
            val upcoming = combine(eventRepository.observeEvents(), date) { events, today ->
                val next = events.filter { it.isUpcomingOn(today) }.sortedBy { it.targetDate }
                DailyProjection(today, next.take(3))
            }
            combineForSameMonth(summary, upcoming) { totals, events, today ->
                HomeUiState(
                    summary = totals,
                    upcomingEvents = events,
                    currentDate = today,
                    isLoading = false,
                )
            }
        }

    val state: StateFlow<HomeUiState> = content.state.map { data ->
        data.value.copy(
            isLoading = data.isLoading,
            hasLoadFailure = data.hasFailure,
            hasLoaded = data.hasLoaded,
        )
    }.stateIn(
        viewModelScope,
        SharingStarted.Eagerly,
        HomeUiState(currentDate = clock.currentDate()),
    )

    fun retryLoad() = content.retry()
}

private data class HomeCollection(
    val entries: List<CollectionEntry>,
    val recent: List<ActivityRecord>,
)
