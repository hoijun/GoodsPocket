package goods.pocket.app.presentation.my

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import goods.pocket.app.domain.collection.CollectionRepository
import goods.pocket.app.domain.dashboard.GetDashboardSummaryUseCase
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

class MyViewModel(
    collectionRepository: CollectionRepository,
    eventRepository: EventRepository,
    clock: AppClock,
    scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate),
    date: StateFlow<String> = MutableStateFlow(clock.currentDate()),
    private val dashboard: GetDashboardSummaryUseCase,
    currencyCode: StateFlow<String?> = MutableStateFlow("KRW"),
) : ViewModel(scope) {
    private val content = FeatureObservation(viewModelScope, MyPageUiModel()) {
        val month = date.map { it.take(7) }.distinctUntilChanged()
        val entries = collectionRepository.observeAllEntries()
        val profile = combine(entries, month, currencyCode) { items, currentMonth, code ->
            val currency = code ?: "KRW"
            val totals = dashboard.monthlyTotals(items, currentMonth, currency)
            val model = MyPageUiModel(
                ownedItemCount = totals.ownedItemCount,
                activePreorderCount = totals.activePreorderCount,
                monthlySpend = totals.monthlySpend,
                currencyCode = currency,
            )
            MonthlyProjection(currentMonth, model)
        }
        val upcoming = combine(eventRepository.observeEvents(), date) { events, today ->
            DailyProjection(today, events.count { it.isUpcomingOn(today) })
        }
        combineForSameMonth(profile, upcoming) { model, count, _ ->
            model.copy(upcomingEventCount = count)
        }
    }

    val state: StateFlow<MyUiState> = content.state.map {
        MyUiState(it.value, it.isLoading, it.hasFailure, it.hasLoaded)
    }
        .stateIn(viewModelScope, SharingStarted.Eagerly, MyUiState())

    fun retryLoad() = content.retry()
}
