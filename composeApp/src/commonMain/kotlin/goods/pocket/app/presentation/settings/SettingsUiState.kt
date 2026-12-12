package goods.pocket.app.presentation.settings

import goods.pocket.app.domain.settings.AppPreference
import goods.pocket.app.presentation.common.async.CommandState

data class SettingsUiState(
    val preferences: AppPreference = AppPreference(),
    val isLoading: Boolean = true,
    val hasLoadFailure: Boolean = false,
    val command: CommandState = CommandState(),
    val hasLoaded: Boolean = false,
    val formatEditor: SettingsFormatEditor? = null,
) {
    val canEdit: Boolean get() = hasLoaded && !command.isRunning
    val hasActiveEdit: Boolean get() = formatEditor != null || command.isRunning
}
