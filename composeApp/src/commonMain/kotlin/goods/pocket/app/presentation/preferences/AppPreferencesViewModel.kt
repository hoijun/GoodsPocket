package goods.pocket.app.presentation.preferences

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import goods.pocket.app.domain.settings.AppPreference
import goods.pocket.app.domain.settings.SettingsRepository
import goods.pocket.app.presentation.common.async.FeatureObservation
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

/** App-wide display inputs outlive the settings screen that edits their persisted values. */
class AppPreferencesViewModel(
    repository: SettingsRepository,
    scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate),
) : ViewModel(scope) {
    private val content =
        FeatureObservation(viewModelScope, AppPreference(), repository::observePreferences)

    val state: StateFlow<AppPreferencesUiState> = content.state.map { data ->
        AppPreferencesUiState(
            preferences = data.value,
            isLoading = data.isLoading,
            hasLoadFailure = data.hasFailure,
            hasLoaded = data.hasLoaded,
        )
    }.stateIn(viewModelScope, SharingStarted.Eagerly, AppPreferencesUiState())

    val currencyCode: StateFlow<String?> = state.map { preferences ->
        preferences.preferences.currencyCode.takeIf { preferences.hasLoaded }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    fun retryLoad() {
        if (content.state.value.hasFailure) content.retry()
    }
}
