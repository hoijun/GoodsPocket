@file:OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)

package goods.pocket.app.presentation.navigation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNotSame
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain

class ScreenEntryLifecycleTest {
    @Test
    fun unusedTabsHaveNoStoreUntilRequested() = withShell { shell, _ ->
        AppDestination.primaryDestinations.forEach { assertNull(shell.peekScreenEntry(it)) }
        val collection = shell.screenEntry(AppDestination.Collection)
        shell.navigate(AppDestination.Home)
        assertSame(collection, shell.peekScreenEntry(AppDestination.Collection))
        assertNull(shell.peekScreenEntry(AppDestination.Home))
        assertNull(shell.peekScreenEntry(AppDestination.Events))
        assertNull(shell.peekScreenEntry(AppDestination.My))
    }

    @Test
    fun replacingAnEditorCancelsItsWorkAndRejectsItsOldCloseCallback() = withShell { shell, _ ->
        val home = probe(shell.screenEntry(AppDestination.Home))
        shell.showEditor(ActiveEditor.CollectionEntryEditor("first"))
        val firstEntry = checkNotNull(shell.editorEntry)
        val first = probe(firstEntry)
        runCurrent()

        shell.showEditor(ActiveEditor.EventEditor("second"))
        val secondEntry = checkNotNull(shell.editorEntry)
        val second = probe(secondEntry)
        runCurrent()
        shell.closeEditor(firstEntry.id)

        assertTrue(first.wasCleared)
        assertTrue(first.cancellationFinished)
        assertNotEquals(firstEntry.id, secondEntry.id)
        assertSame(secondEntry, shell.editorEntry)
        assertTrue(second.work.isActive)
        assertTrue(home.work.isActive)
        shell.closeEditor(secondEntry.id)
        runCurrent()
        assertTrue(second.cancellationFinished)
        assertNull(shell.editorEntry)
        assertEquals(ActiveDetail.EventDetail("second"), shell.state.value.detail)
    }

    @Test
    fun quickAddKeepsBothDraftOwnersAcrossTargetChangesButNotAcrossVisits() = withShell {
            shell,
            _,
        ->
        shell.openQuickAdd()
        val firstEntry = checkNotNull(shell.quickAddEntry)
        val first = probe(firstEntry)
        runCurrent()
        shell.selectQuickAddTarget(QuickAddTarget.EVENT)
        assertSame(firstEntry, shell.quickAddEntry)
        shell.navigate(AppDestination.Events)
        runCurrent()
        assertTrue(first.cancellationFinished)
        assertNull(shell.quickAddEntry)

        shell.openQuickAdd()
        val reopened = checkNotNull(shell.quickAddEntry)
        shell.closeQuickAdd(firstEntry.id)
        assertSame(reopened, shell.quickAddEntry)
        assertTrue(shell.state.value.isQuickAddOpen)
        shell.closeQuickAdd(reopened.id)
        assertNull(shell.quickAddEntry)
    }

    @Test
    fun oldNotificationCloseCannotDismissAReplacementScreen() = withShell { shell, _ ->
        shell.openNotificationSettings()
        val first = checkNotNull(shell.notificationSettingsEntry)
        shell.closeNotificationSettings(first.id)
        shell.openNotificationSettings()
        val replacement = checkNotNull(shell.notificationSettingsEntry)
        shell.closeNotificationSettings(first.id)
        assertSame(replacement, shell.notificationSettingsEntry)
        assertTrue(shell.state.value.isNotificationSettingsOpen)
    }

    @Test
    fun finalHostClearCancelsAnOpenEditor() = withShell { shell, root ->
        shell.showEditor(ActiveEditor.CollectionEntryEditor("entry"))
        val editor = probe(checkNotNull(shell.editorEntry))
        runCurrent()
        root.clear()
        runCurrent()
        assertTrue(editor.wasCleared)
        assertTrue(editor.cancellationFinished)
        assertNull(shell.editorEntry)
    }

