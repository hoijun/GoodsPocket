package goods.pocket.app.presentation.component

import goods.pocket.app.presentation.navigation.ActiveDetail
import goods.pocket.app.presentation.navigation.ShellUiState
import goodspocket.composeapp.generated.resources.Res
import goodspocket.composeapp.generated.resources.feedback_saved
import kotlin.test.Test
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertSame

class OverlayCompletionStateTest {
    @Test
    fun latestNoticeSurvivesAnOldDismissalButNotLeavingAndReopeningTheDetail() {
        val completion = OverlayCompletionState()
        val detail = ActiveDetail.EventDetail("event")
        val opened = ShellUiState(detail = detail)
        completion.show(detail, Res.string.feedback_saved)
        val first = assertNotNull(completion.notice)
        completion.show(detail, Res.string.feedback_saved)
        val latest = assertNotNull(completion.notice)

        completion.dismiss(first)
        completion.clearUnless(opened)
        assertSame(latest, completion.notice)

        completion.clearUnless(ShellUiState(isQuickAddOpen = true))
        completion.clearUnless(opened)
        assertNull(completion.notice)
    }
}
