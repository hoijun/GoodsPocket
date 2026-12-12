package goods.pocket.app.presentation

import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.test.platform.app.InstrumentationRegistry
import goods.pocket.app.domain.collection.CollectionEntry
import goods.pocket.app.domain.collection.CollectionEntryStatus
import goods.pocket.app.domain.event.Event
import goods.pocket.app.domain.event.EventType
import goods.pocket.app.presentation.collection.CollectionSegment
import goods.pocket.app.presentation.designsystem.GoodsPocketTheme
import goods.pocket.app.presentation.qa.AppFlowQaFixture
import goods.pocket.app.presentation.tutorial.TutorialStep
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test

class TutorialInteractionTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private lateinit var fixture: AppFlowQaFixture

    @Before
    fun prepareIsolatedApp() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        check(context.packageName == "goods.pocket.app.qa")
        fixture = AppFlowQaFixture(context, hasSeenTutorial = false)
    }

    @After
    fun closeIsolatedApp() {
        fixture.close()
    }

    @Test
    fun firstVisitUsesRealControlsAndFinishesWithoutCreatingRecords() {
        showApp()
        compose.onNodeWithContentDescription("Quick Add").performClick()
        compose.onNodeWithText("Reserved").performClick()
        compose.onNodeWithContentDescription("Close").performClick()
        compose.onNodeWithText("Collection").performClick()
        compose.onNodeWithText("Reserved").performClick()
        compose.onNodeWithText("Events").performClick()
        compose.onNodeWithTag("tutorial_finish").performClick()
        waitUntilClosed()
        compose.onNodeWithContentDescription("GoodsPocket").assertIsDisplayed()
        runBlocking { assertTrue(fixture.tutorial.hasSeenIntro()) }
        runBlocking {
            assertEquals(emptyList(), fixture.entries.getAllEntries())
            assertEquals(emptyList(), fixture.events.getEvents())
        }
    }

    @Test
    fun skippingFromQuickAddClosesTheUnstoredDraft() {
        showApp()
        compose.onNodeWithContentDescription("Quick Add").performClick()
        compose.onNodeWithText("Reserved").performClick()
        compose.onNodeWithTag("tutorial_skip").performClick()
        waitUntilClosed()
        compose.onNodeWithTag("sheet_header").assertDoesNotExist()
        runBlocking {
            assertEquals(emptyList(), fixture.entries.getAllEntries())
            assertEquals(emptyList(), fixture.events.getEvents())
        }
    }

    @Test
    fun nativeBackClosesTheDraftThenRootBackSkipsTheGuide() {
        showApp()
        compose.onNodeWithContentDescription("Quick Add").performClick()
        compose.onNodeWithText("Reserved").assertIsDisplayed()
        InstrumentationRegistry.getInstrumentation().waitForIdleSync()
        InstrumentationRegistry.getInstrumentation().sendKeyDownUpSync(KeyEvent.KEYCODE_BACK)
        compose.waitUntil(5_000) {
            fixture.session.tutorial.state.value.step ==
                TutorialStep.OpenCollection
        }
        compose.onNodeWithText("Collection").assertIsDisplayed()
        InstrumentationRegistry.getInstrumentation().sendKeyDownUpSync(KeyEvent.KEYCODE_BACK)
        waitUntilClosed()
        runBlocking { assertTrue(fixture.tutorial.hasSeenIntro()) }
    }

    @Test
    fun settingsReplaysTheGuideAndPreservesExistingRecords() {
        val entry = CollectionEntry(
            id = "tutorial-retained",
            name = "Existing item",
            category = "figure",
            status = CollectionEntryStatus.RESERVED,
            reservation = goods.pocket.app.domain.collection.ReservationDetails(
                orderDate = "2028-02-01",
                totalPrice = 12300,
            ),
            releaseDate = "2028-04-01",
            createdAt = AppFlowQaFixture.TIMESTAMP,
            updatedAt = AppFlowQaFixture.TIMESTAMP,
        )
        val event = Event(
            id = "tutorial-event",
            title = "Existing event",
            targetDate = "2028-04-02",
            eventType = EventType.RELEASE,
            relatedEntryId = entry.id,
            createdAt = AppFlowQaFixture.TIMESTAMP,
            updatedAt = AppFlowQaFixture.TIMESTAMP,
        )
        runBlocking {
            fixture.entries.createEntry(entry)
            fixture.events.createEvent(event)
        }
        showApp()
        compose.onNodeWithTag("tutorial_skip").performClick()
        waitUntilClosed()
        compose.onNodeWithText("My").performClick()
        compose.onNodeWithText("Settings").performScrollTo().performClick()
        compose.onNodeWithText("Replay tutorial").performClick()
        compose.onNodeWithContentDescription("Quick Add").performClick()
        compose.onNodeWithText("Reserved").performClick()
        compose.onNodeWithContentDescription("Close").performClick()
        compose.onNodeWithText("Collection").performClick()
        compose.onNodeWithText("Reserved").performClick()
        compose.runOnIdle {
            assertEquals(CollectionSegment.RESERVED, fixture.session.collection.state.value.segment)
        }
        compose.onNodeWithText("Events").performClick()
        compose.onNodeWithTag("tutorial_finish").performClick()
        waitUntilClosed()
        runBlocking {
            assertEquals(listOf(entry), fixture.entries.getAllEntries())
            assertEquals(listOf(event), fixture.events.getEvents())
            assertTrue(fixture.tutorial.hasSeenIntro())
        }
    }

    @Test
    fun headerDragDismissesTheTutorialDraftAndAdvancesToCollection() {
        showApp()
        compose.onNodeWithContentDescription("Quick Add").performClick()
        compose.onNodeWithText("Reserved").assertIsDisplayed()
        compose.onNodeWithTag("sheet_header").performTouchInput {
            swipe(Offset(24f, 24f), Offset(24f, 300f), 600)
        }
        compose.waitUntil(5_000) {
            fixture.session.tutorial.state.value.step ==
                TutorialStep.OpenCollection
        }
        compose.onNodeWithText("Collection").assertIsDisplayed()
        compose.onNodeWithTag("sheet_header").assertDoesNotExist()
    }

    @Test
    fun everyStageCanBeSkippedWithoutCreatingRecords() {
        showApp()
        TutorialStep.entries.forEachIndexed { index, step ->
            if (index > 0) {
                compose.runOnIdle { assertTrue(fixture.session.tutorial.startAgain()) }
            }
            while (fixture.session.tutorial.state.value.step != step) {
                when (fixture.session.tutorial.state.value.step) {
                    TutorialStep.OpenQuickAdd -> compose.onNodeWithContentDescription(
                        "Quick Add",
                    ).performClick()
                    TutorialStep.ChooseReserved -> compose.onNodeWithText("Reserved").performClick()
                    TutorialStep.CloseQuickAdd -> compose.onNodeWithContentDescription(
                        "Close",
                    ).performClick()
                    TutorialStep.OpenCollection -> compose.onNodeWithText(
                        "Collection",
                    ).performClick()
                    TutorialStep.ChooseReservedFilter -> compose.onNodeWithText(
                        "Reserved",
                    ).performClick()
                    TutorialStep.OpenEvents -> compose.onNodeWithText("Events").performClick()
                    else -> error("Unexpected tutorial state")
                }
            }
            compose.onNodeWithTag("tutorial_skip").performClick()
            waitUntilClosed()
        }
        runBlocking {
            assertTrue(fixture.tutorial.hasSeenIntro())
            assertEquals(emptyList(), fixture.entries.getAllEntries())
            assertEquals(emptyList(), fixture.events.getEvents())
        }
    }

    private fun showApp() {
        compose.setContent {
            GoodsPocketTheme { GoodsPocketApp(fixture.session) }
        }
        compose.waitUntil(5_000) {
            compose.onAllNodesWithTag("tutorial_card").fetchSemanticsNodes().isNotEmpty()
        }
    }

    private fun waitUntilClosed() {
        compose.waitUntil(5_000) {
            compose.onAllNodesWithTag("tutorial_card").fetchSemanticsNodes().isEmpty() &&
                !fixture.session.shell.state.value.isQuickAddOpen &&
                fixture.session.shell.state.value.destination ==
                goods.pocket.app.presentation.navigation.AppDestination.Home
        }
    }
}