    @Test
    fun finalHostClearCancelsAnOpenQuickAdd() = withShell { shell, root ->
        shell.openQuickAdd()
        val editor = probe(checkNotNull(shell.quickAddEntry))
        runCurrent()
        root.clear()
        runCurrent()
        assertTrue(editor.wasCleared)
        assertTrue(editor.cancellationFinished)
        assertNull(shell.quickAddEntry)
    }

    @Test
    fun restoringNavigationReplacesOldWorkWithoutReplayingIt() = withShell { shell, _ ->
        shell.closeTutorial(checkNotNull(shell.tutorialEntry).id)
        shell.navigate(AppDestination.Events)
        shell.showEditor(ActiveEditor.EventEditor("event-id"))
        val first = probe(checkNotNull(shell.editorEntry))
        first.draft = "old in-memory state"
        runCurrent()
        val saved = shell.snapshot()

        shell.restore(saved)
        val restored = probe(checkNotNull(shell.editorEntry))
        runCurrent()

        assertTrue(first.cancellationFinished)
        assertNotSame(first, restored)
        assertEquals("", restored.draft)
        assertEquals(AppDestination.Events, shell.state.value.destination)
        assertEquals(ActiveEditor.EventEditor("event-id"), shell.state.value.editor)
        assertEquals(saved, shell.snapshot())
    }

    @Test
    fun restoredHostRechecksHistoryWithoutDiscardingTheOpenDraft() = withShell { shell, _ ->
        shell.closeTutorial(checkNotNull(shell.tutorialEntry).id)
        shell.openQuickAdd()
        val saved = shell.snapshot()
        shell.restore(saved)
        val check = checkNotNull(shell.tutorialEntry)
        assertTrue(shell.state.value.isQuickAddOpen)
        assertEquals(saved, shell.snapshot())

        shell.closeQuickAdd()
        shell.tutorialStarted(check.id)
        shell.openQuickAdd()
        shell.restore(shell.snapshot())
        assertFalse(shell.state.value.isQuickAddOpen)
        assertEquals(AppDestination.Home, shell.state.value.destination)
        checkNotNull(shell.tutorialEntry)

        // A new draft opened before the guide restarts belongs to the user.
        shell.openQuickAdd()
        val key = checkNotNull(shell.state.value.quickAddSaveKey)
        shell.restore(shell.snapshot())
        assertTrue(shell.state.value.isQuickAddOpen)
        assertEquals(key, shell.state.value.quickAddSaveKey)
    }

    @Test
    fun unfinishedHistoryCheckKeepsQuickAddOnTheNextHost() = withShell { shell, _ ->
        shell.openQuickAdd()
        val key = checkNotNull(shell.state.value.quickAddSaveKey)
        val restored = ShellViewModel(VisitIds(), shell.snapshot())
        assertTrue(restored.state.value.isQuickAddOpen)
        assertEquals(key, restored.state.value.quickAddSaveKey)
        assertTrue(restored.state.value.checkingTutorialHistory)
    }

    @Test
    fun quickAddSaveIdentitySurvivesRestoreButChangesForTheNextVisit() = withShell { shell, _ ->
        shell.closeTutorial(checkNotNull(shell.tutorialEntry).id)
        shell.openQuickAdd()
        val originalKey = checkNotNull(shell.state.value.quickAddSaveKey)
        val saved = shell.snapshot()
        shell.restore(saved)
        assertEquals(originalKey, shell.state.value.quickAddSaveKey)
        shell.selectQuickAddTarget(QuickAddTarget.EVENT)
        assertEquals(originalKey, shell.state.value.quickAddSaveKey)
        shell.closeQuickAdd()
        shell.openQuickAdd()
        assertNotEquals(originalKey, shell.state.value.quickAddSaveKey)
    }

    @Test
    fun switchingTabsRetainsEachEntryAndItsIndependentWork() = withShell { shell, _ ->
        val entries = AppDestination.primaryDestinations.associateWith(shell::screenEntry)
        val probes = entries.mapValues { (_, entry) -> probe(entry) }
        runCurrent()

        AppDestination.primaryDestinations.reversed().forEach(shell::navigate)

        entries.forEach { (destination, entry) ->
            assertSame(entry, shell.screenEntry(destination))
            assertSame(probes[destination], probe(shell.screenEntry(destination)))
            assertTrue(checkNotNull(probes[destination]).work.isActive)
        }
    }

