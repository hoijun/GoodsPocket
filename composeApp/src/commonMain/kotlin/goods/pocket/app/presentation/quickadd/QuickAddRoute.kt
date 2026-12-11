package goods.pocket.app.presentation.quickadd

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import goods.pocket.app.presentation.collection.CollectionViewModel
import goods.pocket.app.presentation.events.EventsViewModel
import goods.pocket.app.presentation.navigation.QuickAddTarget
import goods.pocket.app.presentation.navigation.ShellViewModel
import goods.pocket.app.presentation.preferences.AppPreferencesViewModel
import goods.pocket.app.presentation.time.CurrentDateViewModel
import goods.pocket.app.presentation.tutorial.TutorialViewModel

@Composable
internal fun QuickAddRoute(
    shellViewModel: ShellViewModel,
    dateViewModel: CurrentDateViewModel,
    collectionViewModel: CollectionViewModel,
    eventsViewModel: EventsViewModel,
    preferencesViewModel: AppPreferencesViewModel,
    tutorialViewModel: TutorialViewModel?,
    onCollectionSaved: (String) -> Unit,
    onEventSaved: (String) -> Unit,
) {
    val shell by shellViewModel.state.collectAsStateWithLifecycle()
    val currentDate by dateViewModel.date.collectAsStateWithLifecycle()
    val collection by collectionViewModel.state.collectAsStateWithLifecycle()
    val settings by preferencesViewModel.state.collectAsStateWithLifecycle()
    if (shell.isQuickAddOpen) {
        val command = if (shell.quickAddTarget ==
            QuickAddTarget.COLLECTION_ENTRY
        ) {
            collectionViewModel.command
        } else {
            eventsViewModel.command
        }
        val commandState by command.state.collectAsStateWithLifecycle()
        QuickAddSheet(
            target = shell.quickAddTarget,
            initialDate = currentDate,
            collectionCreationEnabled = settings.hasLoaded,
            preferencesLoading = settings.isLoading,
            preferencesLoadFailed = settings.hasLoadFailure,
            onRetryPreferences = preferencesViewModel::retryLoad,
            entries = collection.entries,
            commandState = commandState,
            onTargetChange = {
                if (!commandState.isRunning) {
                    command.cancel()
                    shellViewModel.selectQuickAddTarget(it)
                }
            },
            onDismiss = {
                if (!commandState.isRunning) {
                    command.cancel()
                    shellViewModel.closeQuickAdd()
                    tutorialViewModel?.onQuickAddDismissed()
                }
            },
            onSubmitCollectionEntry = { draft ->
                collectionViewModel.save(draft, onSuccess = onCollectionSaved)
            },
            onSubmitEvent = { draft ->
                eventsViewModel.save(draft, onSuccess = onEventSaved)
            },
        )
    }
}
