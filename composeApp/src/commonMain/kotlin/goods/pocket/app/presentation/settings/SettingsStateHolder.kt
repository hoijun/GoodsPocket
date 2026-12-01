package goods.pocket.app.presentation.settings

import goods.pocket.app.domain.settings.AppPreference
import goods.pocket.app.domain.settings.SettingsRepository
import goods.pocket.app.presentation.state.FeatureCommand
import goods.pocket.app.presentation.state.FeatureObservation
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

class SettingsStateHolder(private val repository: SettingsRepository, scope: CoroutineScope) {
    private val content = FeatureObservation(scope, AppPreference(), repository::observePreferences)
    private val formatEditor = MutableStateFlow<SettingsFormatEditor?>(null)
    val command: FeatureCommand = FeatureCommand(scope)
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
    }.stateIn(scope, SharingStarted.Eagerly, SettingsUiState())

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
