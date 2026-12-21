package goods.pocket.app.presentation

import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.performScrollTo

internal fun SemanticsNodeInteraction.revealQuickAddRetry(): SemanticsNodeInteraction {
    val inFooter = hasAnyAncestor(hasTestTag("sheet_form_footer"))
    if (!inFooter.matches(fetchSemanticsNode())) performScrollTo()
    return assertIsDisplayed().assertHasClickAction()
}
