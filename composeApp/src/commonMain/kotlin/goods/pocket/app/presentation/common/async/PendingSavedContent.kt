package goods.pocket.app.presentation.common.async

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Keeps successful writes visible until the read stream catches up, even across read failures. */
internal class PendingSavedContent<T>(
    scope: CoroutineScope,
    private val content: FeatureObservation<List<T>>,
) {
    private data class Pending<T>(val value: T, val observationVersion: Long)

    private val pending = MutableStateFlow<Map<String, Pending<T>>>(emptyMap())
    val values: Flow<Map<String, T>> = pending.map { saved -> saved.mapValues { it.value.value } }

    init {
        scope.launch {
            combine(content.state, pending) { observed, saved ->
                saved.filterValues {
                    observed.version > it.observationVersion || it.value in observed.value
                }
            }.collect { acknowledged ->
                if (acknowledged.isNotEmpty()) {
                    // A newer edit can arrive between observation and removal.
                    pending.update { current ->
                        current.filterNot { (id, saved) -> acknowledged[id] == saved }
                    }
                }
            }
        }
    }

    fun accept(id: String, value: T) {
        pending.update { it + (id to Pending(value, content.state.value.version)) }
        content.retry()
    }

    fun discard(id: String) {
        pending.update { it - id }
    }
}
