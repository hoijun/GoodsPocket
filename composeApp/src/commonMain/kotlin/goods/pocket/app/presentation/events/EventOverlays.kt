package goods.pocket.app.presentation.events

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import goods.pocket.app.domain.collection.CollectionEntry
import goods.pocket.app.presentation.component.DeleteConfirmationDialog
import goods.pocket.app.presentation.component.DetailLoadFeedbackSheet
import goods.pocket.app.presentation.component.OverlayCompletionFeedback
import goods.pocket.app.presentation.component.OverlayCompletionState
import goods.pocket.app.presentation.events.detail.EventDetailSheet
import goods.pocket.app.presentation.events.editor.EventEditorSheet
import goods.pocket.app.presentation.i18n.tr
import goods.pocket.app.presentation.navigation.ActiveDetail
import goods.pocket.app.presentation.navigation.ActiveEditor
import goods.pocket.app.presentation.navigation.AppDestination
import goods.pocket.app.presentation.navigation.PendingDelete
import goods.pocket.app.presentation.navigation.ShellViewModel
import goodspocket.composeapp.generated.resources.Res
import goodspocket.composeapp.generated.resources.action_delete
import goodspocket.composeapp.generated.resources.dialog_delete_event_body
import goodspocket.composeapp.generated.resources.dialog_delete_event_title
import goodspocket.composeapp.generated.resources.feedback_saved

@Composable
internal fun EventOverlays(
    shellViewModel: ShellViewModel,
    eventsViewModel: EventsViewModel,
    entries: List<CollectionEntry>,
    completion: OverlayCompletionState,
) {
    val shell by shellViewModel.state.collectAsStateWithLifecycle()
    val events by eventsViewModel.state.collectAsStateWithLifecycle()
    val completionFeedback: @Composable () -> Unit = {
        OverlayCompletionFeedback(completion, shell.detail)
    }
    fun showEvent(id: String) {
        showSavedEvent(shellViewModel, completion, id)
    }
    when (val detail = shell.detail) {
        is ActiveDetail.EventDetail -> events.event(detail.eventId)?.let { event ->
            EventDetailSheet(
                event = event,
                completionFeedback = completionFeedback,
                entries = entries,
                onDismiss = shellViewModel::closeDetail,
                onEdit = { shellViewModel.showEditor(ActiveEditor.EventEditor(event.id)) },
                onDelete = { shellViewModel.requestDelete(PendingDelete.EventDelete(event.id)) },
            )
        } ?: DetailLoadFeedbackSheet(
            isLoading = events.isLoading,
            hasFailure = events.hasLoadFailure,
            onRetry = eventsViewModel::retryLoad,
            onDismiss = shellViewModel::closeDetail,
        )
        else -> Unit
    }
    when (val editor = shell.editor) {
        is ActiveEditor.EventEditor -> events.event(editor.eventId)?.let { event ->
            EventEditorSheet(
                event = event,
                entries = entries,
                commandState = events.command,
                onDismiss = {
                    if (!events.command.isRunning) {
                        eventsViewModel.command.cancel()
                        shellViewModel.closeEditor()
                    }
                },
                onSave = { draft ->
                    eventsViewModel.save(draft, event.id, ::showEvent)
                },
            )
        } ?: DetailLoadFeedbackSheet(
            isLoading = events.isLoading,
            hasFailure = events.hasLoadFailure,
            onRetry = eventsViewModel::retryLoad,
            onDismiss = {
                if (!events.command.isRunning) {
                    eventsViewModel.command.cancel()
                    shellViewModel.closeEditor()
                    shellViewModel.closeDetail()
                }
            },
        )
        else -> Unit
    }
    val pending = shell.pendingDelete as? PendingDelete.EventDelete ?: return
    val command = eventsViewModel.command
    val commandState by command.state.collectAsStateWithLifecycle()
    DeleteConfirmationDialog(
        title = tr(Res.string.dialog_delete_event_title),
        body = tr(Res.string.dialog_delete_event_body),
        confirmLabel = tr(Res.string.action_delete),
        commandState = commandState,
        onRetry = command::retry,
        onDismiss = {
            if (!commandState.isRunning) {
                command.cancel()
                shellViewModel.dismissDelete()
            }
        },
        onConfirm = {
            eventsViewModel.delete(pending.eventId) {
                shellViewModel.navigate(AppDestination.Events)
            }
        },
    )
}

internal fun showSavedEvent(shell: ShellViewModel, completion: OverlayCompletionState, id: String) {
    shell.navigate(AppDestination.Events)
    val detail = ActiveDetail.EventDetail(id)
    shell.showDetail(detail)
    completion.show(detail, Res.string.feedback_saved)
}
