package goods.pocket.app.presentation.settings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue

@Composable
fun SettingsRoute(holder: SettingsStateHolder, onBack: () -> Unit) {
    SettingsSystemBackHandler(onBack)
    val state by holder.state.collectAsState()
    SettingsScreen(
        state = state,
        onLanguageChange = holder::updateLanguage,
        onRetryLoad = holder::retryLoad,
        onRetrySave = holder.command::retry,
        onBack = onBack,
    )
}

@Composable
internal expect fun SettingsSystemBackHandler(onBack: () -> Unit)
