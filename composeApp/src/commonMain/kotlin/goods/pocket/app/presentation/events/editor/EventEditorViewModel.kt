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
import kotlinx.coroutines.flow.StateFlow

/** Owns one edit/create flow independently of the retained event tab. */
class EventEditorViewModel(
    private val repository: EventRepository,
    private val clock: AppClock,
    ids: IdGenerator,
    scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate),
    restoredCreationId: String? = null,
) : ViewModel(scope) {
    val creationId: String by lazy { restoredCreationId ?: ids.generate("event") }
    val command: FeatureCommand = FeatureCommand(viewModelScope)
    val state: StateFlow<CommandState> = command.state

    fun save(draft: EventDraft, original: Event? = null, onSuccess: (String, Event?) -> Unit) {
        if (!draft.canSubmit || command.state.value.isRunning) return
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
        var saved: Event? = null
        command.run(onSuccess = { onSuccess(id, saved) }) {
            saved = if (eventId == null) {
                repository.saveEvent(event)
                event
            } else {
                repository.updateEventDetails(event)
            }
        }
    }
}
