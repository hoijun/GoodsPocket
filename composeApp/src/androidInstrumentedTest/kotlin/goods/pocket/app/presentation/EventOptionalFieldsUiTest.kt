package goods.pocket.app.presentation

import androidx.activity.ComponentActivity
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
import goods.pocket.app.domain.collection.CollectionEntry
import goods.pocket.app.domain.collection.CollectionEntryStatus
import goods.pocket.app.domain.event.Event
import goods.pocket.app.domain.event.EventType
import goods.pocket.app.presentation.collection.CollectionUiState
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

    private val loaded = CollectionUiState(
        entries = listOf(entry),
        isLoading = false,
        hasLoaded = true,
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
                        collection = loaded,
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
                        collection = loaded,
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
    fun editorKeepsTheExistingLinkAndEditsThroughCollectionRetry() {
        val event = Event(
            "event",
            "팝업 방문",
            EventType.OFFLINE_EVENT,
            "2026-12-10",
            relatedEntryId = entry.id,
            createdAt = "created",
            updatedAt = "updated",
        )

        val collection = mutableStateOf(CollectionUiState(isLoading = false, hasLoadFailure = true))
        var submitted: EventDraft? = null
        compose.setContent {
            ProvideLocalizedResources("ko", "KRW", "yyyy-MM-dd") {
                GoodsPocketTheme {
                    EventEditorSheet(
                        event = event,
                        collection = collection.value,
                        onRetryCollection = { collection.value = CollectionUiState() },
                        onDismiss = {},
                        onSave = { submitted = it },
                    )
                }
            }
        }
        compose.onNodeWithContentDescription("메모").performScrollTo().performTextReplacement("입장권")
        compose.onNodeWithText("연결된 굿즈를 불러올 수 없어요").assertDoesNotExist()
        compose.scrollAboveFooter(compose.onNodeWithText("다시 불러오기")).performClick()
        compose.onNodeWithText("컬렉션을 불러오고 있어요").assertExists()
        compose.runOnIdle {
            assertNull(submitted)
            collection.value = loaded
        }
        compose.onNodeWithText("연결할 피규어 · 보유 중").assertExists()
        compose.onNodeWithText("변경사항 저장").performClick()
        compose.runOnIdle {
            assertEquals("입장권", submitted?.memo)
            assertEquals(entry.id, submitted?.relatedEntryId)
        }
    }

    @Test
    fun failedCollectionReadAllowsExplicitUnlinkAndReloadDoesNotUndoIt() {
        compose.withTouchMode(true) {
            verifyUnlinkAfterReadFailure { performClick() }
        }
    }

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun unlinkWithEnterKeepsFocusOffTheTitle() = compose.withTouchMode(false) {
        verifyUnlinkAfterReadFailure {
            requestFocus().assertIsFocused().performKeyInput { pressKey(Key.Enter) }
        }
    }

    private fun verifyUnlinkAfterReadFailure(activate: SemanticsNodeInteraction.() -> Unit) {
        val event = Event(
            "event",
            "팝업 방문",
            EventType.OFFLINE_EVENT,
            "2026-12-10",
            relatedEntryId = entry.id,
            createdAt = "created",
            updatedAt = "updated",
        )

        val collection = mutableStateOf(CollectionUiState(isLoading = false, hasLoadFailure = true))
        val submitted = mutableListOf<EventDraft>()
        compose.setContent {
            ProvideLocalizedResources("ko", "KRW", "yyyy-MM-dd") {
                GoodsPocketTheme {
                    EventEditorSheet(
                        event = event,
                        collection = collection.value,
                        onRetryCollection = { collection.value = loaded },
                        onDismiss = {},
                        onSave = { submitted += it },
                    )
                }
            }
        }
        val title = compose.onNodeWithContentDescription("제목")
        title.performClick().assertIsFocused()
        val picker = compose.onNodeWithContentDescription("연결된 굿즈")
        compose.scrollAboveFooter(picker).assertIsEnabled().activate()
        title.assertIsNotFocused()
        compose.onNodeWithText("연결 안 함").activate()
        picker.assertIsNotEnabled()
        title.assertIsNotFocused()
        compose.onNodeWithText("연결할 굿즈가 없어요").assertDoesNotExist()
        compose.scrollAboveFooter(compose.onNodeWithText("다시 불러오기")).performClick()
        compose.onNodeWithText("연결 안 함").assertExists()
        compose.runOnIdle { assertEquals(0, submitted.size) }
        compose.onNodeWithText("변경사항 저장").performClick()
        compose.runOnIdle { assertNull(submitted.single().relatedEntryId) }
    }

    @Test
    fun quickAddReloadAndSaveRetryRemainIndependentWhenBothFail() {
        val collection = mutableStateOf(CollectionUiState(isLoading = false, hasLoadFailure = true))
        val command = mutableStateOf(CommandState())
        val submitted = mutableListOf<EventDraft>()
        var reads = 0
        compose.setContent {
            ProvideLocalizedResources("en", "USD", "yyyy-MM-dd") {
                GoodsPocketTheme {
                    QuickAddSheet(
                        target = QuickAddTarget.EVENT,
                        collection = collection.value,
                        commandState = command.value,
                        onRetryCollection = {
                            reads++
                            collection.value = loaded
                        },
                        onTargetChange = {},
                        onDismiss = {},
                        onSubmitCollectionEntry = {},
                        onSubmitEvent = {
                            submitted += it
                            command.value = CommandState(hasFailure = true)
                        },
                    )
                }
            }
        }
        compose.onNodeWithContentDescription("Event name").performTextReplacement("Pop-up")
        compose.onNodeWithContentDescription("Target date").performTextReplacement("2026-12-10")
        compose.onNodeWithText("Save").assertIsEnabled().performClick()
        compose.onNodeWithText("Retry").assertIsEnabled()
        compose.scrollAboveFooter(compose.onNodeWithText("Reload")).performClick()
        compose.runOnIdle {
            assertEquals(1, reads)
            assertEquals("Pop-up", submitted.single().title)
        }
        compose.onNodeWithText("Retry").performClick()
        compose.runOnIdle {
            assertEquals(1, reads)
            assertEquals(2, submitted.size)
            assertEquals(submitted.first(), submitted.last())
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
        compose.tapSheetAction(compose.onNodeWithContentDescription("닫기"))
        compose.onNodeWithText("변경사항 저장").assertDoesNotExist()
        compose.runOnIdle { assertNull(submitted) }
    }
}
