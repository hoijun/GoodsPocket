package goods.pocket.app.presentation

import androidx.activity.ComponentActivity
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import goods.pocket.app.domain.event.Event
import goods.pocket.app.domain.event.EventType
import goods.pocket.app.presentation.common.async.CommandState
import goods.pocket.app.presentation.designsystem.GoodsPocketTheme
import goods.pocket.app.presentation.events.editor.EventDraft
import goods.pocket.app.presentation.events.editor.EventEditorSheet
import goods.pocket.app.presentation.i18n.ProvideLocalizedResources
import kotlin.test.assertEquals
import org.junit.Rule
import org.junit.Test

class EventEditorDraftRetryTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun retrySubmitsTheCurrentValidDraftAndSavingLocksInputs() {
        val event = Event(
            id = "event-1",
            title = "첫 초안",
            eventType = EventType.RELEASE,
            targetDate = "2026-09-21",
            createdAt = "2026-04-05T09:00:00Z",
            updatedAt = "2026-04-05T09:00:00Z",
        )
        val command = mutableStateOf(CommandState())
        val submissions = mutableListOf<EventDraft>()
        compose.setContent {
            ProvideLocalizedResources("ko", "KRW", "yyyy-MM-dd") {
                GoodsPocketTheme {
                    EventEditorSheet(
                        event = event,
                        commandState = command.value,
                        onDismiss = {},
                        onSave = { draft ->
                            submissions.add(draft)
                            command.value = CommandState(hasFailure = true)
                        },
                    )
                }
            }
        }
        val title = compose.onNodeWithContentDescription("제목")
        val date = compose.onNodeWithContentDescription("예정일")
        compose.onNodeWithText("변경사항 저장").performClick()
        compose.onNodeWithText("변경사항 저장").assertDoesNotExist()
        title.performScrollTo().performTextReplacement("수정한 초안")
        date.performScrollTo().performTextReplacement("2027-02-29")
        val retry = compose.onNodeWithText("다시 시도")
        retry.assertIsNotEnabled().performClick()
        compose.runOnIdle { assertEquals(1, submissions.size) }
        date.performTextReplacement("2028-02-29")
        retry.assertIsEnabled().performClick()
        compose.runOnIdle {
            assertEquals(2, submissions.size)
            assertEquals(EventDraft("수정한 초안", "2028-02-29", EventType.RELEASE), submissions.last())
            command.value = CommandState(isRunning = true)
        }
        title.assertIsNotEnabled()
        date.assertIsNotEnabled()
        val tabRole = SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab)
        compose.onNode(hasText("배송") and tabRole).assertIsNotEnabled()
    }
}
