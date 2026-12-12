package goods.pocket.app.presentation.quickadd

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import goods.pocket.app.domain.collection.CollectionEntry
import goods.pocket.app.domain.event.Event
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
    dateViewModel: CurrentDateViewModel,
    entries: List<CollectionEntry>,
    preferencesViewModel: AppPreferencesViewModel,
    tutorialViewModel: TutorialViewModel?,
    collectionEditor: CollectionEditorViewModel?,
    eventEditor: EventEditorViewModel?,
    onCollectionSaved: (CollectionEntry) -> Unit,
    onEventSaved: (String, Event?) -> Unit,
    onCollectionIdChanged: (String) -> Unit = {},
    onEventIdChanged: (String) -> Unit = {},
) {
    val shell by shellViewModel.state.collectAsStateWithLifecycle()
    val quickAddEntryId = shell.quickAddEntryId
    val currentDate by dateViewModel.date.collectAsStateWithLifecycle()
    val settings by preferencesViewModel.state.collectAsStateWithLifecycle()
    if (shell.isQuickAddOpen) {
        val command = if (shell.quickAddTarget ==
            QuickAddTarget.COLLECTION_ENTRY
        ) {
            collectionEditor?.command ?: return
        } else {
            eventEditor?.command ?: return
        }
        val commandState by command.state.collectAsStateWithLifecycle()
        QuickAddSheet(
            target = shell.quickAddTarget,
            initialDate = currentDate,
            collectionCreationEnabled = settings.hasLoaded,
            preferencesLoading = settings.isLoading,
            preferencesLoadFailed = settings.hasLoadFailure,
            onRetryPreferences = preferencesViewModel::retryLoad,
            entries = entries,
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
                collectionEditor?.save(draft, onSuccess = onCollectionSaved)
            },
            onSubmitEvent = { draft ->
                eventEditor?.save(draft, onSuccess = onEventSaved)
            },
        )
        when (shell.quickAddTarget) {
            QuickAddTarget.COLLECTION_ENTRY -> {
                val editor = collectionEditor ?: return
                val conflict by editor.creationConflict.collectAsStateWithLifecycle()
                if (conflict != null) {
                    CreationConflictDialog(
                        message = tr(Res.string.quick_add_creation_conflict),
                        confirmLabel = tr(Res.string.quick_add_save_as_new),
                        onDismiss = editor::dismissCreationConflict,
                        onConfirm = {
                            editor.saveAsNew(onCollectionSaved)
                            onCollectionIdChanged(editor.creationId)
                        },
                    )
                }
            }
            QuickAddTarget.EVENT -> {
                val editor = eventEditor ?: return
                val conflict by editor.creationConflict.collectAsStateWithLifecycle()
                if (conflict != null) {
                    CreationConflictDialog(
                        message = tr(Res.string.quick_add_event_conflict),
                        confirmLabel = tr(Res.string.quick_add_save_as_new_event),
                        onDismiss = editor::dismissCreationConflict,
                        onConfirm = {
                            editor.saveAsNew(onEventSaved)
                            onEventIdChanged(editor.creationId)
                        },
                    )
                }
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
