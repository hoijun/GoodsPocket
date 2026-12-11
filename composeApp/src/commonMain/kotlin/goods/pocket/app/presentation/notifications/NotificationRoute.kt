package goods.pocket.app.presentation.notifications

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import goods.pocket.app.domain.notification.ReminderKind
import goods.pocket.app.domain.notification.ReminderMessages
import goods.pocket.app.presentation.collection.CollectionSegment
import goods.pocket.app.presentation.collection.CollectionViewModel
import goods.pocket.app.presentation.events.EventsViewModel
import goods.pocket.app.presentation.i18n.LocalAppLanguageCode
import goods.pocket.app.presentation.i18n.tr
import goods.pocket.app.presentation.navigation.ActiveDetail
import goods.pocket.app.presentation.navigation.AppDestination
import goods.pocket.app.presentation.navigation.ShellViewModel
import goods.pocket.app.presentation.notifications.NotificationViewModel
import goods.pocket.app.presentation.tutorial.LocalTutorialInteraction
import goodspocket.composeapp.generated.resources.Res
import goodspocket.composeapp.generated.resources.action_close
import goodspocket.composeapp.generated.resources.action_retry
import goodspocket.composeapp.generated.resources.notification_event_before
import goodspocket.composeapp.generated.resources.notification_event_title
import goodspocket.composeapp.generated.resources.notification_event_today
import goodspocket.composeapp.generated.resources.notification_open_failed
import goodspocket.composeapp.generated.resources.notification_open_missing
import goodspocket.composeapp.generated.resources.notification_reservation_before
import goodspocket.composeapp.generated.resources.notification_reservation_title
import goodspocket.composeapp.generated.resources.notification_reservation_today
import goodspocket.composeapp.generated.resources.notification_settings_title

@Composable
internal fun NotificationRoute(
    notificationsViewModel: NotificationViewModel,
    settingsViewModel: NotificationSettingsViewModel?,
    shellViewModel: ShellViewModel,
    collectionViewModel: CollectionViewModel,
    eventsViewModel: EventsViewModel,
) {
    val viewModel = notificationsViewModel
    val state by viewModel.state.collectAsStateWithLifecycle()
    val shell by shellViewModel.state.collectAsStateWithLifecycle()
    val pending by viewModel.pendingOpen.collectAsStateWithLifecycle()
    val language = LocalAppLanguageCode.current
    val messages = ReminderMessages(
        tr(Res.string.notification_reservation_title),
        tr(Res.string.notification_event_title),
        tr(Res.string.notification_reservation_before),
        tr(Res.string.notification_reservation_today),
        tr(Res.string.notification_event_before),
        tr(Res.string.notification_event_today),
    )
    LaunchedEffect(viewModel, language, messages) { viewModel.setMessages(language, messages) }
    val tutorial = LocalTutorialInteraction.current?.state
    val tutorialBusy = tutorial?.let {
        it.isActive ||
            it.isLoading ||
            it.shouldAutoStart ||
            it.hasLoadFailure ||
            it.isSaving ||
            it.shouldReturnHome
    } == true
    val canOpen = !tutorialBusy &&
        !shell.isQuickAddOpen &&
        shell.detail == null &&
        shell.editor == null &&
        shell.pendingDelete == null &&
        !shell.isNotificationSettingsOpen
    LaunchedEffect(viewModel, pending, canOpen, state.openProblem) {
        if (pending == null || !canOpen || state.openProblem != NotificationOpenProblem.NONE) {
            return@LaunchedEffect
        }
        val target = viewModel.resolvePendingOpen() ?: return@LaunchedEffect
        when (target.kind) {
            ReminderKind.RESERVATION -> {
                collectionViewModel.resetFilters(CollectionSegment.ALL)
                shellViewModel.navigate(AppDestination.Collection)
                shellViewModel.showDetail(ActiveDetail.CollectionEntryDetail(target.id))
            }
            ReminderKind.EVENT -> {
                eventsViewModel.updateType(null)
                shellViewModel.navigate(AppDestination.Events)
                shellViewModel.showDetail(ActiveDetail.EventDetail(target.id))
            }
        }
    }
    if (shell.isNotificationSettingsOpen && settingsViewModel != null) {
        NotificationSettingsRoute(settingsViewModel, shellViewModel::closeNotificationSettings)
    }
    if (canOpen && state.openProblem != NotificationOpenProblem.NONE) {
        AlertDialog(
            onDismissRequest = viewModel::discardPendingOpen,
            title = { Text(tr(Res.string.notification_settings_title)) },
            text = {
                Text(
                    tr(
                        if (state.openProblem == NotificationOpenProblem.MISSING) {
                            Res.string.notification_open_missing
                        } else {
                            Res.string.notification_open_failed
                        },
                    ),
                )
            },
            confirmButton = {
                TextButton(viewModel::discardPendingOpen) { Text(tr(Res.string.action_close)) }
            },
            dismissButton = {
                if (state.openProblem == NotificationOpenProblem.FAILED) {
                    TextButton(viewModel::dismissOpenProblem) { Text(tr(Res.string.action_retry)) }
                }
            },
        )
    }
}

@Composable
private fun NotificationSettingsRoute(
    viewModel: NotificationSettingsViewModel,
    onClose: () -> Unit,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val openedRevision = remember(viewModel) { state.saveRevision }
    LaunchedEffect(viewModel, state.saveRevision) {
        if (state.saveRevision > openedRevision) onClose()
    }
    NotificationSettingsSheet(
        state = state,
        onSave = viewModel::savePreferences,
        onRetryLoad = viewModel::retryLoad,
        onRetrySave = viewModel::retrySave,
        onRetrySync = viewModel::retrySync,
        onOpenSystemSettings = viewModel::openSystemSettings,
        onDismiss = { if (!viewModel.state.value.isSaving) onClose() },
    )
}
