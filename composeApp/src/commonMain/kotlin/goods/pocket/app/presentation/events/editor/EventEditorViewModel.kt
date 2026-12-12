package goods.pocket.app.presentation.events.editor

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import goods.pocket.app.domain.event.Event
import goods.pocket.app.domain.event.EventRepository
import goods.pocket.app.domain.service.AppClock
import goods.pocket.app.domain.service.IdGenerator
import goods.pocket.app.presentation.common.async.CommandState
import goods.pocket.app.presentation.common.async.FeatureCommand
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Owns one edit/create flow independently of the retained event tab. */
class EventEditorViewModel(
    private val repository: EventRepository,
    private val clock: AppClock,
    private val ids: IdGenerator,
    scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate),
    restoredCreationId: String? = null,
) : ViewModel(scope) {
    private val initialId by lazy { restoredCreationId ?: ids.generate("event") }
    private var replacementId: String? = null
    val creationId: String get() = replacementId ?: initialId
    private val _creationConflict = MutableStateFlow<Event?>(null)
    val creationConflict: StateFlow<Event?> = _creationConflict.asStateFlow()
    val command: FeatureCommand = FeatureCommand(viewModelScope)
    val state: StateFlow<CommandState> = command.state

    fun save(draft: EventDraft, original: Event? = null, onSuccess: (String, Event?) -> Unit) {
        if (!draft.canSubmit || state.value.isRunning || creationConflict.value != null) return
        val eventId = original?.id
        val existing = original
        val id = eventId ?: creationId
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
        if (existing == null) {
            create(event, onSuccess)
        } else {
            var saved: Event? = null
            command.run(onSuccess = { onSuccess(id, saved) }) {
                saved = repository.updateEventDetails(event)
            }
        }
    }

    fun dismissCreationConflict() {
        _creationConflict.value = null
    }

    fun saveAsNew(onSuccess: (String, Event?) -> Unit) {
        val event = _creationConflict.value ?: return
        if (state.value.isRunning) return
        _creationConflict.value = null
        replacementId = ids.generate("event")
        create(event.copy(id = creationId), onSuccess)
    }

    private fun create(event: Event, onSuccess: (String, Event?) -> Unit) {
        var saved: Event? = null
        command.run(onSuccess = {
            saved?.let { onSuccess(it.id, it) } ?: run { _creationConflict.value = event }
        }) {
            saved = repository.createEventFromDraft(event)
        }
    }
}
