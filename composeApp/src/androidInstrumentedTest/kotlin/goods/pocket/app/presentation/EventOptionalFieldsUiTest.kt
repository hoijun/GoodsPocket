package goods.pocket.app.presentation

import androidx.activity.ComponentActivity
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import goods.pocket.app.domain.collection.CollectionEntry
import goods.pocket.app.domain.collection.CollectionEntryStatus
import goods.pocket.app.domain.event.Event
import goods.pocket.app.domain.event.EventType
import goods.pocket.app.presentation.common.async.CommandState
import goods.pocket.app.presentation.designsystem.GoodsPocketTheme
import goods.pocket.app.presentation.events.editor.EventDraft
import goods.pocket.app.presentation.events.editor.EventEditorSheet
import goods.pocket.app.presentation.i18n.ProvideLocalizedResources
import goods.pocket.app.presentation.navigation.QuickAddTarget
import goods.pocket.app.presentation.quickadd.QuickAddSheet
import kotlin.test.assertEquals
import kotlin.test.assertNull
import org.junit.Rule
import org.junit.Test

class EventOptionalFieldsUiTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val entry = CollectionEntry(
        "goods",
        "연결할 피규어",
        "goods",
        CollectionEntryStatus.OWNED,
        createdAt = "created",
        updatedAt = "updated",
    )

    @Test
    fun quickAddOffersOfflineEventAndRetainsOptionalFieldsThroughRetry() {
        val command = mutableStateOf(CommandState())
        val submissions = mutableListOf<EventDraft>()
        compose.setContent {
            ProvideLocalizedResources("ko", "KRW", "yyyy-MM-dd") {
                GoodsPocketTheme {
                    QuickAddSheet(
                        target = QuickAddTarget.EVENT,
                        commandState = command.value,
                        entries = listOf(entry),
                        onTargetChange = {},
                        onDismiss = {},
                        onSubmitCollectionEntry = {},
                        onSubmitEvent = {
                            submissions += it
                            command.value = CommandState(hasFailure = true)
                        },
                    )
                }
            }
        }
        compose.onNodeWithContentDescription("이벤트 이름").performTextReplacement("팝업 방문")
        compose.onNodeWithContentDescription("목표 날짜").performTextReplacement("2026-12-10")
        compose.onNodeWithContentDescription(
            "장소 / 스토어",
        ).performScrollTo().performTextReplacement("서울")
        compose.onNodeWithContentDescription(
            "메모",
        ).performScrollTo().performTextReplacement("입장권 지참")
        compose.scrollAboveFooter(compose.onNodeWithContentDescription("연결된 굿즈")).performClick()
        compose.onNodeWithText("연결할 피규어 · 보유 중").performClick()
        val tabRole = SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab)
        compose.onNode(hasText("오프라인 행사") and tabRole).performScrollTo().performClick()
        compose.onNodeWithText("저장").performClick()
        compose.onNodeWithText("다시 시도").assertQuickAddRetryVisible().performClick()
        compose.runOnIdle {
            assertEquals(2, submissions.size)
            assertEquals(submissions.first(), submissions.last())
            assertEquals(EventType.OFFLINE_EVENT, submissions.last().eventType)
            assertEquals("서울", submissions.last().locationOrStore)
            assertEquals("입장권 지참", submissions.last().memo)
            assertEquals(entry.id, submissions.last().relatedEntryId)
        }
    }

    @Test
    fun editorCanClearAllOptionalFields() {
        val event = Event(
            "event", "팝업 방문", EventType.OFFLINE_EVENT, "2026-12-10",
            relatedEntryId = entry.id, locationOrStore = "서울", memo = "입장권 지참",
            createdAt = "created", updatedAt = "updated",
        )
        var submitted: EventDraft? = null
        compose.setContent {
            ProvideLocalizedResources("ko", "KRW", "yyyy-MM-dd") {
                GoodsPocketTheme {
                    EventEditorSheet(
                        event = event,
                        entries = listOf(entry),
                        onDismiss = {},
                        onSave = { submitted = it },
                    )
                }
            }
        }
        compose.onNodeWithContentDescription(
            "장소 / 스토어",
        ).performScrollTo().performTextReplacement("")
        compose.onNodeWithContentDescription("메모").performScrollTo().performTextReplacement("")
        compose.scrollAboveFooter(compose.onNodeWithContentDescription("연결된 굿즈")).performClick()
        compose.onNodeWithText("연결 안 함").performClick()
        compose.onNodeWithText("변경사항 저장").performClick()
        compose.runOnIdle {
            assertEquals("", submitted?.locationOrStore)
            assertEquals("", submitted?.memo)
            assertNull(submitted?.relatedEntryId)
        }
    }

    @Test
    fun dismissingAnEditedEventDoesNotSubmitIt() {
        val visible = mutableStateOf(true)
        var submitted: EventDraft? = null
        val event = Event(
            "event",
            "팝업 방문",
            EventType.OFFLINE_EVENT,
            "2026-12-10",
            createdAt = "created",
            updatedAt = "updated",
        )
        compose.setContent {
            ProvideLocalizedResources("ko", "KRW", "yyyy-MM-dd") {
                GoodsPocketTheme {
                    if (visible.value) {
                        EventEditorSheet(
                            event = event,
                            onDismiss = { visible.value = false },
                            onSave = { submitted = it },
                        )
                    }
                }
            }
        }
        compose.onNodeWithContentDescription(
            "메모",
        ).performScrollTo().performTextReplacement("저장하지 않을 메모")
        compose.onNodeWithContentDescription("닫기").performClick()
        compose.onNodeWithText("변경사항 저장").assertDoesNotExist()
        compose.runOnIdle { assertNull(submitted) }
    }
}
