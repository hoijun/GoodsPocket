package goods.pocket.app.presentation.navigation

import androidx.lifecycle.ViewModel
import goods.pocket.app.domain.service.IdGenerator
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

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
    val editorSaveKey: String? = null,
    val editorEntryId: Long? = null,
    val quickAddEntryId: Long? = null,
    val quickAddSaveKey: String? = null,
    val tutorialEntryId: Long? = null,
    val tutorialReplay: Boolean = false,
    val checkingTutorialHistory: Boolean = false,
)

class ShellViewModel(private val ids: IdGenerator, restoredSnapshot: List<String>? = null) :
    ViewModel() {
    private var nextEntryId = 0L
    private val entries = mutableMapOf<EntryKey, ScreenEntry>()
    private var isCleared = false
    private val _state = MutableStateFlow(reconcile(restoredState(restoredSnapshot)))
    val state: StateFlow<ShellUiState> = _state.asStateFlow()

    val tutorialEntry: ScreenEntry?
        get() = state.value.tutorialEntryId?.let { entries[EntryKey.Tutorial(it)] }
    val notificationSettingsEntry: ScreenEntry? get() = entries[EntryKey.NotificationSettings]
    val editorEntry: ScreenEntry?
        get() = state.value.editor?.let { entries[EntryKey.Editor(it)] }
    val quickAddEntry: ScreenEntry? get() = entries[EntryKey.QuickAdd]

    /** Creates only a requested tab; revisiting it reuses its store. */
    fun screenEntry(destination: AppDestination): ScreenEntry {
        check(!isCleared) { "The navigation host has already closed" }
        if (destination == AppDestination.Settings) {
            return checkNotNull(entries[EntryKey.Settings]) {
                "Settings has no open navigation entry"
            }
        }
        check(destination in AppDestination.primaryDestinations) { "Unknown tab destination" }
        return entries.getOrPut(EntryKey.Tab(destination)) { newEntry() }
    }

    fun peekScreenEntry(destination: AppDestination): ScreenEntry? = entries[
        if (destination ==
            AppDestination.Settings
        ) {
            EntryKey.Settings
        } else {
            EntryKey.Tab(destination)
        },
    ]

    fun snapshot(): List<String> = state.value.toNavigationSnapshot()

    /** Restores identifiers only. Commands, completion callbacks and old stores are never replayed. */
    fun restore(snapshot: List<String>) {
        check(!isCleared) { "The navigation host has already closed" }
        clearEntries()
        _state.value = reconcile(restoredState(snapshot))
    }

    fun navigate(destination: AppDestination) {
        updateNavigation {
            it.closed().copy(
                destination = destination,
                primaryDestination = if (destination == AppDestination.Settings) {
                    it.primaryDestination
                } else {
                    destination
                },
            )
        }
    }

    fun openTutorial(replay: Boolean = false): Long {
        val requestId = nextEntryId++
        updateNavigation {
            it.copy(
                tutorialEntryId = requestId,
                tutorialReplay = replay,
                checkingTutorialHistory = false,
            )
        }
        return requestId
    }

    fun tutorialStarted(entryId: Long) {
        if (tutorialEntry?.id != entryId) return
        updateNavigation { it.copy(checkingTutorialHistory = false) }
    }

    fun closeTutorial(entryId: Long) {
        if (tutorialEntry?.id != entryId) return
        updateNavigation {
            it.copy(tutorialEntryId = null, tutorialReplay = false, checkingTutorialHistory = false)
        }
    }

    fun back() {
        val current = state.value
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
        val saveKey = state.value.quickAddSaveKey.takeIf { state.value.isQuickAddOpen }
            ?: "quick-add-${nextEntryId++}"
        updateNavigation { it.closed().copy(isQuickAddOpen = true, quickAddSaveKey = saveKey) }
    }

    fun closeQuickAdd() = closeQuickAdd(quickAddEntry?.id)

    fun closeQuickAdd(entryId: Long?) {
        if (entryId == null || quickAddEntry?.id != entryId) return
        updateNavigation { it.copy(isQuickAddOpen = false, quickAddSaveKey = null) }
    }

    fun openNotificationSettings() {
        updateNavigation { it.closed().copy(isNotificationSettingsOpen = true) }
    }

    fun closeNotificationSettings() = closeNotificationSettings(notificationSettingsEntry?.id)

    fun closeNotificationSettings(entryId: Long?) {
        if (entryId == null || notificationSettingsEntry?.id != entryId) return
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
        if (state.value.editor == editor) return
        updateNavigation {
            it.closed().copy(editor = editor, editorSaveKey = ids.generate("editor"))
        }
    }

    fun closeEditor() = closeEditor(editorEntry?.id)

    fun closeEditor(entryId: Long?) {
        if (entryId == null || editorEntry?.id != entryId) return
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
        if (isCleared) return
        // Navigation runs on the UI thread. Reconciliation must run exactly once, outside a CAS loop.
        _state.value = reconcile(transform(_state.value))
    }

    /** Every transition declares the live transient entries; removed entries are always cleared here. */
    private fun reconcile(next: ShellUiState): ShellUiState {
        val desired = buildSet {
            if (next.destination == AppDestination.Settings) add(EntryKey.Settings)
            if (next.isNotificationSettingsOpen) add(EntryKey.NotificationSettings)
            if (next.isQuickAddOpen) add(EntryKey.QuickAdd)
            next.editor?.let { add(EntryKey.Editor(it)) }
            next.tutorialEntryId?.let { add(EntryKey.Tutorial(it)) }
        }
        entries.keys.filter { it !is EntryKey.Tab && it !in desired }.forEach { key ->
            entries.remove(key)?.close()
        }
        desired.forEach { key ->
            entries.getOrPut(key) {
                if (key is EntryKey.Tutorial) ScreenEntry(key.requestId) else newEntry()
            }
        }
        return next.copy(
            settingsEntryId = entries[EntryKey.Settings]?.id,
            notificationSettingsEntryId = entries[EntryKey.NotificationSettings]?.id,
            quickAddEntryId = entries[EntryKey.QuickAdd]?.id,
            editorEntryId = next.editor?.let { entries[EntryKey.Editor(it)]?.id },
        )
    }

    private fun restoredState(snapshot: List<String>?): ShellUiState {
        val restored = snapshot?.toShellUiState() ?: ShellUiState(tutorialEntryId = 0L)
        restored.quickAddSaveKey?.removePrefix("quick-add-")?.toLongOrNull()?.let {
            nextEntryId = maxOf(nextEntryId, it + 1)
        }
        val quickAddKey = if (restored.isQuickAddOpen) {
            restored.quickAddSaveKey ?: "quick-add-${nextEntryId++}"
        } else {
            null
        }
        return restored.copy(
            quickAddSaveKey = quickAddKey,
            editorSaveKey = restored.editor?.let {
                restored.editorSaveKey ?: ids.generate("editor")
            },
            // Closing the guide for one session does not prove its history was persisted.
            tutorialEntryId = nextEntryId++,
            checkingTutorialHistory = restored.tutorialEntryId == null,
        )
    }

    private fun ShellUiState.closed(): ShellUiState = copy(
        isQuickAddOpen = false,
        quickAddSaveKey = null,
        quickAddTarget = QuickAddTarget.COLLECTION_ENTRY,
        detail = null,
        editor = null,
        editorSaveKey = null,
        pendingDelete = null,
        isNotificationSettingsOpen = false,
    )

    private fun newEntry(): ScreenEntry = ScreenEntry(nextEntryId++)

    override fun onCleared() {
        isCleared = true
        clearEntries()
    }

    private fun clearEntries() {
        entries.values.forEach(ScreenEntry::close)
        entries.clear()
    }

    private sealed interface EntryKey {
        data class Tab(val destination: AppDestination) : EntryKey
        data object Settings : EntryKey
        data object NotificationSettings : EntryKey
        data object QuickAdd : EntryKey
        data class Editor(val target: ActiveEditor) : EntryKey
        data class Tutorial(val requestId: Long) : EntryKey
    }
}
