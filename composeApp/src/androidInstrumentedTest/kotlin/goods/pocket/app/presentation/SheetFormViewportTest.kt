package goods.pocket.app.presentation

import androidx.activity.ComponentActivity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performSemanticsAction
import goods.pocket.app.presentation.designsystem.GoodsPocketTheme
import goods.pocket.app.presentation.i18n.ProvideLocalizedResources
import goods.pocket.app.presentation.navigation.QuickAddTarget
import goods.pocket.app.presentation.quickadd.QuickAddSheet
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.Test

class SheetFormViewportTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun formScrollsBehindSaveAreaAndLastFieldCanClearTheButton() {
        compose.setContent {
            ProvideLocalizedResources("ko", "KRW", "yyyy-MM-dd") {
                GoodsPocketTheme {
                    QuickAddSheet(
                        target = QuickAddTarget.COLLECTION_ENTRY,
                        onTargetChange = {},
                        onDismiss = {},
                        onSubmitCollectionEntry = {},
                        onSubmitEvent = {},
                    )
                }
            }
        }
        val body = compose.onNode(hasScrollAction()).fetchSemanticsNode().boundsInWindow
        val save = compose.onNodeWithText("저장").fetchSemanticsNode().boundsInWindow
        assertTrue(body.bottom > save.bottom, "Scroll viewport must extend through the save area")
        compose.onNode(hasScrollAction()).performSemanticsAction(SemanticsActions.ScrollBy) {
            it(0f, 100_000f)
        }
        val note = compose.onNodeWithContentDescription("메모").assertIsDisplayed()
        assertTrue(
            note.fetchSemanticsNode().boundsInWindow.bottom <= save.top,
            "Last field must scroll above the fixed save button",
        )
        note.performSemanticsAction(SemanticsActions.RequestFocus) { it() }
        compose.waitForIdle()
        val focusedBottom = note.fetchSemanticsNode().boundsInWindow.bottom
        val saveTop = compose.onNodeWithText("저장").fetchSemanticsNode().boundsInWindow.top
        assertTrue(
            focusedBottom <= saveTop,
            "Focused last field must clear the button with IME open",
        )
    }
}
