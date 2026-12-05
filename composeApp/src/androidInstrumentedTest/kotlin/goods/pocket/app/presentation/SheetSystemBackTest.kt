package goods.pocket.app.presentation

import android.accessibilityservice.AccessibilityService
import androidx.activity.ComponentActivity
import androidx.compose.material3.Text
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.platform.app.InstrumentationRegistry
import goods.pocket.app.presentation.component.QuickAddSheet
import goods.pocket.app.presentation.designsystem.GoodsPocketTheme
import goods.pocket.app.presentation.i18n.ProvideLocalizedResources
import goods.pocket.app.presentation.state.QuickAddTarget
import kotlin.test.assertEquals
import org.junit.Rule
import org.junit.Test

class SheetSystemBackTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun repeatedSystemBackAfterTextEntryKeepsDraftUntilExplicitClose() {
        val visible = mutableStateOf(true)
        var dismissals = 0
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
                            onSubmitCollectionEntry = {},
                            onSubmitEvent = {},
                        )
                    }
                }
            }
        }
        compose.onNodeWithContentDescription("굿즈명").performClick().performTextInput("Back draft")
        repeat(3) {
            InstrumentationRegistry.getInstrumentation().uiAutomation
                .performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK)
            compose.waitForIdle()
            compose.onNodeWithTag("sheet_header").assertIsDisplayed()
            compose.onNodeWithText("Back draft").assertIsDisplayed()
            compose.runOnIdle { assertEquals(0, dismissals) }
        }
        compose.onNodeWithContentDescription("닫기").performClick()
        compose.onNodeWithTag("sheet_header").assertDoesNotExist()
        compose.runOnIdle { assertEquals(1, dismissals) }
    }
}
