@file:OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)

package goods.pocket.app.testing

import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import goods.pocket.app.domain.collection.CollectionRepository
import goods.pocket.app.domain.collection.MarkPreorderReceivedUseCase
import goods.pocket.app.domain.service.AppClock
import goods.pocket.app.domain.service.IdGenerator
import goods.pocket.app.presentation.collection.CollectionSegment
import goods.pocket.app.presentation.collection.CollectionUiState
import goods.pocket.app.presentation.collection.CollectionViewModel
import goods.pocket.app.presentation.collection.editor.CollectionDraft
import goods.pocket.app.presentation.collection.editor.CollectionEditorViewModel
import goods.pocket.app.presentation.common.async.FeatureCommand
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn

/** Contract-test assembly of independent real tab and editor owners. Never used by production UI. */
class CollectionFeatureFixture(
    private val repository: CollectionRepository,
    receive: MarkPreorderReceivedUseCase,
    private val clock: AppClock,
    private val ids: IdGenerator,
    private val scope: CoroutineScope,
    private val currencyCode: StateFlow<String?> = MutableStateFlow("KRW"),
) {
    val tab = CollectionViewModel(repository, receive, clock, childScope(), currencyCode)
    private var editorStore = ViewModelStore()
    private val activeEditor = MutableStateFlow<CollectionEditorViewModel?>(null)
    private var editingId: String? = null
    private var creationCompleted = false
    val command: FeatureCommand get() = activeEditor.value?.command ?: tab.command
    val state: StateFlow<CollectionUiState> = combine(
        tab.state,
        activeEditor.flatMapLatest { it?.state ?: tab.command.state },
    ) { state, command -> state.copy(command = command) }
        .stateIn(scope, SharingStarted.Eagerly, tab.state.value)

    fun beginCreate() {
        replaceEditor(null)
    }

    fun save(draft: CollectionDraft, entryId: String? = null, onSuccess: (String) -> Unit) {
        if (command.state.value.isRunning) return
        val original = entryId?.let { tab.state.value.entry(it) }
        if (entryId != null && (original == null || !tab.state.value.canEdit(entryId))) return
        if (activeEditor.value == null ||
            editingId != entryId ||
            (entryId == null && creationCompleted)
        ) {
            replaceEditor(entryId)
        }
        checkNotNull(activeEditor.value).save(draft, original) { saved ->
            tab.acceptSaved(saved, isNew = entryId == null)
            creationCompleted = entryId == null
            onSuccess(saved.id)
        }
    }

    fun updateQuery(query: String) = tab.updateQuery(query)
    fun selectSegment(segment: CollectionSegment) = tab.selectSegment(segment)
    fun resetFilters(segment: CollectionSegment = CollectionSegment.OWNED) =
        tab.resetFilters(segment)
    fun retryLoad() = tab.retryLoad()
    fun retryReceiptRefresh() = tab.retryReceiptRefresh()

    fun markReceived(id: String, onSuccess: () -> Unit) {
        closeEditor()
        tab.markReceived(id, onSuccess)
    }

    fun deleteEntry(id: String, onSuccess: () -> Unit) {
        closeEditor()
        tab.deleteEntry(id, onSuccess)
    }

    fun cancelReservation(id: String, onSuccess: () -> Unit) {
        closeEditor()
        tab.cancelReservation(id, onSuccess)
    }

    private fun replaceEditor(id: String?) {
        closeEditor()
        editingId = id
        creationCompleted = false
        activeEditor.value = ViewModelProvider.create(
            editorStore,
            viewModelFactory {
                initializer {
                    CollectionEditorViewModel(repository, clock, ids, currencyCode, childScope())
                }
            },
        )[CollectionEditorViewModel::class]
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
