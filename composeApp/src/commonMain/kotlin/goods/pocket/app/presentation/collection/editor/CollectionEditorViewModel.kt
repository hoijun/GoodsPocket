package goods.pocket.app.presentation.collection.editor

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import goods.pocket.app.domain.collection.CollectionEntry
import goods.pocket.app.domain.collection.CollectionRepository
import goods.pocket.app.domain.collection.ReservationDetails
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
        if (!draft.canSubmit || state.value.isRunning || creationConflict.value != null) return
        val entryId = original?.id
        val creationCurrency = currencyCode.value
        if (entryId == null && creationCurrency == null) return
        val existing = original
        if (existing != null && draft.status !in existing.status.allowedEditStatuses()) return
        val id = entryId ?: creationId
        val now = clock.currentTimestamp()
        val entry = (
            existing ?: CollectionEntry(
                id = id,
                name = draft.name.trim(),
                category = draft.category.trim(),
                status = draft.status,
                currencyCode = checkNotNull(creationCurrency),
                createdAt = now,
                updatedAt = now,
            )
            ).copy(
            name = draft.name.trim(),
            category = draft.category.trim(),
            status = draft.status,
            seriesName = draft.seriesName.trim().ifBlank { null },
            characterName = draft.characterName.trim().ifBlank { null },
            purchaseStore = draft.purchaseStore.trim().ifBlank { null },
            purchasePrice = if (!draft.isReserved && existing?.reservation == null) {
                draft.priceAmount
            } else {
                existing?.purchasePrice
            },
            purchaseDate = if (!draft.isReserved) {
                draft.purchaseDate.trim().ifBlank { null }
            } else {
                existing?.purchaseDate
            },
            storageLocationId = draft.storageLocationId.trim().ifBlank { null },
            relatedLink = draft.relatedLink.trim().ifBlank { null },
            releaseDate = if (draft.isReserved) draft.releaseDate.trim() else existing?.releaseDate,
            reservationStore = if (draft.isReserved) {
                draft.reservationStore.trim()
            } else {
                existing?.reservationStore
            },
            reservation = if (draft.isReserved || existing?.reservation != null) {
                (existing?.reservation ?: ReservationDetails()).copy(
                    totalPrice = draft.priceAmount,
                    orderDate = if (draft.isReserved) {
                        draft.orderDate.trim().ifBlank { null }
                    } else {
                        existing?.reservation?.orderDate
                    },
                )
            } else {
                null
            },
            note = draft.note.trim().ifBlank { null },
            updatedAt = now,
        )
        if (existing == null) {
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
