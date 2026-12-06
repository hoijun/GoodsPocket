package goods.pocket.app.presentation.tutorial

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import goods.pocket.app.presentation.PresentationSession
import goods.pocket.app.presentation.i18n.tr
import goods.pocket.app.presentation.navigation.AppDestination
import goodspocket.composeapp.generated.resources.Res
import goodspocket.composeapp.generated.resources.tutorial_continue
import goodspocket.composeapp.generated.resources.tutorial_load_failed
import goodspocket.composeapp.generated.resources.tutorial_retry

@Composable
fun TutorialRoute(session: PresentationSession, content: @Composable () -> Unit) {
    val state by session.tutorial.state.collectAsState()
    val shell by session.shell.state.collectAsState()
    val settings by session.settings.state.collectAsState()
    val home by session.home.state.collectAsState()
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
        if (ready && state.shouldAutoStart) session.tutorial.startAutomatically()
    }
    LaunchedEffect(state.shouldReturnHome) {
        if (state.shouldReturnHome) {
            session.shell.closeQuickAdd()
            session.collection.command.cancel()
            session.events.command.cancel()
            session.collection.resetFilters()
            session.shell.navigate(AppDestination.Home)
            session.tutorial.acknowledgeReturnHome()
        }
    }
    val interaction = TutorialInteraction(
        state = state,
        onActionCompleted = session.tutorial::onActionCompleted,
        onSkip = session.tutorial::skip,
        onFinish = session.tutorial::finish,
        onRetrySave = session.tutorial::retrySave,
        onContinue = session.tutorial::continueWithoutSaving,
    )
    TutorialSystemBackHandler(state.isActive && !shell.isQuickAddOpen) {
        if (state.hasSaveFailure) {
            session.tutorial.continueWithoutSaving()
        } else {
            session.tutorial.skip()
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
                onDismissRequest = session.tutorial::continueWithoutSaving,
                text = { Text(tr(Res.string.tutorial_load_failed)) },
                confirmButton = {
                    TextButton(onClick = session.tutorial::retryLoad) {
                        Text(tr(Res.string.tutorial_retry))
                    }
                },
                dismissButton = {
                    TextButton(onClick = session.tutorial::continueWithoutSaving) {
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
