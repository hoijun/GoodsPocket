package goods.pocket.app.presentation.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import goods.pocket.app.domain.collection.CollectionRepository
import goods.pocket.app.domain.dashboard.GetDashboardSummaryUseCase
import goods.pocket.app.domain.dashboard.GetRecentActivitiesUseCase
import goods.pocket.app.domain.event.EventRepository
import goods.pocket.app.domain.event.isUpcomingOn
import goods.pocket.app.domain.service.AppClock
import goods.pocket.app.presentation.common.async.FeatureObservation
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

class HomeViewModel(
    collectionRepository: CollectionRepository,
    eventRepository: EventRepository,
    clock: AppClock,
    scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate),
    date: kotlinx.coroutines.flow.StateFlow<String> = kotlinx.coroutines.flow.MutableStateFlow(
        clock.currentDate(),
    ),
    private val dashboard: GetDashboardSummaryUseCase,
    private val activities: GetRecentActivitiesUseCase,
    currencyCode: StateFlow<String?> = MutableStateFlow("KRW"),
) : ViewModel(scope) {
    private val content =
        FeatureObservation(viewModelScope, HomeUiState(currentDate = clock.currentDate())) {
            combine(
                collectionRepository.observeAllEntries(),
                eventRepository.observeEvents(),
                date,
                currencyCode,
            ) {
                    entries,
                    events,
                    today,
                    currency,
                ->
                HomeUiState(
                    summary = dashboard(
                        entries,
                        today.take(7),
                        activities(entries, 5),
                        currencyCode = currency ?: "KRW",
                    ),
                    upcomingEvents = events.filter { it.isUpcomingOn(today) }
                        .sortedBy { it.targetDate }.take(3),
                    currentDate = today,
                    isLoading = false,
                )
            }
        }
    val state: kotlinx.coroutines.flow.StateFlow<HomeUiState> = content.state.map { data ->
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
