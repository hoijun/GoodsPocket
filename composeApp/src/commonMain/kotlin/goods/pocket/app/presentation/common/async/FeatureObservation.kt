package goods.pocket.app.presentation.common.async

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class ObservedContent<T>(
    val value: T,
    val isLoading: Boolean = true,
    val hasFailure: Boolean = false,
    val hasLoaded: Boolean = false,
)

/** Restarts reads after failure or a write, discarding the old stream while preserving content. */
class FeatureObservation<T>(
    private val scope: CoroutineScope,
    initial: T,
    private val source: () -> Flow<T>,
) {
    private val _state = MutableStateFlow(ObservedContent(initial))
    val state: StateFlow<ObservedContent<T>> = _state.asStateFlow()
    private var job: Job? = null

    init {
        retry()
    }

    fun retry(value: T = _state.value.value) {
        job?.cancel()
        _state.value = _state.value.copy(value = value, isLoading = true, hasFailure = false)
        job = scope.launch {
            try {
                source().collect { value ->
                    _state.value = ObservedContent(value, isLoading = false, hasLoaded = true)
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                println("Observation failed (${failure::class.simpleName})")
                _state.value = _state.value.copy(isLoading = false, hasFailure = true)
            }
        }
    }
}

/** Show the latest write immediately. The next successful read restores repository ordering. */
internal fun <T> FeatureObservation<List<T>>.refreshAfterSave(saved: T, id: (T) -> String) {
    val current = state.value.value
    if (saved in current) return retry()
    val savedId = id(saved)
    val updated = buildList {
        add(saved)
        current.filterNotTo(this) { id(it) == savedId }
    }
    retry(updated)
}
