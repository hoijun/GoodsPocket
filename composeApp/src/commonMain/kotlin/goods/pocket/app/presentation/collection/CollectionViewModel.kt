package goods.pocket.app.presentation.collection

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import goods.pocket.app.domain.collection.CollectionEntry
import goods.pocket.app.domain.collection.CollectionEntryStatus
import goods.pocket.app.domain.collection.CollectionRepository
import goods.pocket.app.domain.collection.MarkPreorderReceivedUseCase
import goods.pocket.app.domain.collection.ReceiptResult
import goods.pocket.app.domain.collection.ReservationResult
import goods.pocket.app.domain.service.AppClock
import goods.pocket.app.presentation.common.async.FeatureCommand
import goods.pocket.app.presentation.common.async.FeatureObservation
import goods.pocket.app.presentation.common.async.refreshAfterSave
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
    val command: FeatureCommand = FeatureCommand(viewModelScope)
    val state: StateFlow<CollectionUiState> = combine(
        content.state,
        query,
        segment,
        command.state,
        currencyCode,
    ) { data, query, segment, command, currency ->
        CollectionUiState(
            entries = data.value,
            query = query,
            segment = segment,
            isLoading = data.isLoading,
            hasLoadFailure = data.hasFailure,
            command = command,
            hasLoaded = data.hasLoaded,
            summaryCurrencyCode = currency ?: "KRW",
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

    fun acceptSaved(entry: CollectionEntry, isNew: Boolean = false) {
        content.refreshAfterSave(entry, CollectionEntry::id)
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
        var received: CollectionEntry? = null
        command.run(onSuccess = {
            received?.let { entry ->
                acceptSaved(entry)
                segment.value = CollectionSegment.OWNED
                onSuccess()
            }
        }) {
            received = when (val result = receive(id)) {
                is ReceiptResult.Updated -> result.entry
                is ReceiptResult.AlreadyReceived -> result.entry
                ReceiptResult.NotFound, ReceiptResult.NotReserved -> null
            }
        }
    }

    fun deleteEntry(id: String, onSuccess: () -> Unit) {
        command.run(onSuccess = {
            removeFromList(id)
            onSuccess()
        }) {
            repository.deleteEntry(id)
        }
    }

    fun cancelReservation(id: String, onSuccess: () -> Unit) {
        val timestamp = clock.currentTimestamp()
        var removed = false
        command.run(onSuccess = {
            if (removed) {
                removeFromList(id)
            } else {
                // A reservation received in the meantime still belongs in the collection.
                content.retry()
            }
            onSuccess()
        }) {
            removed = when (repository.cancelReservation(id, timestamp)) {
                ReservationResult.UPDATED, ReservationResult.NOT_FOUND -> true
                ReservationResult.NOT_RESERVED -> false
            }
        }
    }

    private fun removeFromList(id: String) {
        content.retry(content.state.value.value.filterNot { it.id == id })
    }
}
