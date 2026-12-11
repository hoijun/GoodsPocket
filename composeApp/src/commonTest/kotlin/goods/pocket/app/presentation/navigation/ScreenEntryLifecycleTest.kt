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
                initializer { ShellViewModel() }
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
