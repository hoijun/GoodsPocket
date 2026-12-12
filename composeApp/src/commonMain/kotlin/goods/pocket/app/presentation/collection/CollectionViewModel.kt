package goods.pocket.app.presentation.collection

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import goods.pocket.app.domain.collection.CollectionEntry
import goods.pocket.app.domain.collection.CollectionEntryStatus
import goods.pocket.app.domain.collection.CollectionRepository
import goods.pocket.app.domain.collection.MarkPreorderReceivedUseCase
import goods.pocket.app.domain.collection.ReservationResult
import goods.pocket.app.domain.service.AppClock
import goods.pocket.app.presentation.collection.CollectionSegment
import goods.pocket.app.presentation.common.async.CommandState
import goods.pocket.app.presentation.common.async.FeatureCommand
import goods.pocket.app.presentation.common.async.FeatureObservation
import goods.pocket.app.presentation.common.async.PendingSavedContent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

class CollectionViewModel(
    private val repository: CollectionRepository,
    private val receive: MarkPreorderReceivedUseCase,
    private val clock: AppClock,
    scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate),
    private val currencyCode: StateFlow<String?> = MutableStateFlow("KRW"),
) : ViewModel(scope) {
    private val content =
        FeatureObservation(viewModelScope, emptyList<CollectionEntry>(), repository::observeEntries)
    private val query = MutableStateFlow("")
    private val segment = MutableStateFlow(CollectionSegment.OWNED)
    private val savedEntries = PendingSavedContent(viewModelScope, content)
    private val receiptPendingId = MutableStateFlow<String?>(null)
    private val receiptRefresh = FeatureCommand(viewModelScope)
    val command: FeatureCommand = FeatureCommand(viewModelScope)
    private val operations =
        combine(command.state, receiptRefresh.state, receiptPendingId, currencyCode) {
                write,
                read,
                id,
                currency,
            ->
            CollectionOperations(write, read, id, currency ?: "KRW")
        }
    val state: kotlinx.coroutines.flow.StateFlow<CollectionUiState> = combine(
        content.state,
        query,
        segment,
        operations,
        savedEntries.values,
    ) {
            data,
            query,
            segment,
            operations,
            saved,
        ->
        CollectionUiState(
            data.value,
            query,
            segment,
            data.isLoading,
            data.hasFailure,
            operations.write,
            saved,
            operations.receiptRead,
            operations.receiptId,
            hasLoaded = data.hasLoaded,
            summaryCurrencyCode = operations.currencyCode,
        )
    }.stateIn(viewModelScope, SharingStarted.Eagerly, CollectionUiState())

    fun updateQuery(value: String) {
        query.value = value
    }

    fun selectSegment(value: CollectionSegment) {
        segment.value = value
    }

    fun resetFilters(value: CollectionSegment = CollectionSegment.OWNED) {
        query.value = ""
        segment.value = value
    }

    fun retryLoad() = content.retry()

    fun retryReceiptRefresh() = receiptRefresh.retry()

    fun acceptSaved(entry: CollectionEntry, isNew: Boolean = false) {
        savedEntries.accept(entry.id, entry)
        if (isNew) {
            resetFilters(
                if (entry.status == CollectionEntryStatus.RESERVED) {
                    CollectionSegment.RESERVED
                } else {
                    CollectionSegment.OWNED
                },
            )
        }
    }

    fun markReceived(id: String, onSuccess: () -> Unit) {
        if (receiptPendingId.value != null) return
        var received = false
        command.run(onSuccess = {
            if (received) {
                refreshReceivedEntry(id)
                onSuccess()
            }
        }) {
            received = when (receive(id)) {
                ReservationResult.UPDATED, ReservationResult.ALREADY_RECEIVED -> true
                ReservationResult.NOT_FOUND, ReservationResult.NOT_RESERVED -> false
            }
        }
    }

    private fun refreshReceivedEntry(id: String) {
        receiptPendingId.value = id
        receiptRefresh.run(onSuccess = {
            receiptPendingId.value = null
            segment.value = CollectionSegment.OWNED
        }) {
            val refreshed = checkNotNull(repository.getEntry(id))
            savedEntries.accept(id, refreshed)
        }
    }

    fun deleteEntry(id: String, onSuccess: () -> Unit) {
        if (receiptPendingId.value == id) return
        command.run(onSuccess = {
            removeFromList(id)
            onSuccess()
        }) {
            repository.deleteEntry(id)
        }
    }

    fun cancelReservation(id: String, onSuccess: () -> Unit) {
        if (receiptPendingId.value == id) return
        val timestamp = clock.currentTimestamp()
        var removed = false
        command.run(onSuccess = {
            if (removed) {
                removeFromList(id)
            } else {
                // A reservation received in the meantime still belongs in the collection.
                savedEntries.discard(id)
                content.retry()
            }
            onSuccess()
        }) {
            removed = when (repository.cancelReservation(id, timestamp)) {
                ReservationResult.UPDATED, ReservationResult.NOT_FOUND -> true
                ReservationResult.NOT_RESERVED, ReservationResult.ALREADY_RECEIVED -> false
            }
        }
    }

    private fun removeFromList(id: String) {
        savedEntries.discard(id)
        content.retry(content.state.value.value.filterNot { it.id == id })
    }
}

private data class CollectionOperations(
    val write: CommandState,
    val receiptRead: CommandState,
    val receiptId: String?,
    val currencyCode: String,
)
