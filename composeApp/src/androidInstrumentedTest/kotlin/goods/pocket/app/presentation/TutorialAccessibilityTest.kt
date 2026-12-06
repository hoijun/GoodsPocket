package goods.pocket.app.presentation

import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.Density
import androidx.test.platform.app.InstrumentationRegistry
import goods.pocket.app.presentation.designsystem.GoodsPocketTheme
import goods.pocket.app.presentation.navigation.AppDestination
import goods.pocket.app.presentation.qa.AppFlowQaFixture
import goods.pocket.app.presentation.tutorial.TutorialStep
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test

class TutorialAccessibilityTest {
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
    fun homeExposesOnlyTheHighlightedActionAndSkipAndBlocksOutsideTouches() {
        showApp()

        compose.onNodeWithContentDescription("Quick Add").assertIsDisplayed()
        compose.onNodeWithTag("tutorial_skip").assertIsDisplayed()
        compose.onAllNodes(hasClickAction()).assertCountEquals(2)
        compose.onNodeWithContentDescription("GoodsPocket").assertDoesNotExist()
        compose.onNodeWithText("Collection").assertDoesNotExist()
        compose.onNodeWithText("Events").assertDoesNotExist()
        compose.onNodeWithText("My").assertDoesNotExist()

        // The underlying tabs and header are deliberately absent from accessibility,
        // so send physical taps to their screen regions instead of semantics actions.
        compose.onRoot().performTouchInput {
            click(Offset(width * 0.12f, height - 32f))
            click(Offset(width * 0.86f, height - 32f))
            click(Offset(width * 0.9f, height * 0.1f))
        }

        compose.runOnIdle {
            assertEquals(AppDestination.Home, fixture.session.shell.state.value.destination)
            assertFalse(fixture.session.shell.state.value.isQuickAddOpen)
            assertEquals(TutorialStep.OpenQuickAdd, fixture.session.tutorial.state.value.step)
        }
    }

    @Test
    fun quickAddHidesNonTargetFormActionsAndMovesFocusToCloseAfterReserved() {
        showApp()
        compose.onNodeWithContentDescription("Quick Add").performTouchInput { click(center) }
        waitForStep(TutorialStep.ChooseReserved)

        compose.onNodeWithText("Reserved").assertIsDisplayed()
        compose.onNodeWithTag("tutorial_skip").assertIsDisplayed()
        compose.onAllNodes(hasClickAction()).assertCountEquals(2)
        compose.onNodeWithText("Item name").assertDoesNotExist()
        compose.onNodeWithText("Owned").assertDoesNotExist()
        compose.onNodeWithText("Collection").assertDoesNotExist()
        compose.onNodeWithText("Events").assertDoesNotExist()
        compose.onNodeWithContentDescription("Close").assertDoesNotExist()

        compose.onNodeWithText("Reserved").performTouchInput { click(center) }
        waitForStep(TutorialStep.CloseQuickAdd)

        compose.onNodeWithContentDescription("Close").assertIsDisplayed()
        compose.onNodeWithText("Reserved").assertDoesNotExist()
        compose.onAllNodes(hasClickAction()).assertCountEquals(2)
        compose.onNodeWithContentDescription("Close").performTouchInput { click(center) }
        waitForStep(TutorialStep.OpenCollection)
        compose.runOnIdle { assertFalse(fixture.session.shell.state.value.isQuickAddOpen) }
    }

    @Test
    fun largeTextKeepsTheActualQuickAddReservedAndCloseTargetsReachable() {
        showApp(fontScale = 1.5f)

        compose.onNodeWithContentDescription("Quick Add")
            .assertIsDisplayed().performTouchInput { click(center) }
        waitForStep(TutorialStep.ChooseReserved)
        compose.onNodeWithText("Reserved")
            .assertIsDisplayed().performTouchInput { click(center) }
        waitForStep(TutorialStep.CloseQuickAdd)
        compose.onNodeWithContentDescription("Close")
            .assertIsDisplayed().performTouchInput { click(center) }
        waitForStep(TutorialStep.OpenCollection)

        compose.onNodeWithText("Collection").assertIsDisplayed()
        compose.onNodeWithTag("tutorial_skip").assertIsDisplayed()
        compose.runOnIdle { assertFalse(fixture.session.shell.state.value.isQuickAddOpen) }
    }

    private fun showApp(fontScale: Float = 1f) {
        compose.setContent {
            val density = LocalDensity.current.density
            CompositionLocalProvider(LocalDensity provides Density(density, fontScale)) {
                GoodsPocketTheme { GoodsPocketApp(fixture.session) }
            }
        }
        waitForStep(TutorialStep.OpenQuickAdd)
    }

    private fun waitForStep(step: TutorialStep) {
        compose.waitUntil(5_000) {
            fixture.session.tutorial.state.value.step == step &&
                compose.onAllNodesWithTag("tutorial_card").fetchSemanticsNodes().isNotEmpty()
        }
        compose.waitForIdle()
    }
}
