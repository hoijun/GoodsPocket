package goods.pocket.app.presentation.tutorial

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import goods.pocket.app.domain.tutorial.TutorialRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class TutorialViewModel(
    private val repository: TutorialRepository,
    scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate),
) : ViewModel(scope) {
    private val _state = MutableStateFlow(TutorialUiState())
    val state: StateFlow<TutorialUiState> = _state.asStateFlow()
    private var loadJob: Job? = null
    private var loadGeneration = 0
    internal var lastLoadFailure: Exception? = null
        private set
    internal var lastSaveFailure: Exception? = null
        private set

    init {
        loadHistory()
    }

    fun startAutomatically(): Boolean {
        val current = _state.value
        if (!viewModelScope.isActive ||
            !current.shouldAutoStart ||
            current.isLoading ||
            current.hasLoadFailure ||
            current.isActive ||
            current.isSaving
        ) {
            return false
        }
        _state.value = current.copy(step = TutorialStep.OpenQuickAdd, shouldAutoStart = false)
        return true
    }

    fun startAgain(): Boolean {
        val current = _state.value
        if (!viewModelScope.isActive ||
            current.isSaving ||
            current.isActive ||
            current.shouldReturnHome
        ) {
            return false
        }
        cancelLoad()
        lastLoadFailure = null
        lastSaveFailure = null
        _state.value = TutorialUiState(step = TutorialStep.OpenQuickAdd, isLoading = false)
        return true
    }

    fun onActionCompleted(expectedStep: TutorialStep) {
        val current = _state.value
        if (!viewModelScope.isActive ||
            current.step != expectedStep ||
            current.isSaving ||
            current.hasSaveFailure ||
            expectedStep == TutorialStep.Finish
        ) {
            return
        }
        _state.value = current.copy(step = TutorialStep.entries[expectedStep.ordinal + 1])
    }

    fun onQuickAddDismissed() {
        val current = _state.value
        if (!viewModelScope.isActive || current.isSaving || current.hasSaveFailure) return
        if (current.step != TutorialStep.ChooseReserved &&
            current.step != TutorialStep.CloseQuickAdd
        ) {
            return
        }
        _state.value = current.copy(step = TutorialStep.OpenCollection)
    }

    fun finish() {
        if (_state.value.step == TutorialStep.Finish) saveHistory()
    }

    fun skip() {
        if (_state.value.isActive) saveHistory()
    }

    fun retrySave() {
        if (_state.value.hasSaveFailure) saveHistory()
    }

    fun retryLoad() {
        val current = _state.value
        if (!viewModelScope.isActive ||
            !current.hasLoadFailure ||
            current.isActive ||
            current.isSaving
        ) {
            return
        }
        loadHistory()
    }

    fun continueWithoutSaving() {
        val current = _state.value
        if (current.isSaving || (!current.hasLoadFailure && !current.hasSaveFailure)) return
        cancelLoad()
        lastLoadFailure = null
        lastSaveFailure = null
        _state.value = TutorialUiState(isLoading = false, shouldReturnHome = current.isActive)
    }

    fun acknowledgeReturnHome() {
        val current = _state.value
        if (current.shouldReturnHome) _state.value = current.copy(shouldReturnHome = false)
    }

    private fun cancelLoad() {
        loadGeneration++
        loadJob?.cancel()
        loadJob = null
    }

    private fun loadHistory() {
        cancelLoad()
        val generation = loadGeneration
        lastLoadFailure = null
        _state.value = _state.value.copy(
            isLoading = true,
            hasLoadFailure = false,
            shouldAutoStart = false,
        )
        loadJob = viewModelScope.launch {
            try {
                val seen = repository.hasSeenIntro()
                if (generation != loadGeneration || !viewModelScope.isActive) return@launch
                _state.value = _state.value.copy(isLoading = false, shouldAutoStart = !seen)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                if (generation != loadGeneration || !viewModelScope.isActive) return@launch
                lastLoadFailure = failure
                _state.value = _state.value.copy(isLoading = false, hasLoadFailure = true)
            } finally {
                if (generation == loadGeneration) {
                    _state.value = _state.value.copy(isLoading = false)
                }
            }
        }
    }

    private fun saveHistory() {
        val current = _state.value
        if (!viewModelScope.isActive || !current.isActive || current.isSaving) return
        lastSaveFailure = null
        _state.value = current.copy(isSaving = true, hasSaveFailure = false)
        viewModelScope.launch {
            try {
                repository.markIntroSeen()
                if (!viewModelScope.isActive) return@launch
                _state.value = TutorialUiState(isLoading = false, shouldReturnHome = true)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                if (!viewModelScope.isActive) return@launch
                lastSaveFailure = failure
                _state.value = _state.value.copy(hasSaveFailure = true)
            } finally {
                _state.value = _state.value.copy(isSaving = false)
            }
        }
    }
}