    @Test
    fun closingSettingsCancelsOnlyThatEntryAndReopeningCreatesFreshState() = withShell { shell, _ ->
        val home = probe(shell.screenEntry(AppDestination.Home))
        shell.navigate(AppDestination.Settings)
        val firstEntry = shell.screenEntry(AppDestination.Settings)
        val first = probe(firstEntry)
        first.draft = "unsaved"
        runCurrent()
        shell.navigate(AppDestination.Settings)
        assertSame(firstEntry, shell.screenEntry(AppDestination.Settings))

        shell.back()
        runCurrent()

        assertTrue(first.wasCleared)
        assertTrue(first.work.isCancelled)
        assertTrue(first.cancellationFinished)
        assertTrue(home.work.isActive)
        assertNull(shell.state.value.settingsEntryId)
        assertFailsWith<IllegalStateException> { shell.screenEntry(AppDestination.Settings) }

        shell.navigate(AppDestination.Settings)
        val secondEntry = shell.screenEntry(AppDestination.Settings)
        val second = probe(secondEntry)
        assertNotEquals(firstEntry.id, secondEntry.id)
        assertNotSame(first, second)
        assertEquals("", second.draft)
        assertTrue(second.work.isActive)
    }

    @Test
    fun completedTutorialClosesItsEntryAndStaleCallbacksCannotCloseReplay() = withShell {
            shell,
            _,
        ->
        val initialEntry = checkNotNull(shell.tutorialEntry)
        val initial = probe(initialEntry)
        runCurrent()
        shell.closeTutorial(initialEntry.id)
        runCurrent()
        assertTrue(initial.wasCleared)
        assertTrue(initial.cancellationFinished)
        assertNull(shell.tutorialEntry)
        assertNull(shell.state.value.tutorialEntryId)

        val replayId = shell.openTutorial(replay = true)
        val replayEntry = checkNotNull(shell.tutorialEntry)
        val replay = probe(replayEntry)
        shell.closeTutorial(initialEntry.id)
        assertEquals(replayId, replayEntry.id)
        assertTrue(shell.state.value.tutorialReplay)
        assertSame(replayEntry, shell.tutorialEntry)
        assertTrue(replay.work.isActive)
        assertFalse(replay.wasCleared)
    }

    @Test
    fun finalHostClearCancelsEveryRemainingTabAndTransientEntry() = withShell { shell, root ->
        shell.navigate(AppDestination.Settings)
        shell.openNotificationSettings()
        val entries = AppDestination.primaryDestinations.map(shell::screenEntry) +
            shell.screenEntry(AppDestination.Settings) + checkNotNull(shell.tutorialEntry) +
            checkNotNull(shell.notificationSettingsEntry)
        val probes = entries.map(::probe)
        runCurrent()

        root.clear()
        runCurrent()

        probes.forEach {
            assertTrue(it.wasCleared)
            assertTrue(it.work.isCancelled)
            assertTrue(it.cancellationFinished)
        }
    }

    private fun withShell(test: TestScope.(ShellViewModel, ViewModelStore) -> Unit) = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val root = ViewModelStore()
        val shell = ViewModelProvider.create(
            root,
            viewModelFactory {
                initializer { ShellViewModel(VisitIds()) }
            },
        )[ShellViewModel::class]
        try {
            test(shell, root)
        } finally {
            root.clear()
            runCurrent()
            Dispatchers.resetMain()
        }
    }

    private fun probe(entry: ScreenEntry): ProbeViewModel = ViewModelProvider.create(
        entry,
        viewModelFactory {
            initializer { ProbeViewModel() }
        },
    )[ProbeViewModel::class]

    private class ProbeViewModel : ViewModel() {
        var draft = ""
        var wasCleared = false
        var cancellationFinished = false
        val work: Job = viewModelScope.launch {
            try {
                awaitCancellation()
            } finally {
                cancellationFinished = true
            }
        }

        override fun onCleared() {
            wasCleared = true
        }
    }
}
