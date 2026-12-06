package goods.pocket.app.presentation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import goods.pocket.app.domain.collection.CollectionEntryStatus
import goods.pocket.app.presentation.component.CollectionEntryDetailSheet
import goods.pocket.app.presentation.component.CollectionEntryEditorSheet
import goods.pocket.app.presentation.component.CompletionFeedback
import goods.pocket.app.presentation.component.DeleteConfirmationDialog
import goods.pocket.app.presentation.component.DetailLoadFeedbackSheet
import goods.pocket.app.presentation.component.EventDetailSheet
import goods.pocket.app.presentation.component.EventEditorSheet
import goods.pocket.app.presentation.component.QuickAddSheet
import goods.pocket.app.presentation.i18n.tr
import goods.pocket.app.presentation.navigation.AppDestination
import goods.pocket.app.presentation.state.ActiveDetail
import goods.pocket.app.presentation.state.ActiveEditor
import goods.pocket.app.presentation.state.PendingDelete
import goods.pocket.app.presentation.state.QuickAddTarget
import goodspocket.composeapp.generated.resources.Res
import goodspocket.composeapp.generated.resources.action_cancel_preorder
import goodspocket.composeapp.generated.resources.action_delete
import goodspocket.composeapp.generated.resources.dialog_cancel_preorder_body
import goodspocket.composeapp.generated.resources.dialog_cancel_preorder_title
import goodspocket.composeapp.generated.resources.dialog_delete_event_body
import goodspocket.composeapp.generated.resources.dialog_delete_event_title
import goodspocket.composeapp.generated.resources.dialog_delete_item_body
import goodspocket.composeapp.generated.resources.dialog_delete_item_title
import goodspocket.composeapp.generated.resources.feedback_received
import goodspocket.composeapp.generated.resources.feedback_saved
import org.jetbrains.compose.resources.StringResource

