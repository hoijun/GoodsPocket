package goods.pocket.app.presentation.my

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import goods.pocket.app.domain.collection.CollectionRepository
import goods.pocket.app.domain.dashboard.GetDashboardSummaryUseCase
import goods.pocket.app.domain.event.EventRepository
import goods.pocket.app.domain.event.isUpcomingOn
import goods.pocket.app.domain.service.AppClock
import goods.pocket.app.presentation.common.async.FeatureObservation
import goods.pocket.app.presentation.my.MyPageUiModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

class MyViewModel(
    collectionRepository: CollectionRepository,
    eventRepository: EventRepository,
    clock: AppClock,
    scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate),
    date: kotlinx.coroutines.flow.StateFlow<String> = kotlinx.coroutines.flow.MutableStateFlow(
        clock.currentDate(),
    ),
    private val dashboard: GetDashboardSummaryUseCase,
    currencyCode: StateFlow<String?> = MutableStateFlow("KRW"),
) : ViewModel(scope) {
    private val content = FeatureObservation(viewModelScope, MyPageUiModel()) {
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
            val summary = dashboard(entries, today.take(7), currencyCode = currency ?: "KRW")
            MyPageUiModel(
                ownedItemCount = summary.ownedItemCount,
                activePreorderCount = summary.activePreorderCount,
                monthlySpend = summary.monthlySpend,
                currencyCode = summary.currencyCode,
                upcomingEventCount = events.count { it.isUpcomingOn(today) },
            )
        }
    }
    val state: kotlinx.coroutines.flow.StateFlow<MyUiState> = content.state.map {
        MyUiState(it.value, it.isLoading, it.hasFailure, it.hasLoaded)
    }
        .stateIn(viewModelScope, SharingStarted.Eagerly, MyUiState())

    fun retryLoad() = content.retry()
}
