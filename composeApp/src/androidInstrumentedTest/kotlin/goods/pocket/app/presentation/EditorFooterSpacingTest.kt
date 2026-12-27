package goods.pocket.app.presentation

import androidx.activity.ComponentActivity
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import goods.pocket.app.domain.collection.CollectionEntry
import goods.pocket.app.domain.collection.CollectionEntryStatus
import goods.pocket.app.domain.event.Event
import goods.pocket.app.domain.event.EventType
import goods.pocket.app.presentation.collection.editor.CollectionEntryEditorSheet
import goods.pocket.app.presentation.common.async.CommandState
import goods.pocket.app.presentation.designsystem.GoodsPocketTheme
import goods.pocket.app.presentation.events.editor.EventEditorSheet
import goods.pocket.app.presentation.i18n.ProvideLocalizedResources
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.Test

class EditorFooterSpacingTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private val command = mutableStateOf(CommandState())

    @Test
    fun ownedEditorSaveStartsAtFooterTopAndKeepsLowerSpacing() {
        showCollectionEditor(CollectionEntryStatus.OWNED)
        assertFooterSpacing(11.dp)
    }

    @Test
    fun reservedEditorSaveStartsAtFooterTopAndKeepsLowerSpacing() {
        showCollectionEditor(CollectionEntryStatus.RESERVED)
        assertFooterSpacing(11.dp)
    }

    @Test
    fun eventEditorSaveStartsAtFooterTopAndKeepsLowerSpacing() {
        compose.setContentWithoutSystemIme {
            ProvideLocalizedResources("ko", "KRW", "yyyy-MM-dd") {
                GoodsPocketTheme {
                    EventEditorSheet(
                        commandState = command.value,
                        event = Event(
                            id = "event",
                            title = "QA event",
                            eventType = EventType.RELEASE,
                            targetDate = "2027-01-01",
                            createdAt = "2026-01-01T00:00:00Z",
                            updatedAt = "2026-01-01T00:00:00Z",
                        ),
                        onDismiss = {},
                        onSave = {},
                    )
                }
            }
        }
        assertFooterSpacing(21.dp)
    }

    private fun showCollectionEditor(status: CollectionEntryStatus) {
        compose.setContentWithoutSystemIme {
            ProvideLocalizedResources("ko", "KRW", "yyyy-MM-dd") {
                GoodsPocketTheme {
                    CollectionEntryEditorSheet(
                        commandState = command.value,
                        entry = CollectionEntry(
                            id = "entry",
                            name = "QA goods",
                            category = "goods",
                            status = status,
                            createdAt = "2026-01-01T00:00:00Z",
                            updatedAt = "2026-01-01T00:00:00Z",
                        ),
                        onDismiss = {},
                        onSave = {},
                    )
                }
            }
        }
    }

    private fun assertFooterSpacing(bottom: Dp) {
        val footerNode = compose.onNodeWithTag("sheet_form_footer").fetchSemanticsNode()
        val saveNode = compose.onNodeWithText("변경사항 저장").fetchSemanticsNode()
        val (footer, save) = compose.runOnIdle {
            footerNode.boundsInWindow to saveNode.boundsInWindow
        }

        assertEquals(footer.top, save.top, 1f, "No blank strip above the edit save button")
        assertTrue(footer.bottom > save.bottom, "Keep the save button's lower backing and spacing")
        assertEquals(with(compose.density) { bottom.toPx() }, footer.bottom - save.bottom, 1f)
        compose.runOnIdle { command.value = CommandState(hasFailure = true) }
        compose.onNodeWithText("변경사항 저장").assertDoesNotExist()
        val retry = compose.onNodeWithText("다시 시도").fetchSemanticsNode().boundsInWindow
        assertEquals(save, retry)
    }
}
