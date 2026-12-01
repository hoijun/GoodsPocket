package goods.pocket.app.presentation.settings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue

@Composable
fun SettingsRoute(holder: SettingsStateHolder, onBack: () -> Unit) {
    var showLicenses by rememberSaveable { mutableStateOf(false) }
    SettingsSystemBackHandler {
        if (showLicenses) showLicenses = false else onBack()
    }
    val state by holder.state.collectAsState()
    SettingsScreen(
        state = state,
        appVersion = installedAppVersion(),
        onOpenLicenses = { showLicenses = true },
        onLanguageChange = holder::updateLanguage,
        onRetryLoad = holder::retryLoad,
        onRetrySave = holder.command::retry,
        onBack = onBack,
    )
    if (showLicenses) {
        OpenSourceLicensesSheet(onDismiss = { showLicenses = false })
    }
}

@Composable
internal expect fun SettingsSystemBackHandler(onBack: () -> Unit)

@Composable
internal expect fun installedAppVersion(): String?
