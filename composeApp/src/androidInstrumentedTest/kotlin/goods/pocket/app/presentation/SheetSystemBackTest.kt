package goods.pocket.app.presentation

import android.accessibilityservice.AccessibilityService
import androidx.activity.ComponentActivity
import androidx.compose.material3.Text
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.platform.app.InstrumentationRegistry
import goods.pocket.app.presentation.designsystem.GoodsPocketTheme
import goods.pocket.app.presentation.i18n.ProvideLocalizedResources
import goods.pocket.app.presentation.navigation.QuickAddTarget
import goods.pocket.app.presentation.quickadd.QuickAddSheet
import kotlin.test.assertEquals
import org.junit.Rule
import org.junit.Test

class SheetSystemBackTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun systemBackAfterTextEntryDismissesWithoutSubmittingDraft() {
        val visible = mutableStateOf(true)
        var dismissals = 0
        var submissions = 0
        compose.setContent {
            ProvideLocalizedResources("ko", "KRW", "yyyy-MM-dd") {
                GoodsPocketTheme {
                    Text("Background screen")
                    if (visible.value) {
                        QuickAddSheet(
                            target = QuickAddTarget.COLLECTION_ENTRY,
                            onTargetChange = {},
                            onDismiss = {
                                dismissals++
                                visible.value = false
                            },
                            onSubmitCollectionEntry = { submissions++ },
                            onSubmitEvent = {},
                        )
                    }
                }
            }
        }
        compose.onNodeWithContentDescription("굿즈명").performClick().performTextInput("Back draft")
        val automation = InstrumentationRegistry.getInstrumentation().uiAutomation
        automation.performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK)
        compose.waitForIdle()
        // Android can consume the first Back to hide the input method.
        if (compose.onAllNodesWithTag("sheet_header").fetchSemanticsNodes().isNotEmpty()) {
            automation.performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK)
        }
        compose.waitUntil(5_000) {
            compose.onAllNodesWithTag("sheet_header").fetchSemanticsNodes().isEmpty()
        }
        compose.onNodeWithText("Background screen").assertIsDisplayed()
        compose.runOnIdle {
            assertEquals(1, dismissals)
            assertEquals(0, submissions)
        }
    }
}
