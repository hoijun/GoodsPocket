package goods.pocket.app.presentation.navigation

import androidx.lifecycle.ViewModel
import goods.pocket.app.presentation.navigation.ActiveDetail
import goods.pocket.app.presentation.navigation.ActiveEditor
import goods.pocket.app.presentation.navigation.PendingDelete
import goods.pocket.app.presentation.navigation.QuickAddTarget
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

data class ShellUiState(
    val destination: AppDestination = AppDestination.Home,
    val primaryDestination: AppDestination = AppDestination.Home,
    val isQuickAddOpen: Boolean = false,
    val quickAddTarget: QuickAddTarget = QuickAddTarget.COLLECTION_ENTRY,
    val detail: ActiveDetail? = null,
    val editor: ActiveEditor? = null,
    val pendingDelete: PendingDelete? = null,
    val isNotificationSettingsOpen: Boolean = false,
    val settingsEntryId: Long? = null,
    val notificationSettingsEntryId: Long? = null,
    val tutorialEntryId: Long? = null,
    val tutorialReplay: Boolean = false,
)

class ShellViewModel : ViewModel() {
    private var nextEntryId = 0L
    private val tabEntries = AppDestination.primaryDestinations.associateWith { newEntry() }
    private var settingsEntry: ScreenEntry? = null
    private var currentNotificationSettingsEntry: ScreenEntry? = null
    private var currentTutorialEntry: ScreenEntry? = newEntry()
    private val _state = MutableStateFlow(
        ShellUiState(tutorialEntryId = currentTutorialEntry?.id),
    )
    val state = _state.asStateFlow()

    val tutorialEntry: ScreenEntry? get() = currentTutorialEntry
    val notificationSettingsEntry: ScreenEntry? get() = currentNotificationSettingsEntry

    fun screenEntry(destination: AppDestination): ScreenEntry =
        if (destination == AppDestination.Settings) {
            checkNotNull(settingsEntry) { "Settings has no open navigation entry" }
        } else {
            checkNotNull(tabEntries[destination]) { "Unknown tab destination" }
        }

    fun navigate(destination: AppDestination) {
        if (destination == AppDestination.Settings) {
            if (settingsEntry == null) settingsEntry = newEntry()
        } else {
            settingsEntry?.close()
            settingsEntry = null
        }
        updateNavigation {
            it.closed().copy(
                destination = destination,
                settingsEntryId = settingsEntry?.id,
                primaryDestination = if (destination ==
                    AppDestination.Settings
                ) {
                    it.primaryDestination
                } else {
                    destination
                },
            )
        }
    }

    fun openTutorial(replay: Boolean = false): Long {
        currentTutorialEntry?.close()
        val entry = newEntry()
        currentTutorialEntry = entry
        updateNavigation { it.copy(tutorialEntryId = entry.id, tutorialReplay = replay) }
        return entry.id
    }

    fun closeTutorial(entryId: Long) {
        val entry = currentTutorialEntry ?: return
        if (entry.id != entryId) return
        entry.close()
        currentTutorialEntry = null
        updateNavigation { it.copy(tutorialEntryId = null, tutorialReplay = false) }
    }

    fun back() {
        val current = _state.value
        when {
            current.pendingDelete != null -> dismissDelete()
            current.editor != null -> closeEditor()
            current.detail != null -> closeDetail()
            current.isQuickAddOpen -> closeQuickAdd()
            current.isNotificationSettingsOpen -> closeNotificationSettings()
            current.destination == AppDestination.Settings -> navigate(current.primaryDestination)
        }
    }

    fun openQuickAdd() {
        updateNavigation { it.closed().copy(isQuickAddOpen = true) }
    }

    fun closeQuickAdd() {
        updateNavigation { it.copy(isQuickAddOpen = false) }
    }

    fun openNotificationSettings() {
        if (currentNotificationSettingsEntry == null) currentNotificationSettingsEntry = newEntry()
        updateNavigation { it.closed().copy(isNotificationSettingsOpen = true) }
    }

    fun closeNotificationSettings() {
        updateNavigation { it.copy(isNotificationSettingsOpen = false) }
    }

    fun selectQuickAddTarget(target: QuickAddTarget) {
        updateNavigation { it.copy(quickAddTarget = target) }
    }

    fun showDetail(detail: ActiveDetail) {
        updateNavigation { it.closed().copy(detail = detail) }
    }

    fun closeDetail() {
        updateNavigation { it.copy(detail = null) }
    }

    fun showEditor(editor: ActiveEditor) {
        updateNavigation { it.closed().copy(editor = editor) }
    }

    fun closeEditor() {
        updateNavigation { current ->
            current.closed().copy(
                detail = when (val editor = current.editor) {
                    is ActiveEditor.CollectionEntryEditor -> ActiveDetail.CollectionEntryDetail(
                        editor.entryId,
                    )
                    is ActiveEditor.EventEditor -> ActiveDetail.EventDetail(editor.eventId)
                    null -> null
                },
            )
        }
    }

    fun requestDelete(pending: PendingDelete) {
        updateNavigation { it.closed().copy(pendingDelete = pending) }
    }

    fun dismissDelete() {
        updateNavigation { current ->
            current.closed().copy(
                detail = when (val pending = current.pendingDelete) {
                    is PendingDelete.ItemDelete -> ActiveDetail.CollectionEntryDetail(
                        pending.itemId,
                    )
                    is PendingDelete.PreorderCancel -> ActiveDetail.CollectionEntryDetail(
                        pending.preorderId,
                    )
                    is PendingDelete.EventDelete -> ActiveDetail.EventDetail(pending.eventId)
                    null -> null
                },
            )
        }
    }

    private fun updateNavigation(transform: (ShellUiState) -> ShellUiState) {
        _state.update { current ->
            val next = transform(current)
            if (!next.isNotificationSettingsOpen) {
                currentNotificationSettingsEntry?.close()
                currentNotificationSettingsEntry = null
            }
            next.copy(notificationSettingsEntryId = currentNotificationSettingsEntry?.id)
        }
    }

    private fun ShellUiState.closed() = copy(
        isQuickAddOpen = false,
        quickAddTarget = QuickAddTarget.COLLECTION_ENTRY,
        detail = null,
        editor = null,
        pendingDelete = null,
        isNotificationSettingsOpen = false,
    )

    private fun newEntry(): ScreenEntry = ScreenEntry(nextEntryId++)

    override fun onCleared() {
        tabEntries.values.forEach(ScreenEntry::close)
        settingsEntry?.close()
        settingsEntry = null
        currentTutorialEntry?.close()
        currentTutorialEntry = null
        currentNotificationSettingsEntry?.close()
        currentNotificationSettingsEntry = null
    }
}
