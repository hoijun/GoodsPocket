package goods.pocket.app.presentation.navigation

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class NavigationSnapshotTest {
    @Test
    fun allRestorableRoutesAndOverlaysRoundTripWithoutRuntimeIds() {
        val base = ShellUiState(
            destination = AppDestination.Settings,
            primaryDestination = AppDestination.Events,
            settingsEntryId = 99L,
            tutorialEntryId = null,
        )
        val states = listOf(
            base,
            base.copy(detail = ActiveDetail.CollectionEntryDetail("collection/with spaces")),
            base.copy(detail = ActiveDetail.EventDetail("event")),
            base.copy(
                editor = ActiveEditor.CollectionEntryEditor("collection"),
                editorEntryId = 101L,
            ),
            base.copy(editor = ActiveEditor.EventEditor("event")),
            base.copy(pendingDelete = PendingDelete.ItemDelete("collection")),
            base.copy(pendingDelete = PendingDelete.PreorderCancel("reservation")),
            base.copy(pendingDelete = PendingDelete.EventDelete("event")),
            base.copy(
                isQuickAddOpen = true,
                quickAddTarget = QuickAddTarget.EVENT,
                quickAddEntryId = 102L,
            ),
            base.copy(isNotificationSettingsOpen = true, notificationSettingsEntryId = 103L),
            base.copy(tutorialEntryId = null, tutorialReplay = false),
        )

        states.forEach { original ->
            val snapshot = original.toNavigationSnapshot()
            val restored = checkNotNull(snapshot.toShellUiState())
            assertEquals(snapshot, restored.toNavigationSnapshot())
            assertNull(restored.settingsEntryId)
            assertNull(restored.editorEntryId)
            assertNull(restored.quickAddEntryId)
            assertNull(restored.notificationSettingsEntryId)
        }
    }

    @Test
    fun incompleteTutorialRestartsWithoutItsPreviousOverlayOnANewHost() {
        listOf(false, true).forEach { replay ->
            val original = ShellUiState(
                destination = AppDestination.Collection,
                isQuickAddOpen = true,
                tutorialEntryId = 100L,
                tutorialReplay = replay,
            )
            val restored = checkNotNull(original.toNavigationSnapshot().toShellUiState())
            assertEquals(AppDestination.Home, restored.destination)
            assertFalse(restored.isQuickAddOpen)
            assertEquals(0L, restored.tutorialEntryId)
            assertEquals(replay, restored.tutorialReplay)
        }
    }

    @Test
    fun unknownVersionsAndTruncatedSnapshotsAreRejected() {
        assertNull(emptyList<String>().toShellUiState())
        assertNull(
            listOf("3", "home", "home", "none", "", "collection", "closed", "").toShellUiState(),
        )
    }

    @Test
    fun unknownRoutesAndEmptyTargetsFallBackToSafeNavigation() {
        val restored = checkNotNull(
            listOf("2", "unknown", "unknown", "collection-editor", "", "unknown", "closed", "")
                .toShellUiState(),
        )
        assertEquals(AppDestination.Home, restored.destination)
        assertEquals(AppDestination.Home, restored.primaryDestination)
        assertNull(restored.editor)
        assertNull(restored.tutorialEntryId)
        assertFalse(restored.isQuickAddOpen)
        assertFalse(restored.isNotificationSettingsOpen)
        assertTrue(restored.settingsEntryId == null)
    }
}