@Composable
internal fun GoodsPocketOverlays(session: PresentationSession) {
    val shell by session.shell.state.collectAsState()
    val currentDate by session.date.date.collectAsState()
    val collection by session.collection.state.collectAsState()
    val events by session.events.state.collectAsState()
    val settings by session.settings.state.collectAsState()
    var completion by remember(session) { mutableStateOf<CompletionNotice?>(null) }
    LaunchedEffect(shell.detail, shell.editor, shell.pendingDelete, shell.isQuickAddOpen) {
        if (completion?.detail != shell.detail ||
            shell.editor != null ||
            shell.pendingDelete != null ||
            shell.isQuickAddOpen
        ) {
            completion = null
        }
    }
    val completionFeedback: @Composable () -> Unit = {
        completion?.takeIf { it.detail == shell.detail }?.let { notice ->
            key(notice) {
                CompletionFeedback(
                    message = tr(notice.message),
                    onDismiss = { if (completion === notice) completion = null },
                )
            }
        }
    }
    fun showEntry(id: String, message: StringResource = Res.string.feedback_saved) {
        session.shell.navigate(AppDestination.Collection)
        val detail = ActiveDetail.CollectionEntryDetail(id)
        session.shell.showDetail(detail)
        completion = CompletionNotice(detail, message)
    }
    fun showEvent(id: String) {
        session.shell.navigate(AppDestination.Events)
        val detail = ActiveDetail.EventDetail(id)
        session.shell.showDetail(detail)
        completion = CompletionNotice(detail, Res.string.feedback_saved)
    }
    if (shell.isQuickAddOpen) {
        val command = if (shell.quickAddTarget ==
            QuickAddTarget.COLLECTION_ENTRY
        ) {
            session.collection.command
        } else {
            session.events.command
        }
        val commandState by command.state.collectAsState()
        QuickAddSheet(
            target = shell.quickAddTarget,
            initialDate = currentDate,
            collectionCreationEnabled = settings.hasLoaded,
            preferencesLoading = settings.isLoading,
            preferencesLoadFailed = settings.hasLoadFailure,
            onRetryPreferences = session.settings::retryLoad,
            entries = collection.entries,
            commandState = commandState,
            onTargetChange = {
                if (!commandState.isRunning) {
                    command.cancel()
                    session.shell.selectQuickAddTarget(it)
                }
            },
            onDismiss = {
                if (!commandState.isRunning) {
                    command.cancel()
                    session.shell.closeQuickAdd()
                    session.tutorial.onQuickAddDismissed()
                }
            },
            onSubmitCollectionEntry = { draft ->
                session.collection.save(draft) { showEntry(it) }
            },
            onSubmitEvent = { draft ->
                session.events.save(draft, onSuccess = ::showEvent)
            },
        )
    }
    when (val detail = shell.detail) {
        is ActiveDetail.CollectionEntryDetail -> collection.entry(detail.entryId)?.let { entry ->
            CollectionEntryDetailSheet(
                entry = entry,
                completionFeedback = completionFeedback,
                commandState = if (collection.receiptPendingId ==
                    entry.id
                ) {
                    collection.receiptRefresh
                } else {
                    collection.command
                },
                actionsEnabled = collection.canEdit(entry.id),
                receiptEnabled = collection.receiptPendingId == null,
                canDismiss = !collection.command.isRunning,
                onRetry = {
                    if (collection.receiptPendingId ==
                        entry.id
                    ) {
                        session.collection.retryReceiptRefresh()
                    } else {
                        session.collection.command.retry()
                    }
                },
                onDismiss = {
                    if (!collection.command.isRunning) {
                        session.collection.command.cancel()
                        session.shell.closeDetail()
                    }
                },
                onEdit = {
                    session.collection.command.cancel()
                    session.shell.showEditor(ActiveEditor.CollectionEntryEditor(entry.id))
                },
                onDelete = {
                    session.collection.command.cancel()
                    session.shell.requestDelete(
                        if (entry.status ==
                            CollectionEntryStatus.RESERVED
                        ) {
                            PendingDelete.PreorderCancel(entry.id)
                        } else {
                            PendingDelete.ItemDelete(entry.id)
                        },
                    )
                },
                onMarkReceived = if (entry.status == CollectionEntryStatus.RESERVED) {
                    {
                        session.collection.markReceived(entry.id) {
                            showEntry(entry.id, Res.string.feedback_received)
                        }
                    }
                } else {
                    null
                },
            )
        } ?: DetailLoadFeedbackSheet(
            isLoading = collection.isLoading,
            hasFailure = collection.hasLoadFailure,
            onRetry = session.collection::retryLoad,
            onDismiss = {
                if (!collection.command.isRunning) {
                    session.collection.command.cancel()
                    session.shell.closeDetail()
                }
            },
        )
        is ActiveDetail.EventDetail -> events.event(detail.eventId)?.let { event ->
            EventDetailSheet(
                event = event,
                completionFeedback = completionFeedback,
                entries = collection.entries,
                onDismiss = session.shell::closeDetail,
                onEdit = { session.shell.showEditor(ActiveEditor.EventEditor(event.id)) },
                onDelete = { session.shell.requestDelete(PendingDelete.EventDelete(event.id)) },
            )
        } ?: DetailLoadFeedbackSheet(
            isLoading = events.isLoading,
            hasFailure = events.hasLoadFailure,
            onRetry = session.events::retryLoad,
            onDismiss = session.shell::closeDetail,
        )
        null -> Unit
    }
    when (val editor = shell.editor) {
        is ActiveEditor.CollectionEntryEditor -> collection.entry(editor.entryId)?.let { entry ->
            CollectionEntryEditorSheet(
                entry = entry,
                commandState = collection.command,
                onDismiss = {
                    if (!collection.command.isRunning) {
                        session.collection.command.cancel()
                        session.shell.closeEditor()
                    }
                },
                onSave = { draft ->
                    session.collection.save(draft, entry.id) { showEntry(it) }
                },
            )
        } ?: DetailLoadFeedbackSheet(
            isLoading = collection.isLoading,
            hasFailure = collection.hasLoadFailure,
            onRetry = session.collection::retryLoad,
            onDismiss = {
                if (!collection.command.isRunning) {
                    session.collection.command.cancel()
                    session.shell.closeEditor()
                    session.shell.closeDetail()
                }
            },
        )
        is ActiveEditor.EventEditor -> events.event(editor.eventId)?.let { event ->
            EventEditorSheet(
                event = event,
                entries = collection.entries,
                commandState = events.command,
                onDismiss = {
                    if (!events.command.isRunning) {
                        session.events.command.cancel()
                        session.shell.closeEditor()
                    }
                },
                onSave = { draft ->
                    session.events.save(draft, event.id, ::showEvent)
                },
            )
        } ?: DetailLoadFeedbackSheet(
            isLoading = events.isLoading,
            hasFailure = events.hasLoadFailure,
            onRetry = session.events::retryLoad,
            onDismiss = {
                if (!events.command.isRunning) {
                    session.events.command.cancel()
                    session.shell.closeEditor()
                    session.shell.closeDetail()
                }
            },
        )
        null -> Unit
    }
    shell.pendingDelete?.let { pending ->
        val command = if (pending is PendingDelete.EventDelete) {
            session.events.command
        } else {
            session.collection.command
        }
        val commandState by command.state.collectAsState()
        DeleteConfirmationDialog(
            title = tr(
                when (pending) {
                    is PendingDelete.ItemDelete -> Res.string.dialog_delete_item_title
                    is PendingDelete.PreorderCancel -> Res.string.dialog_cancel_preorder_title
                    is PendingDelete.EventDelete -> Res.string.dialog_delete_event_title
                },
            ),
            body = tr(
                when (pending) {
                    is PendingDelete.ItemDelete -> Res.string.dialog_delete_item_body
                    is PendingDelete.PreorderCancel -> Res.string.dialog_cancel_preorder_body
                    is PendingDelete.EventDelete -> Res.string.dialog_delete_event_body
                },
            ),
            confirmLabel = tr(
                if (pending is PendingDelete.PreorderCancel) {
                    Res.string.action_cancel_preorder
                } else {
                    Res.string.action_delete
                },
            ),
            commandState = commandState,
            onRetry = command::retry,
            onDismiss = {
                if (!commandState.isRunning) {
                    command.cancel()
                    session.shell.dismissDelete()
                }
            },
            onConfirm = {
                when (pending) {
                    is PendingDelete.ItemDelete -> session.collection.delete(
                        pending.itemId,
                        false,
                    ) {
                        session.shell.navigate(AppDestination.Collection)
                    }
                    is PendingDelete.PreorderCancel -> session.collection.delete(
                        pending.preorderId,
                        true,
                    ) {
                        session.shell.navigate(AppDestination.Collection)
                    }
                    is PendingDelete.EventDelete -> session.events.delete(pending.eventId) {
                        session.shell.navigate(AppDestination.Events)
                    }
                }
            },
        )
    }
}

private class CompletionNotice(val detail: ActiveDetail, val message: StringResource)
