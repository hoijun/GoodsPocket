package goods.pocket.app.presentation.tutorial

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import goods.pocket.app.presentation.collection.CollectionViewModel
import goods.pocket.app.presentation.events.EventsViewModel
import goods.pocket.app.presentation.home.HomeViewModel
import goods.pocket.app.presentation.i18n.tr
import goods.pocket.app.presentation.navigation.AppDestination
import goods.pocket.app.presentation.navigation.ShellViewModel
import goods.pocket.app.presentation.preferences.AppPreferencesViewModel
import goods.pocket.app.presentation.tutorial.TutorialViewModel
import goodspocket.composeapp.generated.resources.Res
import goodspocket.composeapp.generated.resources.tutorial_continue
import goodspocket.composeapp.generated.resources.tutorial_load_failed
import goodspocket.composeapp.generated.resources.tutorial_retry

@Composable
fun TutorialRoute(
    tutorialViewModel: TutorialViewModel?,
    shellViewModel: ShellViewModel,
    preferencesViewModel: AppPreferencesViewModel,
    homeViewModel: HomeViewModel,
    collectionViewModel: CollectionViewModel,
    eventsViewModel: EventsViewModel,
    content: @Composable () -> Unit,
) {
    if (tutorialViewModel == null) {
        content()
        return
    }
    val state by tutorialViewModel.state.collectAsStateWithLifecycle()
    val shell by shellViewModel.state.collectAsStateWithLifecycle()
    val settings by preferencesViewModel.state.collectAsStateWithLifecycle()
    val home by homeViewModel.state.collectAsStateWithLifecycle()
    val targets = rememberTutorialTargets()
    val plusReady = targets.bounds(TutorialTarget.QuickAdd) != null
    val ready = shell.destination == AppDestination.Home &&
        !shell.isQuickAddOpen &&
        shell.detail == null &&
        shell.editor == null &&
        shell.pendingDelete == null &&
        settings.hasLoaded &&
        home.hasLoaded &&
        plusReady
    LaunchedEffect(state.shouldAutoStart, ready) {
        if (ready && state.shouldAutoStart) tutorialViewModel.startAutomatically()
    }
    LaunchedEffect(state.shouldReturnHome) {
        if (state.shouldReturnHome) {
            shellViewModel.closeQuickAdd()
            collectionViewModel.command.cancel()
            eventsViewModel.command.cancel()
            collectionViewModel.resetFilters()
            shellViewModel.navigate(AppDestination.Home)
            tutorialViewModel.acknowledgeReturnHome()
        }
    }
    val interaction = TutorialInteraction(
        state = state,
        onActionCompleted = tutorialViewModel::onActionCompleted,
        onSkip = tutorialViewModel::skip,
        onFinish = tutorialViewModel::finish,
        onRetrySave = tutorialViewModel::retrySave,
        onContinue = tutorialViewModel::continueWithoutSaving,
    )
    TutorialSystemBackHandler(state.isActive && !shell.isQuickAddOpen) {
        if (state.hasSaveFailure) {
            tutorialViewModel.continueWithoutSaving()
        } else {
            tutorialViewModel.skip()
        }
    }
    CompositionLocalProvider(
        LocalTutorialTargets provides targets,
        LocalTutorialInteraction provides interaction,
    ) {
        Box(Modifier.fillMaxSize()) {
            content()
            if (!shell.isQuickAddOpen) TutorialWindowOverlay(targets)
        }
        if (state.hasLoadFailure) {
            AlertDialog(
                onDismissRequest = tutorialViewModel::continueWithoutSaving,
                text = { Text(tr(Res.string.tutorial_load_failed)) },
                confirmButton = {
                    TextButton(onClick = tutorialViewModel::retryLoad) {
                        Text(tr(Res.string.tutorial_retry))
                    }
                },
                dismissButton = {
                    TextButton(onClick = tutorialViewModel::continueWithoutSaving) {
                        Text(tr(Res.string.tutorial_continue))
                    }
                },
            )
        }
    }
}

@Composable
fun TutorialWindowOverlay(targets: TutorialTargets, modifier: Modifier = Modifier) {
    val interaction = LocalTutorialInteraction.current ?: return
    val state = interaction.state
    val step = state.step ?: return
    TutorialOverlay(
        step = step,
        modifier = modifier,
        targets = targets,
        onSkip = interaction.onSkip,
        onFinish = interaction.onFinish,
        isBusy = state.isSaving,
        hasSaveFailure = state.hasSaveFailure,
        onRetrySave = interaction.onRetrySave,
        onContinue = interaction.onContinue,
    )
}

@Composable
internal expect fun TutorialSystemBackHandler(enabled: Boolean, onBack: () -> Unit)
