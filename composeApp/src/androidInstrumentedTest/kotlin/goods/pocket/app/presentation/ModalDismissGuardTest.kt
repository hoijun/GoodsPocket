package goods.pocket.app.presentation

import android.accessibilityservice.AccessibilityService
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.compose.material3.Text
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.test.platform.app.InstrumentationRegistry
import goods.pocket.app.domain.collection.CollectionEntry
import goods.pocket.app.domain.collection.CollectionEntryStatus
import goods.pocket.app.domain.event.Event
import goods.pocket.app.domain.event.EventType
import goods.pocket.app.presentation.collection.detail.CollectionEntryDetailSheet
import goods.pocket.app.presentation.collection.editor.CollectionEntryEditorSheet
import goods.pocket.app.presentation.common.async.CommandState
import goods.pocket.app.presentation.designsystem.GoodsPocketTheme
import goods.pocket.app.presentation.events.editor.EventEditorSheet
import goods.pocket.app.presentation.i18n.ProvideLocalizedResources
import goods.pocket.app.presentation.navigation.QuickAddTarget
import goods.pocket.app.presentation.quickadd.QuickAddSheet
import kotlin.test.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.Parameterized

@RunWith(Parameterized::class)
class ModalDismissGuardTest(private val kind: String) {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()
    private val command = mutableStateOf(CommandState())
    private val visible = mutableStateOf(true)
    private var submissions = 0
    private var dismissals = 0

    @Test
    fun outsideTouchDuringSaveKeepsFailureAndRetryVisible() {
        showSheet()
        startSave()
        touchOutside()
        failSave()

        compose.onNodeWithText("다시 시도").assertIsDisplayed().performClick()
        compose.runOnIdle { assertEquals(2, submissions) }
        failSave()
        compose.onNodeWithContentDescription("닫기").performClick()
        compose.onNodeWithText("Background screen").assertIsDisplayed()
        compose.runOnIdle { assertEquals(1, dismissals) }
    }

    @Test
    fun dragAndBackDuringSaveKeepSheetVisibleAndFailureCanBeDismissed() {
        showSheet()
        startSave()
        val header = compose.onNodeWithTag("sheet_header")
        header.performTouchInput {
            swipe(Offset(24f, center.y), Offset(24f, center.y + 260f), 500)
        }
        compose.waitForIdle()
        header.assertIsDisplayed()
        compose.onNodeWithTag("sheet_dismiss_handle").performTouchInput {
            swipe(center, Offset(center.x, center.y + 260f), 400)
        }
        header.assertIsDisplayed()
        compose.onNodeWithContentDescription("닫기").assertIsNotEnabled()
        InstrumentationRegistry.getInstrumentation().sendKeyDownUpSync(KeyEvent.KEYCODE_BACK)
        compose.waitForIdle()
        header.assertIsDisplayed()
        InstrumentationRegistry.getInstrumentation().sendKeyDownUpSync(KeyEvent.KEYCODE_BACK)
        compose.waitForIdle()
        header.assertIsDisplayed()
        failSave()

        touchOutside()
        compose.onNodeWithText(header()).assertIsDisplayed()
        compose.onNodeWithContentDescription("닫기").performClick()
        compose.onNodeWithText("Background screen").assertIsDisplayed()
        compose.runOnIdle { assertEquals(1, dismissals) }
    }

    @Test
    fun outsideTouchAndScrollableBodyDragKeepAnIdleSheetOpen() {
        showSheet()
        touchOutside()
        compose.onNodeWithText(header()).assertIsDisplayed()
        val top = compose.onNodeWithTag("handle_only_sheet").fetchSemanticsNode().boundsInRoot.top
        compose.onNode(hasScrollAction()).performTouchInput {
            swipe(Offset(center.x, 20f), Offset(center.x, height - 20f), 400)
        }
        compose.waitForIdle()
        compose.onNodeWithText(header()).assertIsDisplayed()
        compose.runOnIdle { assertEquals(0, dismissals) }
        assertEquals(
            top,
            compose.onNodeWithTag("handle_only_sheet").fetchSemanticsNode().boundsInRoot.top,
        )
        compose.onNodeWithContentDescription("닫기").performClick()
        compose.onNodeWithText("Background screen").assertIsDisplayed()
        compose.runOnIdle { assertEquals(1, dismissals) }
    }

    @Test
    fun draggingHeaderAwayFromHandleDismissesAnIdleSheet() {
        showSheet()
        compose.onNodeWithTag("sheet_header").performTouchInput {
            swipe(Offset(24f, center.y), Offset(24f, center.y + 260f), 400)
        }
        compose.waitForIdle()
        compose.onNodeWithText("Background screen").assertIsDisplayed()
        compose.runOnIdle { assertEquals(1, dismissals) }
    }

    @Test
    fun draggingHandleDismissesAnIdleSheet() {
        showSheet()
        compose.onNodeWithTag("sheet_dismiss_handle").performTouchInput {
            swipe(center, Offset(center.x, center.y + 260f), 400)
        }
        compose.waitForIdle()
        compose.onNodeWithText("Background screen").assertIsDisplayed()
        compose.runOnIdle { assertEquals(1, dismissals) }
    }

