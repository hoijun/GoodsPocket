package goods.pocket.app.presentation

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import goods.pocket.app.presentation.designsystem.GoodsPocketTheme
import goods.pocket.app.presentation.i18n.ProvideLocalizedResources
import goods.pocket.app.presentation.tutorial.LocalTutorialTargets
import goods.pocket.app.presentation.tutorial.TutorialOverlay
import goods.pocket.app.presentation.tutorial.TutorialStep
import goods.pocket.app.presentation.tutorial.TutorialTarget
import goods.pocket.app.presentation.tutorial.rememberTutorialTargets
import goods.pocket.app.presentation.tutorial.tutorialTarget
import kotlin.test.assertEquals
import org.junit.Rule
import org.junit.Test

class TutorialOverlayTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun physicalTapReachesOriginalTargetButOtherButtonsAreBlocked() {
        var targetClicks = 0
        var otherClicks = 0
        compose.setContent {
            ProvideLocalizedResources("ko", "KRW", "yyyy-MM-dd") {
                GoodsPocketTheme {
                    val targets = rememberTutorialTargets()
                    CompositionLocalProvider(LocalTutorialTargets provides targets) {
                        Box(Modifier.fillMaxSize()) {
                            Button(
                                onClick = { otherClicks++ },
                                modifier = Modifier.align(Alignment.TopStart).testTag("other"),
                            ) { Text("Other") }
                            Button(
                                onClick = { targetClicks++ },
                                modifier = Modifier.align(Alignment.BottomCenter)
                                    .padding(bottom = 20.dp).size(48.dp)
                                    .tutorialTarget(TutorialTarget.QuickAdd).testTag("target"),
                            ) { Text("+") }
                            TutorialOverlay(TutorialStep.OpenQuickAdd, targets, {}, {})
                        }
                    }
                }
            }
        }
        compose.onNodeWithTag("tutorial_card").assertIsDisplayed()
        compose.onNodeWithTag("other").performTouchInput { click(center) }
        compose.onNodeWithTag("target").performTouchInput { click(center) }
        compose.runOnIdle {
            assertEquals(0, otherClicks)
            assertEquals(1, targetClicks)
        }
    }

    @Test
    fun removedTargetDoesNotLeaveAnOldHighlightOrCard() {
        val visible = mutableStateOf(true)
        compose.setContent {
            ProvideLocalizedResources("ko", "KRW", "yyyy-MM-dd") {
                GoodsPocketTheme {
                    val targets = rememberTutorialTargets()
                    CompositionLocalProvider(LocalTutorialTargets provides targets) {
                        Box(Modifier.fillMaxSize()) {
                            if (visible.value) {
                                Button(
                                    onClick = {},
                                    modifier = Modifier.align(Alignment.BottomCenter)
                                        .tutorialTarget(TutorialTarget.QuickAdd),
                                ) { Text("+") }
                            }
                            TutorialOverlay(TutorialStep.OpenQuickAdd, targets, {}, {})
                        }
                    }
                }
            }
        }
        compose.onNodeWithTag("tutorial_card").assertIsDisplayed()
        compose.runOnIdle { visible.value = false }
        compose.onNodeWithTag("tutorial_card").assertDoesNotExist()
    }

    @Test
    fun savingFailureShowsRetryAndContinueWithoutCallingTheTarget() {
        var retries = 0
        var continues = 0
        compose.setContent {
            ProvideLocalizedResources("ko", "KRW", "yyyy-MM-dd") {
                GoodsPocketTheme {
                    Box(Modifier.fillMaxSize()) {
                        TutorialOverlay(
                            step = TutorialStep.Finish,
                            targets = rememberTutorialTargets(),
                            onSkip = {},
                            onFinish = {},
                            hasSaveFailure = true,
                            onRetrySave = { retries++ },
                            onContinue = { continues++ },
                        )
                    }
                }
            }
        }
        compose.onNodeWithTag("tutorial_retry").assertIsDisplayed().performClick()
        compose.onNodeWithTag("tutorial_continue").assertIsDisplayed().performClick()
        compose.runOnIdle {
            assertEquals(1, retries)
            assertEquals(1, continues)
        }
    }
}
