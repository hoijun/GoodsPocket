package goods.pocket.app.presentation

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import kotlin.test.assertTrue

/** 본문 끝에서 위로 찾으면 고정 버튼 뒤가 아니라 본문의 위쪽에 항목이 나타난다. */
internal fun ComposeContentTestRule.scrollAboveFooter(
    node: SemanticsNodeInteraction,
): SemanticsNodeInteraction {
    val body = onNodeWithTag("sheet_form_scroll")
    val range = body.fetchSemanticsNode().config[SemanticsProperties.VerticalScrollAxisRange]

    body.performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, range.maxValue()) }
    node.performScrollTo().assertIsDisplayed()

    val fieldNode = node.fetchSemanticsNode()
    val footerNode = onNodeWithTag("sheet_form_footer").fetchSemanticsNode()

    // 키보드 전환 중에도 두 영역의 좌표를 같은 프레임에서 읽는다.
    runOnIdle {
        val field = fieldNode.boundsInRoot
        val footer = footerNode.boundsInRoot

        assertTrue(field.bottom <= footer.top, "field=$field, footer=$footer")
    }
    return node
}
