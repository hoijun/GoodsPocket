@file:OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)

package goods.pocket.app.testing

import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import goods.pocket.app.domain.event.EventRepository
import goods.pocket.app.domain.event.EventType
import goods.pocket.app.domain.service.AppClock
import goods.pocket.app.domain.service.IdGenerator
import goods.pocket.app.presentation.common.async.FeatureCommand
import goods.pocket.app.presentation.events.EventsUiState
import goods.pocket.app.presentation.events.EventsViewModel
import goods.pocket.app.presentation.events.editor.EventDraft
import goods.pocket.app.presentation.events.editor.EventEditorViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn

/** Contract-test assembly of independent real tab and editor owners. */
class EventFeatureFixture(
    private val repository: EventRepository,
    private val clock: AppClock,
    private val ids: IdGenerator,
    private val scope: CoroutineScope,
    date: StateFlow<String> = MutableStateFlow(clock.currentDate()),
) {
    val tab = EventsViewModel(repository, clock, childScope(), date)
    private var editorStore = ViewModelStore()
    private val activeEditor = MutableStateFlow<EventEditorViewModel?>(null)
    private var editingId: String? = null
    private var creationCompleted = false
    val command: FeatureCommand get() = activeEditor.value?.command ?: tab.command
    val state: StateFlow<EventsUiState> = combine(
        tab.state,
        activeEditor.flatMapLatest { it?.state ?: tab.command.state },
    ) { state, command -> state.copy(command = command) }
        .stateIn(scope, SharingStarted.Eagerly, tab.state.value)

    fun beginCreate() {
        replaceEditor(null)
    }

    fun save(draft: EventDraft, eventId: String? = null, onSuccess: (String) -> Unit) {
        if (command.state.value.isRunning) return
        val original = eventId?.let { tab.state.value.event(it) }
        if (eventId != null && original == null) return
        if (activeEditor.value == null ||
            editingId != eventId ||
            (eventId == null && creationCompleted)
        ) {
            replaceEditor(eventId)
        }
        checkNotNull(activeEditor.value).save(draft, original) { id, saved ->
            tab.acceptSaved(id, saved, isNew = eventId == null)
            creationCompleted = eventId == null
            onSuccess(id)
        }
    }

    fun updateType(type: EventType?) = tab.updateType(type)
    fun retryLoad() = tab.retryLoad()

    fun delete(id: String, onSuccess: () -> Unit) {
        closeEditor()
        tab.delete(id, onSuccess)
    }

    private fun replaceEditor(id: String?) {
        closeEditor()
        editingId = id
        creationCompleted = false
        activeEditor.value = ViewModelProvider.create(
            editorStore,
            viewModelFactory {
                initializer { EventEditorViewModel(repository, clock, ids, childScope()) }
            },
        )[EventEditorViewModel::class]
    }

    private fun closeEditor() {
        editorStore.clear()
        editorStore = ViewModelStore()
        activeEditor.value = null
    }

    private fun childScope(): CoroutineScope = CoroutineScope(
        scope.coroutineContext + SupervisorJob(scope.coroutineContext[Job]),
    )
}
