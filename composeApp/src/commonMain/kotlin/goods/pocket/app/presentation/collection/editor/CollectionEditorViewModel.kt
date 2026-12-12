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
import kotlinx.coroutines.flow.StateFlow

/** Owns one edit/create flow; closing its navigation entry cancels writes and retries. */
class CollectionEditorViewModel(
    private val repository: CollectionRepository,
    private val clock: AppClock,
    ids: IdGenerator,
    private val currencyCode: StateFlow<String?>,
    scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate),
    restoredCreationId: String? = null,
) : ViewModel(scope) {
    val creationId: String by lazy { restoredCreationId ?: ids.generate("entry") }
    val command: FeatureCommand = FeatureCommand(viewModelScope)
    val state: StateFlow<CommandState> = command.state

    fun save(
        draft: CollectionDraft,
        original: CollectionEntry? = null,
        onSuccess: (CollectionEntry) -> Unit,
    ) {
        if (!draft.canSubmit || command.state.value.isRunning) return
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
        command.run(onSuccess = { onSuccess(entry) }) { repository.saveEntry(entry) }
    }
}
