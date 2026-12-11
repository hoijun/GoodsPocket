package goods.pocket.app.presentation.preferences

import goods.pocket.app.domain.settings.AppPreference

data class AppPreferencesUiState(
    val preferences: AppPreference = AppPreference(),
    val isLoading: Boolean = true,
    val hasLoadFailure: Boolean = false,
    val hasLoaded: Boolean = false,
)
