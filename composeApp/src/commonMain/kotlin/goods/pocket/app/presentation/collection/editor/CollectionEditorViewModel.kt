package goods.pocket.app.presentation.collection.editor

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import goods.pocket.app.domain.collection.CollectionEntry
import goods.pocket.app.domain.collection.CollectionRepository
import goods.pocket.app.domain.collection.allowedEditStatuses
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

/** Owns one edit/create flow; closing its navigation entry cancels writes and retries. */
class CollectionEditorViewModel(
    private val repository: CollectionRepository,
    private val clock: AppClock,
    private val ids: IdGenerator,
    private val currencyCode: StateFlow<String?>,
    scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate),
    restoredCreationId: String? = null,
) : ViewModel(scope) {
    private val initialId by lazy { restoredCreationId ?: ids.generate("entry") }
    private var replacementId: String? = null
    val creationId: String get() = replacementId ?: initialId
    private val _creationConflict = MutableStateFlow<CollectionEntry?>(null)
    val creationConflict: StateFlow<CollectionEntry?> = _creationConflict.asStateFlow()
    val command: FeatureCommand = FeatureCommand(viewModelScope)
    val state: StateFlow<CommandState> = command.state

    fun save(
        draft: CollectionDraft,
        original: CollectionEntry? = null,
        onSuccess: (CollectionEntry) -> Unit,
    ) {
        if (state.value.isRunning || creationConflict.value != null) return
        if (!draft.canSubmit(original)) return
        if (original != null && draft.status !in original.status.allowedEditStatuses()) return
        val currency = original?.currencyCode ?: currencyCode.value ?: return
        val entry = draft.toEntry(
            original = original,
            id = original?.id ?: creationId,
            currencyCode = currency,
            now = clock.currentTimestamp(),
        )
        if (original == null) {
            create(entry, onSuccess)
        } else {
            command.run(onSuccess = { onSuccess(entry) }) { repository.updateEntry(entry) }
        }
    }

    fun dismissCreationConflict() {
        _creationConflict.value = null
    }

    fun saveAsNew(onSuccess: (CollectionEntry) -> Unit) {
        val entry = _creationConflict.value ?: return
        if (state.value.isRunning) return
        _creationConflict.value = null
        replacementId = ids.generate("entry")
        create(entry.copy(id = creationId), onSuccess)
    }

    private fun create(entry: CollectionEntry, onSuccess: (CollectionEntry) -> Unit) {
        var saved = entry
        command.run(onSuccess = {
            if (_creationConflict.value == null) onSuccess(saved)
        }) {
            // A background checkpoint can outlive a successful write. Never replay it as an edit.
            val stored = repository.getEntry(entry.id)
            when {
                stored == null -> repository.createEntry(entry)
                stored.matchesCreation(entry) -> saved = stored
                else -> _creationConflict.value = entry
            }
        }
    }
}
