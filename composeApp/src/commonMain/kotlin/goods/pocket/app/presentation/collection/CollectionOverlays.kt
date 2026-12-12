package goods.pocket.app.presentation.collection

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import goods.pocket.app.domain.collection.CollectionEntryStatus
import goods.pocket.app.presentation.collection.detail.CollectionEntryDetailSheet
import goods.pocket.app.presentation.collection.editor.CollectionEditorViewModel
import goods.pocket.app.presentation.collection.editor.CollectionEntryEditorSheet
import goods.pocket.app.presentation.component.DeleteConfirmationDialog
import goods.pocket.app.presentation.component.DetailLoadFeedbackSheet
import goods.pocket.app.presentation.component.OverlayCompletionFeedback
import goods.pocket.app.presentation.component.OverlayCompletionState
import goods.pocket.app.presentation.i18n.tr
import goods.pocket.app.presentation.navigation.ActiveDetail
import goods.pocket.app.presentation.navigation.ActiveEditor
import goods.pocket.app.presentation.navigation.AppDestination
import goods.pocket.app.presentation.navigation.PendingDelete
import goods.pocket.app.presentation.navigation.ShellViewModel
import goodspocket.composeapp.generated.resources.Res
import goodspocket.composeapp.generated.resources.action_cancel_preorder
import goodspocket.composeapp.generated.resources.action_delete
import goodspocket.composeapp.generated.resources.dialog_cancel_preorder_body
import goodspocket.composeapp.generated.resources.dialog_cancel_preorder_title
import goodspocket.composeapp.generated.resources.dialog_delete_item_body
import goodspocket.composeapp.generated.resources.dialog_delete_item_title
import goodspocket.composeapp.generated.resources.feedback_received
import goodspocket.composeapp.generated.resources.feedback_saved
import org.jetbrains.compose.resources.StringResource

@Composable
internal fun CollectionOverlays(
    shellViewModel: ShellViewModel,
    collectionViewModel: CollectionViewModel,
    completion: OverlayCompletionState,
    editorViewModel: CollectionEditorViewModel?,
) {
    val shell by shellViewModel.state.collectAsStateWithLifecycle()
    val editorEntryId = shell.editorEntryId
    val collection by collectionViewModel.state.collectAsStateWithLifecycle()
    val completionFeedback: @Composable () -> Unit = {
        OverlayCompletionFeedback(completion, shell.detail)
    }
    fun showEntry(id: String, message: StringResource = Res.string.feedback_saved) {
        showSavedCollectionEntry(shellViewModel, completion, id, message)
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
                        collectionViewModel.retryReceiptRefresh()
                    } else {
                        collectionViewModel.command.retry()
                    }
                },
                onDismiss = {
                    if (!collection.command.isRunning) {
                        collectionViewModel.command.cancel()
                        shellViewModel.closeDetail()
                    }
                },
                onEdit = {
                    collectionViewModel.command.cancel()
                    shellViewModel.showEditor(ActiveEditor.CollectionEntryEditor(entry.id))
                },
                onDelete = {
                    collectionViewModel.command.cancel()
                    shellViewModel.requestDelete(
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
                        collectionViewModel.markReceived(entry.id) {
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
            onRetry = collectionViewModel::retryLoad,
            onDismiss = {
                if (!collection.command.isRunning) {
                    collectionViewModel.command.cancel()
                    shellViewModel.closeDetail()
                }
            },
        )
        else -> Unit
    }
    when (val editor = shell.editor) {
        is ActiveEditor.CollectionEntryEditor -> if (editorViewModel != null) {
            val editorState by editorViewModel.state.collectAsStateWithLifecycle()
            collection.entry(editor.entryId)?.let { entry ->
                CollectionEntryEditorSheet(
                    visitKey = checkNotNull(shell.editorSaveKey),
                    entry = entry,
                    commandState = editorState,
                    onDismiss = {
                        if (!editorState.isRunning &&
                            shellViewModel.state.value.editorEntryId == editorEntryId
                        ) {
                            editorViewModel.command.cancel()
                            shellViewModel.closeEditor(editorEntryId)
                        }
                    },
                    onSave = { draft ->
                        editorViewModel.save(draft, entry) { saved ->
                            collectionViewModel.acceptSaved(saved)
                            showEntry(saved.id)
                        }
                    },
                )
            } ?: DetailLoadFeedbackSheet(
                isLoading = collection.isLoading,
                hasFailure = collection.hasLoadFailure,
                onRetry = collectionViewModel::retryLoad,
                onDismiss = {
                    if (!editorState.isRunning &&
                        shellViewModel.state.value.editorEntryId == editorEntryId
                    ) {
                        editorViewModel.command.cancel()
                        shellViewModel.closeEditor(editorEntryId)
                        shellViewModel.closeDetail()
                    }
                },
            )
        }
        else -> Unit
    }
    val pending = shell.pendingDelete
    val onSuccess = { shellViewModel.navigate(AppDestination.Collection) }
    val onConfirm: () -> Unit = when (pending) {
        is PendingDelete.ItemDelete -> {
            { collectionViewModel.deleteEntry(pending.itemId, onSuccess) }
        }
        is PendingDelete.PreorderCancel -> {
            { collectionViewModel.cancelReservation(pending.preorderId, onSuccess) }
        }
        else -> return
    }
    val isPreorder = pending is PendingDelete.PreorderCancel
    val command = collectionViewModel.command
    val commandState by command.state.collectAsStateWithLifecycle()
    DeleteConfirmationDialog(
        title = tr(
            if (isPreorder) {
                Res.string.dialog_cancel_preorder_title
            } else {
                Res.string.dialog_delete_item_title
            },
        ),
        body = tr(
            if (isPreorder) {
                Res.string.dialog_cancel_preorder_body
            } else {
                Res.string.dialog_delete_item_body
            },
        ),
        confirmLabel = tr(
            if (isPreorder) Res.string.action_cancel_preorder else Res.string.action_delete,
        ),
        commandState = commandState,
        onRetry = command::retry,
        onDismiss = {
            if (!commandState.isRunning) {
                command.cancel()
                shellViewModel.dismissDelete()
            }
        },
        onConfirm = onConfirm,
    )
}

internal fun showSavedCollectionEntry(
    shell: ShellViewModel,
    completion: OverlayCompletionState,
    id: String,
    message: StringResource = Res.string.feedback_saved,
) {
    shell.navigate(AppDestination.Collection)
    val detail = ActiveDetail.CollectionEntryDetail(id)
    shell.showDetail(detail)
    completion.show(detail, message)
}
