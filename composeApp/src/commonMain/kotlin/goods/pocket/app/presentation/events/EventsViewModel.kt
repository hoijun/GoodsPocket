package goods.pocket.app.presentation.events

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import goods.pocket.app.domain.event.Event
import goods.pocket.app.domain.event.EventRepository
import goods.pocket.app.domain.event.EventType
import goods.pocket.app.domain.service.AppClock
import goods.pocket.app.presentation.common.async.FeatureCommand
import goods.pocket.app.presentation.common.async.FeatureObservation
import goods.pocket.app.presentation.common.async.PendingSavedContent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class EventsViewModel(
    private val repository: EventRepository,
    private val clock: AppClock,
    scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate),
    date: kotlinx.coroutines.flow.StateFlow<String> = MutableStateFlow(clock.currentDate()),
) : ViewModel(scope) {
    private val content =
        FeatureObservation(viewModelScope, emptyList<Event>(), repository::observeEvents)
    private val filter = MutableStateFlow<EventType?>(null)
    private val savedEvents = MutableStateFlow<Map<String, PendingSavedContent<Event>>>(emptyMap())
    val command: FeatureCommand = FeatureCommand(viewModelScope)
    val state: kotlinx.coroutines.flow.StateFlow<EventsUiState> = combine(
        content.state,
        filter,
        command.state,
        date,
        savedEvents,
    ) {
            data,
            type,
            command,
            today,
            saved,
        ->
        EventsUiState(
            data.value,
            type,
            today,
            data.isLoading,
            data.hasFailure,
            command,
            saved.mapValues { it.value.value },
            hasLoaded = data.hasLoaded,
        )
    }.stateIn(
        viewModelScope,
        SharingStarted.Eagerly,
        EventsUiState(currentDate = clock.currentDate()),
    )

    init {
        viewModelScope.launch {
            combine(content.state, savedEvents) { observed, saved ->
                saved.filterValues { pending ->
                    observed.version > pending.observationVersion ||
                        observed.value.any { it == pending.value }
                }
            }.collect { acknowledged ->
                savedEvents.update { pending ->
                    pending.filterNot { (id, saved) -> acknowledged[id] == saved }
                }
            }
        }
    }

    fun updateType(type: EventType?) {
        filter.value = type
    }

    fun retryLoad() = content.retry()

    fun acceptSaved(id: String, event: Event?, isNew: Boolean = false) {
        if (event != null) {
            savedEvents.update {
                it + (id to PendingSavedContent(event, content.state.value.version))
            }
            content.retry()
        } else {
            savedEvents.update { it - id }
            content.retry(content.state.value.value.filterNot { it.id == id })
        }
        if (isNew) filter.value = null
    }

    fun delete(id: String, onSuccess: () -> Unit) {
        command.run(onSuccess = {
            savedEvents.update { it - id }
            content.retry(content.state.value.value.filterNot { it.id == id })
            onSuccess()
        }) { repository.deleteEvent(id) }
    }
}
