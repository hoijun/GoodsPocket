package goods.pocket.app.presentation.events

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import goods.pocket.app.domain.event.Event
import goods.pocket.app.domain.event.EventRepository
import goods.pocket.app.domain.event.EventType
import goods.pocket.app.domain.service.AppClock
import goods.pocket.app.domain.service.IdGenerator
import goods.pocket.app.presentation.common.async.FeatureCommand
import goods.pocket.app.presentation.common.async.FeatureObservation
import goods.pocket.app.presentation.common.async.PendingSavedContent
import goods.pocket.app.presentation.events.editor.EventDraft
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
    private val ids: IdGenerator,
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
    private var newEventId: String? = null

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

    fun beginCreate() {
        newEventId = ids.generate("event")
        command.cancel()
    }

    fun save(draft: EventDraft, eventId: String? = null, onSuccess: (String) -> Unit) {
        if (!draft.canSubmit || command.state.value.isRunning) return
        val existing = eventId?.let { id -> state.value.event(id) }
        if (eventId != null && existing == null) return
        val id = eventId ?: newEventId ?: ids.generate("event").also { newEventId = it }
        val now = clock.currentTimestamp()
        val event = (
            existing ?: Event(
                id = id,
                title = draft.title.trim(),
                targetDate = draft.targetDate.trim(),
                eventType = draft.eventType,
                createdAt = now,
                updatedAt = now,
            )
            ).copy(
            title = draft.title.trim(),
            targetDate = draft.targetDate.trim(),
            eventType = draft.eventType,
            locationOrStore = draft.locationOrStore.trim().ifBlank { null },
            memo = draft.memo.trim().ifBlank { null },
            relatedEntryId = draft.relatedEntryId,
            updatedAt = now,
        )
        var saved: Event? = null
        command.run(onSuccess = {
            val persisted = saved
            if (persisted != null) {
                savedEvents.update {
                    it + (id to PendingSavedContent(persisted, content.state.value.version))
                }
                content.retry()
            } else {
                savedEvents.update { it - id }
                content.retry(content.state.value.value.filterNot { it.id == id })
            }
            if (eventId == null) {
                newEventId = null
                filter.value = null
            }
            onSuccess(id)
        }) {
            saved = if (eventId == null) {
                repository.saveEvent(event)
                event
            } else {
                repository.updateEventDetails(event)
            }
        }
    }

    fun delete(id: String, onSuccess: () -> Unit) {
        command.run(onSuccess = {
            savedEvents.update { it - id }
            content.retry(content.state.value.value.filterNot { it.id == id })
            onSuccess()
        }) { repository.deleteEvent(id) }
    }
}
