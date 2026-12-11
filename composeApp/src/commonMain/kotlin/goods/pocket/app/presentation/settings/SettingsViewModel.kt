package goods.pocket.app.presentation.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import goods.pocket.app.domain.settings.AppPreference
import goods.pocket.app.domain.settings.SettingsRepository
import goods.pocket.app.presentation.common.async.FeatureCommand
import goods.pocket.app.presentation.common.async.FeatureObservation
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

class SettingsViewModel(
    private val repository: SettingsRepository,
    scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate),
) : ViewModel(scope) {
    private val content =
        FeatureObservation(viewModelScope, AppPreference(), repository::observePreferences)
    private val formatEditor = MutableStateFlow<SettingsFormatEditor?>(null)
    val command: FeatureCommand = FeatureCommand(viewModelScope)
    val state: kotlinx.coroutines.flow.StateFlow<SettingsUiState> = combine(
        content.state,
        command.state,
        formatEditor,
    ) {
            data,
            command,
            editor,
        ->
        SettingsUiState(
            preferences = data.value,
            isLoading = data.isLoading,
            hasLoadFailure = data.hasFailure,
            command = command,
            hasLoaded = data.hasLoaded,
            formatEditor = editor,
        )
    }.stateIn(viewModelScope, SharingStarted.Eagerly, SettingsUiState())

    val currencyCode: StateFlow<String?> = state.map { settings ->
        settings.preferences.currencyCode.takeIf { settings.hasLoaded }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    fun updateLanguage(languageCode: String) {
        if (!content.state.value.hasLoaded) return
        if (languageCode !in setOf("ko", "en")) return
        val preferences = content.state.value.value.copy(languageCode = languageCode)
        command.run(onSuccess = { content.retry(preferences) }) {
            repository.updateAppPreferences(preferences)
        }
    }

    fun openFormatEditor(format: SettingsFormat) {
        if (!content.state.value.hasLoaded || command.state.value.isRunning) return
        command.cancel()
        val preferences = content.state.value.value
        formatEditor.value = SettingsFormatEditor(
            format,
            when (format) {
                SettingsFormat.CURRENCY -> preferences.currencyCode
                SettingsFormat.DATE -> preferences.dateFormat
            },
        )
    }

    fun selectFormat(value: String) {
        if (command.state.value.isRunning) return
        val editor = formatEditor.value ?: return
        if (value !in editor.format.values) return
        command.cancel()
        formatEditor.value = editor.copy(selectedValue = value)
    }

    fun dismissFormatEditor() {
        if (command.state.value.isRunning) return
        command.cancel()
        formatEditor.value = null
    }

    fun saveFormat() {
        if (!content.state.value.hasLoaded || command.state.value.isRunning) return
        val editor = formatEditor.value ?: return
        if (editor.selectedValue !in editor.format.values) return
        val current = content.state.value.value
        val preferences = when (editor.format) {
            SettingsFormat.CURRENCY -> current.copy(currencyCode = editor.selectedValue)
            SettingsFormat.DATE -> current.copy(dateFormat = editor.selectedValue)
        }
        command.run(onSuccess = {
            content.retry(preferences)
            formatEditor.value = null
        }) {
            repository.updateAppPreferences(preferences)
        }
    }

    fun retryLoad() = content.retry()
}
