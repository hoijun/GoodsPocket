package goods.pocket.app.presentation.settings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle

@Composable
fun SettingsRoute(
    viewModel: SettingsViewModel,
    onBack: () -> Unit,
    onPreferencesSaved: () -> Unit = {},
    onReplayTutorial: () -> Unit = {},
) {
    var showLicenses by rememberSaveable { mutableStateOf(false) }
    val state by viewModel.state.collectAsStateWithLifecycle()

    fun handleBack() {
        when {
            state.formatEditor != null -> viewModel.dismissFormatEditor()
            showLicenses -> showLicenses = false
            !viewModel.command.state.value.isRunning -> onBack()
        }
    }

    SettingsSystemBackHandler(::handleBack)
    SettingsScreen(
        state = state,
        appVersion = installedAppVersion(),
        onOpenLicenses = { showLicenses = true },
        onLanguageChange = { viewModel.updateLanguage(it, onPreferencesSaved) },
        onEditFormat = viewModel::openFormatEditor,
        onRetryLoad = viewModel::retryLoad,
        onRetrySave = viewModel.command::retry,
        onBack = ::handleBack,
        onReplayTutorial = {
            if (!viewModel.command.state.value.isRunning) onReplayTutorial()
        },
    )
    state.formatEditor?.let { editor ->
        SettingsFormatSheet(
            editor = editor,
            command = state.command,
            onSelect = viewModel::selectFormat,
            onSave = { viewModel.saveFormat(onPreferencesSaved) },
            onRetry = viewModel.command::retry,
            onDismiss = viewModel::dismissFormatEditor,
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
