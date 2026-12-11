package goods.pocket.app.presentation

import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import goods.pocket.app.presentation.common.async.CommandState
import goods.pocket.app.presentation.component.DeleteConfirmationDialog
import goods.pocket.app.presentation.designsystem.GoodsPocketTheme
import goods.pocket.app.presentation.i18n.ProvideLocalizedResources
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import org.junit.Rule
import org.junit.Test

class DeleteConfirmationDialogTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun enlargedPreorderActionDisplaysItsEntireLabel() {
        val label = "Cancel preorder"
        compose.setContent {
            val density = LocalDensity.current.density
            GoodsPocketTheme {
                CompositionLocalProvider(LocalDensity provides Density(density, 2f)) {
                    DeleteConfirmationDialog(
                        title = "Cancel preorder?",
                        body = "The preorder will be hidden from your collection.",
                        confirmLabel = label,
                        onDismiss = {},
                        onConfirm = {},
                    )
                }
            }
        }
        val layouts = mutableListOf<TextLayoutResult>()
        compose.onNodeWithText(label, useUnmergedTree = true)
            .assertIsDisplayed()
            .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
        assertFalse(layouts.single().hasVisualOverflow)
    }

    @Test
    fun runningDeleteDisablesBothActionsAndFailureOffersRetry() {
        val state = mutableStateOf(CommandState())
        var retries = 0
        compose.setContent {
            GoodsPocketTheme {
                ProvideLocalizedResources("ko", "KRW", "yyyy-MM-dd") {
                    DeleteConfirmationDialog(
                        title = "이벤트를 삭제할까요?",
                        body = "이 작업은 이벤트를 영구적으로 삭제합니다.",
                        confirmLabel = "삭제",
                        commandState = state.value,
                        onRetry = { retries++ },
                        onConfirm = { state.value = CommandState(isRunning = true) },
                        onDismiss = {},
                    )
                }
            }
        }
        val confirm = compose.onNodeWithText("삭제")
        confirm.performClick()
        confirm.assertIsNotEnabled()
        compose.onNodeWithText("취소").assertIsNotEnabled()
        compose.runOnIdle { state.value = CommandState(hasFailure = true) }
        compose.onNodeWithText("다시 시도").assertIsDisplayed().performClick()
        compose.runOnIdle { assertEquals(1, retries) }
    }
}
