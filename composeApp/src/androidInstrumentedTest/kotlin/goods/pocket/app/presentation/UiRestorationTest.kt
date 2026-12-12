package goods.pocket.app.presentation

import android.content.Context
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.performTextReplacement
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModelProvider
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import goods.pocket.app.AppGraphOwner
import goods.pocket.app.MainActivity
import goods.pocket.app.domain.collection.CollectionRepository
import goods.pocket.app.presentation.collection.editor.CollectionEditorViewModel
import goods.pocket.app.presentation.navigation.ShellViewModel
import kotlin.test.assertEquals
import kotlin.test.assertNotSame
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class UiRestorationTest {
    @get:Rule
    val compose = createEmptyComposeRule()

    @Test
    fun backgroundCheckpointRestoresQuickAddDraftIntoAFreshHostWithoutSavingIt() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        check(context.packageName == "goods.pocket.app.qa")
        val preferences = context.getSharedPreferences("ui-restoration", Context.MODE_PRIVATE)
        val previous = preferences.getString("checkpoint-v1", null)
        check(preferences.edit().remove("checkpoint-v1").commit())
        var scenario: ActivityScenario<MainActivity>? = null
        try {
            val first = ActivityScenario.launch(MainActivity::class.java)
            scenario = first
            val firstGraph = awaitGraph(first)
            val firstShell = ViewModelProvider(firstGraph)[ShellViewModel::class.java]
            val originalIds = runBlocking {
                firstGraph.koin.get<CollectionRepository>().getAllEntries().map { it.id }.toSet()
            }
            compose.runOnIdle {
                firstShell.tutorialEntry?.let { firstShell.closeTutorial(it.id) }
                firstShell.openQuickAdd()
            }
            compose.waitUntil(10_000) {
                compose.onAllNodes(hasSetTextAction()).fetchSemanticsNodes().isNotEmpty()
            }
            compose.onAllNodes(hasSetTextAction())[0].performTextReplacement("Cold host draft")
            compose.waitForIdle()
            val firstEditor = ViewModelProvider(checkNotNull(firstShell.quickAddEntry))[
                CollectionEditorViewModel::class.java,
            ]
            val creationId = firstEditor.creationId
            first.moveToState(Lifecycle.State.CREATED)
            compose.waitUntil(10_000) { preferences.getString("checkpoint-v1", null) != null }
            first.close()

            val second = ActivityScenario.launch(MainActivity::class.java)
            scenario = second
            val secondGraph = awaitGraph(second)
            assertNotSame(firstGraph, secondGraph)
            val secondShell = ViewModelProvider(secondGraph)[ShellViewModel::class.java]
            compose.runOnIdle {
                secondShell.tutorialEntry?.let { secondShell.closeTutorial(it.id) }
                assertTrue(secondShell.state.value.isQuickAddOpen)
            }
            compose.waitUntil(10_000) {
                compose.onAllNodes(hasText("Cold host draft") and hasSetTextAction())
                    .fetchSemanticsNodes().size == 1
            }
            val secondEditor = ViewModelProvider(checkNotNull(secondShell.quickAddEntry))[
                CollectionEditorViewModel::class.java,
            ]
            assertNotSame(firstEditor, secondEditor)
            assertEquals(creationId, secondEditor.creationId)
            assertEquals(
                originalIds,
                runBlocking {
                    secondGraph.koin.get<CollectionRepository>().getAllEntries().map {
                        it.id
                    }.toSet()
                },
            )
        } finally {
            scenario?.close()
            val edit = preferences.edit()
            if (previous ==
                null
            ) {
                edit.remove("checkpoint-v1")
            } else {
                edit.putString("checkpoint-v1", previous)
            }
            check(edit.commit())
        }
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
        compose.waitForIdle()
        return graph
    }
}
