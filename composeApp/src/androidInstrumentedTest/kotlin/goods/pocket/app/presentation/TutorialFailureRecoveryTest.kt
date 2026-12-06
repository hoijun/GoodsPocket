package goods.pocket.app.presentation

import androidx.activity.ComponentActivity
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.platform.app.InstrumentationRegistry
import goods.pocket.app.domain.repository.RepositoryFailure
import goods.pocket.app.domain.repository.RepositoryOperation
import goods.pocket.app.domain.tutorial.TutorialRepository
import goods.pocket.app.presentation.designsystem.GoodsPocketTheme
import goods.pocket.app.presentation.qa.AppFlowQaFixture
import goods.pocket.app.presentation.tutorial.TutorialStep
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Rule
import org.junit.Test

class TutorialFailureRecoveryTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private lateinit var fixture: AppFlowQaFixture
    private val showContent = mutableStateOf(true)

    @After
    fun closeIsolatedApp() {
        if (::fixture.isInitialized) fixture.close()
    }

    @Test
    fun failedHistoryLoadRetriesIntoTheFirstHomeStep() {
        val history = RecoverableTutorialRepository(failedReads = 1)
        showApp(history)
        compose.onNodeWithText("Could not load the guide history").assertIsDisplayed()
        compose.onNodeWithTag("tutorial_card").assertDoesNotExist()

        compose.onNodeWithText("Retry").performClick()
        waitForFirstStep()

        assertEquals(2, history.readAttempts)
        assertEquals(0, history.saveAttempts)
        assertFalse(history.hasStoredHistory)
        compose.onNodeWithContentDescription("Quick Add").assertIsDisplayed()
        assertNoCollectionOrEventRecords()
    }

    @Test
    fun failedSkipSaveRetriesAndClosesAfterHistoryIsStored() {
        val history = RecoverableTutorialRepository(failedWrites = 1)
        showApp(history)
        waitForFirstStep()
        compose.onNodeWithTag("tutorial_skip").performClick()
        compose.onNodeWithText("Could not save the guide history").assertIsDisplayed()
        assertFalse(history.hasStoredHistory)

        compose.onNodeWithTag("tutorial_retry").performClick()
        waitUntilClosed()

        assertEquals(2, history.saveAttempts)
        assertTrue(history.hasStoredHistory)
        assertFalse(fixture.session.tutorial.state.value.hasSaveFailure)
        assertNoCollectionOrEventRecords()
    }

    @Test
    fun continuingAfterSaveFailureClosesWithoutStoringHistory() {
        val history = RecoverableTutorialRepository(failedWrites = 1)
        showApp(history)
        waitForFirstStep()
        compose.onNodeWithTag("tutorial_skip").performClick()
        compose.onNodeWithText("Could not save the guide history").assertIsDisplayed()

        compose.onNodeWithTag("tutorial_continue").performClick()
        waitUntilClosed()

        assertEquals(1, history.saveAttempts)
        assertFalse(history.hasStoredHistory)
        assertFalse(fixture.session.tutorial.state.value.hasSaveFailure)
        assertNoCollectionOrEventRecords()
    }

    @Test
    fun saveCompletingWithoutACompositionStillClosesTheDraftWhenTheHostReturns() {
        val finishSave = CompletableDeferred<Unit>()
        val history = object : TutorialRepository {
            override suspend fun hasSeenIntro() = false
            override suspend fun markIntroSeen() {
                finishSave.await()
            }
        }
        showApp(history)
        waitForFirstStep()
        compose.onNodeWithContentDescription("Quick Add").performClick()
        compose.onNodeWithText("Reserved").assertIsDisplayed()
        compose.onNodeWithTag("tutorial_skip").performClick()
        compose.runOnIdle { showContent.value = false }
        compose.waitForIdle()
        finishSave.complete(Unit)
        compose.waitUntil(5_000) { !fixture.session.tutorial.state.value.isActive }
        compose.runOnIdle { showContent.value = true }
        waitUntilClosed()
        compose.onNodeWithTag("sheet_header").assertDoesNotExist()
        assertNoCollectionOrEventRecords()
    }

    private fun showApp(history: TutorialRepository) {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        check(context.packageName == "goods.pocket.app.qa")
        fixture = AppFlowQaFixture(
            context,
            hasSeenTutorial = false,
            tutorialHistory = history,
        )
        compose.setContent {
            if (showContent.value) GoodsPocketTheme { GoodsPocketApp(fixture.session) }
        }
    }

    private fun waitForFirstStep() {
        compose.waitUntil(5_000) {
            fixture.session.tutorial.state.value.step == TutorialStep.OpenQuickAdd &&
                compose.onAllNodesWithTag("tutorial_card").fetchSemanticsNodes().isNotEmpty()
        }
    }

    private fun waitUntilClosed() {
        compose.waitUntil(5_000) {
            !fixture.session.tutorial.state.value.isActive &&
                compose.onAllNodesWithTag("tutorial_card").fetchSemanticsNodes().isEmpty()
        }
        compose.waitForIdle()
        compose.onNodeWithContentDescription("GoodsPocket").assertIsDisplayed()
    }

    private fun assertNoCollectionOrEventRecords() = runBlocking {
        assertEquals(emptyList(), fixture.entries.getAllEntries())
        assertEquals(emptyList(), fixture.events.getEvents())
    }
}

private class RecoverableTutorialRepository(
    private var failedReads: Int = 0,
    private var failedWrites: Int = 0,
) : TutorialRepository {
    var readAttempts = 0
        private set
    var saveAttempts = 0
        private set
    var hasStoredHistory = false
        private set

    override suspend fun hasSeenIntro(): Boolean {
        readAttempts++
        if (failedReads > 0) {
            failedReads--
            throw RepositoryFailure(
                RepositoryOperation.READ,
                IllegalStateException("QA read failure"),
            )
        }
        return hasStoredHistory
    }

    override suspend fun markIntroSeen() {
        saveAttempts++
        if (failedWrites > 0) {
            failedWrites--
            throw RepositoryFailure(
                RepositoryOperation.WRITE,
                IllegalStateException("QA write failure"),
            )
        }
        hasStoredHistory = true
    }
}
