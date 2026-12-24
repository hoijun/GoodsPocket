package goods.pocket.app.presentation

import androidx.compose.ui.platform.ViewRootForTest
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick

internal fun SemanticsNodeInteraction.assertQuickAddRetryVisible(): SemanticsNodeInteraction {
    assert(hasAnyAncestor(hasTestTag("sheet_form_footer")))
    return assertIsDisplayed().assertHasClickAction()
}

internal fun ComposeContentTestRule.cancelCreationConflict(confirmLabel: String) {
    onNodeWithText("Cancel").performClick()
    // 배경에 남아 있는 폼을 찾는 것만으로는 확인창이 닫혔는지 알 수 없다.
    waitUntil(5_000) { onAllNodes(hasText(confirmLabel)).fetchSemanticsNodes().isEmpty() }
    val save = onNodeWithText("Save")
    val root = save.fetchSemanticsNode().root as ViewRootForTest

    waitUntil(5_000) { runOnUiThread { root.view.hasWindowFocus() } }
    save.assertIsDisplayed().assertIsEnabled()
}
