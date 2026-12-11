package goods.pocket.app.presentation

import android.view.KeyEvent
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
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
import goods.pocket.app.presentation.navigation.AppDestination
import goods.pocket.app.presentation.navigation.ShellViewModel
import goods.pocket.app.presentation.notifications.NotificationSettingsViewModel
import goods.pocket.app.presentation.notifications.NotificationViewModel
import goods.pocket.app.presentation.settings.SettingsViewModel
import goods.pocket.app.presentation.tutorial.TutorialViewModel
import kotlin.test.assertEquals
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
    val compose = createEmptyComposeRule()

    @Test
    fun tabsSurviveSwitchAndRecreationWhileClosedScreensCancelAndReopenFresh() {
        val scenario = ActivityScenario.launch(MainActivity::class.java)
        try {
            compose.waitForIdle()
            lateinit var root: AppGraphOwner
            scenario.onActivity { root = ViewModelProvider(it)[AppGraphOwner::class.java] }
            val shell = ViewModelProvider(root)[ShellViewModel::class.java]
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
            compose.waitForIdle()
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
            scenario.close()
            assertTrue(collectionJob.isCancelled)
        } finally {
            scenario.close()
        }
    }
}
