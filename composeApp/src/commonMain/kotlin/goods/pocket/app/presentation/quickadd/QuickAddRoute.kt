package goods.pocket.app.presentation.quickadd

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import goods.pocket.app.domain.collection.CollectionEntry
import goods.pocket.app.domain.event.Event
import goods.pocket.app.presentation.collection.CollectionUiState
import goods.pocket.app.presentation.collection.CollectionViewModel
import goods.pocket.app.presentation.collection.editor.CollectionEditorViewModel
import goods.pocket.app.presentation.events.editor.EventEditorViewModel
import goods.pocket.app.presentation.i18n.tr
import goods.pocket.app.presentation.navigation.QuickAddTarget
import goods.pocket.app.presentation.navigation.ShellViewModel
import goods.pocket.app.presentation.preferences.AppPreferencesViewModel
import goods.pocket.app.presentation.time.CurrentDateViewModel
import goods.pocket.app.presentation.tutorial.TutorialViewModel
import goodspocket.composeapp.generated.resources.Res
import goodspocket.composeapp.generated.resources.action_cancel
import goodspocket.composeapp.generated.resources.quick_add_creation_conflict
import goodspocket.composeapp.generated.resources.quick_add_event_conflict
import goodspocket.composeapp.generated.resources.quick_add_save_as_new
import goodspocket.composeapp.generated.resources.quick_add_save_as_new_event

@Composable
internal fun QuickAddRoute(
    shellViewModel: ShellViewModel,
    target: QuickAddTarget,
    quickAddEntryId: Long,
    dateViewModel: CurrentDateViewModel,
    collectionViewModel: () -> CollectionViewModel,
    preferencesViewModel: AppPreferencesViewModel,
    tutorialViewModel: TutorialViewModel?,
    collectionEditor: CollectionEditorViewModel,
    eventEditor: EventEditorViewModel,
    onCollectionSaved: (CollectionEntry) -> Unit,
    onEventSaved: (String, Event?) -> Unit,
    onCollectionIdChanged: (String) -> Unit = {},
    onEventIdChanged: (String) -> Unit = {},
) {
    val currentDate by dateViewModel.date.collectAsStateWithLifecycle()
    val settings by preferencesViewModel.state.collectAsStateWithLifecycle()
    val collection = if (target == QuickAddTarget.EVENT) {
        collectionViewModel().state.collectAsStateWithLifecycle().value
    } else {
        CollectionUiState()
    }

    val command = when (target) {
        QuickAddTarget.COLLECTION_ENTRY -> collectionEditor.command
        QuickAddTarget.EVENT -> eventEditor.command
    }

    val commandState by command.state.collectAsStateWithLifecycle()

    QuickAddSheet(
        target = target,
        initialDate = currentDate,
        collectionCreationEnabled = settings.hasLoaded,
        preferencesLoading = settings.isLoading,
        preferencesLoadFailed = settings.hasLoadFailure,
        onRetryPreferences = preferencesViewModel::retryLoad,
        collection = collection,
        onRetryCollection = { collectionViewModel().retryLoad() },
        commandState = commandState,
        onTargetChange = {
            if (!commandState.isRunning &&
                shellViewModel.state.value.quickAddEntryId == quickAddEntryId
            ) {
                command.cancel()
                shellViewModel.selectQuickAddTarget(it)
            }
        },
        onDismiss = {
            if (!commandState.isRunning &&
                shellViewModel.state.value.quickAddEntryId == quickAddEntryId
            ) {
                command.cancel()
                shellViewModel.closeQuickAdd(quickAddEntryId)
                tutorialViewModel?.onQuickAddDismissed()
            }
        },
        onSubmitCollectionEntry = { draft ->
            collectionEditor.save(draft, onSuccess = onCollectionSaved)
        },
        onSubmitEvent = { draft ->
            eventEditor.save(draft, onSuccess = onEventSaved)
        },
    )

    when (target) {
        QuickAddTarget.COLLECTION_ENTRY -> {
            val conflict by collectionEditor.creationConflict.collectAsStateWithLifecycle()

            if (conflict != null) {
                CreationConflictDialog(
                    message = tr(Res.string.quick_add_creation_conflict),
                    confirmLabel = tr(Res.string.quick_add_save_as_new),
                    onDismiss = collectionEditor::dismissCreationConflict,
                    onConfirm = {
                        collectionEditor.saveAsNew(onCollectionSaved)
                        onCollectionIdChanged(collectionEditor.creationId)
                    },
                )
            }
        }
        QuickAddTarget.EVENT -> {
            val conflict by eventEditor.creationConflict.collectAsStateWithLifecycle()

            if (conflict != null) {
                CreationConflictDialog(
                    message = tr(Res.string.quick_add_event_conflict),
                    confirmLabel = tr(Res.string.quick_add_save_as_new_event),
                    onDismiss = eventEditor::dismissCreationConflict,
                    onConfirm = {
                        eventEditor.saveAsNew(onEventSaved)
                        onEventIdChanged(eventEditor.creationId)
                    },
                )
            }
        }
    }
}

@Composable
private fun CreationConflictDialog(
    message: String,
    confirmLabel: String,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        text = { Text(message) },
        confirmButton = { TextButton(onClick = onConfirm) { Text(confirmLabel) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(tr(Res.string.action_cancel)) } },
    )
}