    @Test
    fun systemBackNavigationDismissesTheSheetAndReturnsToBackground() {
        showSheet()
        val automation = InstrumentationRegistry.getInstrumentation().uiAutomation
        automation.performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK)
        compose.waitForIdle()
        // Quick-add fixtures focus an input; Android first dismisses the keyboard.
        if (compose.onAllNodesWithTag("sheet_header").fetchSemanticsNodes().isNotEmpty()) {
            automation.performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK)
        }
        compose.waitUntil(5_000) {
            compose.onAllNodesWithTag("sheet_header").fetchSemanticsNodes().isEmpty()
        }
        compose.onNodeWithText("Background screen").assertIsDisplayed()
        compose.runOnIdle { assertEquals(1, dismissals) }
    }

    private fun showSheet() {
        val entry = CollectionEntry(
            id = "entry-test",
            name = "Test goods",
            category = "goods",
            status = if (kind == "owned") {
                CollectionEntryStatus.OWNED
            } else {
                CollectionEntryStatus.RESERVED
            },
            releaseDate = "2028-02-29",
            reservationStore = "Test store",
            note = "Keep this note",
            createdAt = "2026-11-29T00:00:00Z",
            updatedAt = "2026-11-29T00:00:00Z",
        )
        val event = Event(
            "event-test",
            "Test event",
            EventType.RELEASE,
            "2028-02-29",
            createdAt = "2026-11-29T00:00:00Z",
            updatedAt = "2026-11-29T00:00:00Z",
        )
        val dismiss = {
            if (!command.value.isRunning) {
                visible.value = false
                dismissals++
            }
        }
        val save = {
            submissions++
            command.value = CommandState(isRunning = true)
        }
        compose.setContent {
            ProvideLocalizedResources("ko", "KRW", "yyyy-MM-dd") {
                GoodsPocketTheme {
                    Text("Background screen")
                    if (visible.value) {
                        when (kind) {
                            "event" -> EventEditorSheet(
                                event,
                                command.value,
                                onDismiss = dismiss,
                                onSave = { save() },
                            )
                            "owned", "reserved" -> CollectionEntryEditorSheet(
                                entry,
                                command.value,
                                onDismiss = dismiss,
                                onSave = { save() },
                            )
                            "quick-collection", "quick-event" -> QuickAddSheet(
                                target = if (kind == "quick-event") {
                                    QuickAddTarget.EVENT
                                } else {
                                    QuickAddTarget.COLLECTION_ENTRY
                                },
                                commandState = command.value,
                                onTargetChange = {},
                                onDismiss = dismiss,
                                onSubmitCollectionEntry = { save() },
                                onSubmitEvent = { save() },
                            )
                            "receipt" -> CollectionEntryDetailSheet(
                                entry,
                                commandState = command.value,
                                onRetry = save,
                                onDismiss = dismiss,
                                onEdit = {},
                                onDelete = {},
                                onMarkReceived = save,
                            )
                            else -> error("Unexpected test sheet: $kind")
                        }
                    }
                }
            }
        }
        if (kind == "quick-collection") {
            compose.onNodeWithContentDescription("굿즈명").performTextInput("Test goods")
            compose.onNodeWithContentDescription("카테고리").performTextInput("goods")
        } else if (kind == "quick-event") {
            compose.onNodeWithContentDescription("이벤트 이름").performTextInput("Test event")
            compose.onNodeWithContentDescription("목표 날짜").performTextInput("2028-02-29")
        }
    }

    private fun startSave() {
        val label = when (kind) {
            "quick-collection", "quick-event" -> "저장"
            "receipt" -> "수령 완료 처리"
            else -> "변경사항 저장"
        }
        compose.onNodeWithText(label).performClick()
        compose.runOnIdle { assertEquals(1, submissions) }
    }

    private fun touchOutside() {
        val header = compose.onNodeWithText(header())
        val bounds = header.fetchSemanticsNode().boundsInRoot
        header.performTouchInput { click(Offset(center.x, 100f - bounds.top)) }
        compose.waitForIdle()
    }

    private fun failSave() {
        compose.runOnIdle {
            assertEquals(0, dismissals)
            command.value = CommandState(hasFailure = true)
        }
        if (kind != "receipt") {
            val label = if (kind.startsWith("quick-")) "저장" else "변경사항 저장"
            compose.onNodeWithText(label).assertDoesNotExist()
            compose.onNodeWithText("작업을 완료하지 못했어요. 다시 시도해 주세요.").assertIsDisplayed()
        }
        compose.onNodeWithText("다시 시도").assertIsDisplayed()
    }

    private fun header(): String = when (kind) {
        "event" -> "이벤트 편집"
        "owned", "reserved" -> "컬렉션 편집"
        "quick-collection", "quick-event" -> "빠른 추가"
        "receipt" -> "굿즈 상세"
        else -> error("Unexpected test sheet: $kind")
    }

    companion object {
        @JvmStatic
        @Parameterized.Parameters(name = "{0}")
        fun sheets(): List<Array<String>> = listOf(
            arrayOf("event"),
            arrayOf("owned"),
            arrayOf("reserved"),
            arrayOf("quick-collection"),
            arrayOf("quick-event"),
            arrayOf("receipt"),
        )
    }
}
