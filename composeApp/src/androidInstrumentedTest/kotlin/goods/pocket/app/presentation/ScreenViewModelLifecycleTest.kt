package goods.pocket.app.presentation

import android.view.KeyEvent
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.performClick
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import goods.pocket.app.AppGraphOwner
import goods.pocket.app.MainActivity
import goods.pocket.app.presentation.collection.CollectionViewModel
import goods.pocket.app.presentation.collection.editor.CollectionEditorViewModel
import goods.pocket.app.presentation.events.editor.EventEditorViewModel
import goods.pocket.app.presentation.navigation.ActiveEditor
import goods.pocket.app.presentation.navigation.AppDestination
import goods.pocket.app.presentation.navigation.QuickAddTarget
import goods.pocket.app.presentation.navigation.ShellViewModel
import goods.pocket.app.presentation.notifications.NotificationSettingsViewModel
import goods.pocket.app.presentation.notifications.NotificationViewModel
import goods.pocket.app.presentation.settings.SettingsViewModel
import goods.pocket.app.presentation.tutorial.TutorialViewModel
import goods.pocket.app.testing.UiCheckpointIsolationRule
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNotSame
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue
import kotlinx.coroutines.Job
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ScreenViewModelLifecycleTest {
    @get:Rule
    val checkpointIsolation = UiCheckpointIsolationRule()

    @get:Rule
    val compose = createEmptyComposeRule()

    @Test
    fun quickAddFromHomeDefersCollectionUntilEventSelection() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            val shell = ViewModelProvider(awaitGraph(scenario))[ShellViewModel::class.java]
            compose.runOnIdle {
                shell.tutorialEntry?.let { shell.closeTutorial(it.id) }
                assertEquals(AppDestination.Home, shell.state.value.destination)
                assertNull(shell.peekScreenEntry(AppDestination.Collection))
            }

            val quickAdd = hasContentDescription("Quick Add") or hasContentDescription("빠른 추가")
            compose.onNode(quickAdd).performClick()
            compose.onNode(hasContentDescription("Item name") or hasContentDescription("굿즈명"))
                .assertExists()
            compose.runOnIdle { assertNull(shell.peekScreenEntry(AppDestination.Collection)) }
            compose.onNode(hasContentDescription("Close") or hasContentDescription("닫기"))
                .performClick()
            compose.runOnIdle {
                assertNull(shell.quickAddEntry)
                assertNull(shell.peekScreenEntry(AppDestination.Collection))
            }

            compose.onNode(quickAdd).performClick()
            compose.onNode(
                (hasText("Events") or hasText("이벤트")) and hasAnyAncestor(isDialog()),
            ).performClick()
            compose.onNode(
                hasContentDescription("Related item") or hasContentDescription("연결된 굿즈"),
            ).assertExists()
            compose.runOnIdle {
                assertNotNull(shell.peekScreenEntry(AppDestination.Collection))
                assertNull(shell.peekScreenEntry(AppDestination.Events))
            }
        }
    }

    @Test
    fun tabsSurviveSwitchAndRecreationWhileClosedScreensCancelAndReopenFresh() {
        val scenario = ActivityScenario.launch(MainActivity::class.java)
        try {
            val root = awaitGraph(scenario)
            val shell = ViewModelProvider(root)[ShellViewModel::class.java]
            assertNull(shell.peekScreenEntry(AppDestination.Collection))
            assertNull(shell.peekScreenEntry(AppDestination.Events))
            assertNull(shell.peekScreenEntry(AppDestination.My))
            compose.runOnIdle {
                shell.tutorialEntry?.let { shell.closeTutorial(it.id) }
                shell.navigate(AppDestination.Collection)
            }
            compose.waitForIdle()
            val collection = ViewModelProvider(shell.screenEntry(AppDestination.Collection))[
                CollectionViewModel::class.java,
            ]
            val collectionJob = checkNotNull(collection.viewModelScope.coroutineContext[Job])
            compose.runOnIdle { collection.updateQuery("retained query") }
            compose.onNode((hasText("Home") or hasText("홈")) and hasClickAction()).performClick()
            compose.onNode(
                (hasText("Collection") or hasText("컬렉션")) and hasClickAction(),
            ).performClick()
            compose.runOnIdle {
                assertSame(
                    collection,
                    ViewModelProvider(shell.screenEntry(AppDestination.Collection))[
                        CollectionViewModel::class.java,
                    ],
                )
                assertEquals("retained query", collection.state.value.query)
                assertTrue(collectionJob.isActive)
                shell.navigate(AppDestination.Settings)
            }
            compose.waitForIdle()
            val settingsEntry = shell.screenEntry(AppDestination.Settings)
            val settings = ViewModelProvider(settingsEntry)[SettingsViewModel::class.java]
            val settingsJob = checkNotNull(settings.viewModelScope.coroutineContext[Job])
            scenario.recreate()
            awaitUi()
            scenario.onActivity {
                assertSame(root, ViewModelProvider(it)[AppGraphOwner::class.java])
            }
            assertSame(settingsEntry, shell.screenEntry(AppDestination.Settings))
            assertSame(settings, ViewModelProvider(settingsEntry)[SettingsViewModel::class.java])
            assertTrue(settingsJob.isActive)

            InstrumentationRegistry.getInstrumentation().sendKeyDownUpSync(KeyEvent.KEYCODE_BACK)
            compose.waitForIdle()
            assertTrue(settingsJob.isCancelled)
            assertNull(shell.state.value.settingsEntryId)
            assertTrue(collectionJob.isActive)
            compose.runOnIdle { shell.navigate(AppDestination.Settings) }
            compose.waitForIdle()
            assertNotSame(
                settings,
                ViewModelProvider(shell.screenEntry(AppDestination.Settings))[
                    SettingsViewModel::class.java,
                ],
            )
            val runtime = ViewModelProvider(root)[NotificationViewModel::class.java]
            val runtimeJob = checkNotNull(runtime.viewModelScope.coroutineContext[Job])
            var previousNotificationSettings: NotificationSettingsViewModel? = null
            repeat(2) {
                compose.runOnIdle { shell.openNotificationSettings() }
                compose.waitForIdle()
                val editor = ViewModelProvider(checkNotNull(shell.notificationSettingsEntry))[
                    NotificationSettingsViewModel::class.java,
                ]
                assertNotSame(previousNotificationSettings, editor)
                val editorJob = checkNotNull(editor.viewModelScope.coroutineContext[Job])
                assertTrue(editorJob.isActive)
                InstrumentationRegistry.getInstrumentation().sendKeyDownUpSync(
                    KeyEvent.KEYCODE_BACK,
                )
                compose.waitForIdle()
                assertNull(shell.notificationSettingsEntry)
                assertTrue(editorJob.isCancelled)
                assertTrue(runtimeJob.isActive)
                previousNotificationSettings = editor
            }
            compose.runOnIdle {
                shell.navigate(AppDestination.Home)
                shell.openTutorial(replay = true)
            }
            compose.waitForIdle()
            val tutorial = ViewModelProvider(
                checkNotNull(shell.tutorialEntry),
            )[TutorialViewModel::class.java]
            val tutorialJob = checkNotNull(tutorial.viewModelScope.coroutineContext[Job])
            compose.runOnIdle {
                assertTrue(tutorial.state.value.isActive)
                tutorial.skip()
            }
            compose.waitUntil(10_000) { shell.tutorialEntry == null }
            assertTrue(tutorialJob.isCancelled)
            assertTrue(collectionJob.isActive)
            compose.runOnIdle {
                shell.showEditor(ActiveEditor.CollectionEntryEditor("lifecycle-missing-entry"))
            }
            compose.waitForIdle()
            val firstEditor = ViewModelProvider(checkNotNull(shell.editorEntry))[
                CollectionEditorViewModel::class.java,
            ]
            val firstEditorJob = checkNotNull(firstEditor.viewModelScope.coroutineContext[Job])
            assertTrue(firstEditorJob.isActive)
            compose.runOnIdle { shell.closeEditor() }
            compose.waitForIdle()
            assertNull(shell.editorEntry)
            assertTrue(firstEditorJob.isCancelled)
            assertTrue(collectionJob.isActive)
            compose.runOnIdle {
                shell.showEditor(ActiveEditor.EventEditor("lifecycle-missing-event"))
            }
            compose.waitForIdle()
            val eventEditor = ViewModelProvider(checkNotNull(shell.editorEntry))[
                EventEditorViewModel::class.java,
            ]
            val eventEditorJob = checkNotNull(eventEditor.viewModelScope.coroutineContext[Job])
            compose.runOnIdle { shell.closeEditor() }
            compose.waitForIdle()
            assertTrue(eventEditorJob.isCancelled)
            compose.runOnIdle { shell.openQuickAdd() }
            compose.waitForIdle()
            val quickEntry = checkNotNull(shell.quickAddEntry)
            val quickCollection = ViewModelProvider(
                quickEntry,
            )[CollectionEditorViewModel::class.java]
            val quickCollectionJob =
                checkNotNull(quickCollection.viewModelScope.coroutineContext[Job])
            assertNotSame(firstEditor, quickCollection)
            scenario.recreate()
            awaitUi()
            assertSame(quickEntry, shell.quickAddEntry)
            assertSame(
                quickCollection,
                ViewModelProvider(quickEntry)[CollectionEditorViewModel::class.java],
            )
            compose.runOnIdle { shell.selectQuickAddTarget(QuickAddTarget.EVENT) }
            compose.waitForIdle()
            val quickEvent = ViewModelProvider(quickEntry)[EventEditorViewModel::class.java]
            val quickEventJob = checkNotNull(quickEvent.viewModelScope.coroutineContext[Job])
            assertTrue(quickCollectionJob.isActive)
            compose.runOnIdle { shell.closeQuickAdd() }
            compose.waitForIdle()
            assertTrue(quickCollectionJob.isCancelled)
            assertTrue(quickEventJob.isCancelled)
            assertTrue(collectionJob.isActive)
            compose.runOnIdle { shell.openQuickAdd() }
            compose.waitForIdle()
            val finalQuick = ViewModelProvider(checkNotNull(shell.quickAddEntry))[
                CollectionEditorViewModel::class.java,
            ]
            val finalQuickJob = checkNotNull(finalQuick.viewModelScope.coroutineContext[Job])
            assertNotSame(quickCollection, finalQuick)
            scenario.close()
            assertTrue(finalQuickJob.isCancelled)
            assertTrue(collectionJob.isCancelled)
        } finally {
            scenario.close()
        }
    }

    private fun awaitUi() {
        compose.waitUntil(10_000) {
            compose.onAllNodes(hasClickAction()).fetchSemanticsNodes().isNotEmpty()
        }
        compose.waitForIdle()
    }

    private fun awaitGraph(scenario: ActivityScenario<MainActivity>): AppGraphOwner {
        compose.waitUntil(10_000) {
            var ready = false
            scenario.onActivity { activity ->
                ready = activity.viewModelStore.keys().any { it.endsWith("AppGraphOwner") }
            }
            ready
        }
        lateinit var graph: AppGraphOwner
        scenario.onActivity { graph = ViewModelProvider(it)[AppGraphOwner::class.java] }
        awaitUi()
        return graph
    }
}
