package goods.pocket.app.presentation.settings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue

@Composable
fun SettingsRoute(
    holder: SettingsStateHolder,
    onBack: () -> Unit,
    onReplayTutorial: () -> Unit = {},
) {
    var showLicenses by rememberSaveable { mutableStateOf(false) }
    val state by holder.state.collectAsState()
    SettingsSystemBackHandler {
        when {
            state.formatEditor != null -> holder.dismissFormatEditor()
            showLicenses -> showLicenses = false
            else -> onBack()
        }
    }
    SettingsScreen(
        state = state,
        appVersion = installedAppVersion(),
        onOpenLicenses = { showLicenses = true },
        onLanguageChange = holder::updateLanguage,
        onEditFormat = holder::openFormatEditor,
        onRetryLoad = holder::retryLoad,
        onRetrySave = holder.command::retry,
        onBack = onBack,
        onReplayTutorial = {
            if (!holder.state.value.command.isRunning) onReplayTutorial()
        },
    )
    state.formatEditor?.let { editor ->
        SettingsFormatSheet(
            editor = editor,
            command = state.command,
            onSelect = holder::selectFormat,
            onSave = holder::saveFormat,
            onRetry = holder.command::retry,
            onDismiss = holder::dismissFormatEditor,
        )
    }
    if (showLicenses) {
        OpenSourceLicensesSheet(onDismiss = { showLicenses = false })
    }
}

@Composable
internal expect fun SettingsSystemBackHandler(onBack: () -> Unit)

@Composable
internal expect fun installedAppVersion(): String?
