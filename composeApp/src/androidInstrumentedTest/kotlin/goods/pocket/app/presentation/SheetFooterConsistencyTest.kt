package goods.pocket.app.presentation

import androidx.activity.ComponentActivity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import goods.pocket.app.domain.collection.CollectionEntry
import goods.pocket.app.domain.collection.CollectionEntryStatus
import goods.pocket.app.domain.event.Event
import goods.pocket.app.domain.event.EventType
import goods.pocket.app.presentation.collection.detail.CollectionEntryDetailSheet
import goods.pocket.app.presentation.designsystem.GoodsPocketTheme
import goods.pocket.app.presentation.events.detail.EventDetailSheet
import goods.pocket.app.presentation.i18n.ProvideLocalizedResources
import goods.pocket.app.presentation.navigation.QuickAddTarget
import goods.pocket.app.presentation.quickadd.QuickAddSheet
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.Parameterized

@RunWith(Parameterized::class)
class SheetFooterConsistencyTest(private val screen: String) {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun actionHasNoUpperBlankStripAndBodyScrollsBehindIt() {
        compose.setContent {
            ProvideLocalizedResources("ko", "KRW", "yyyy-MM-dd") {
                GoodsPocketTheme {
                    when (screen) {
                        "create-owned", "create-reserved", "create-event" -> QuickAddSheet(
                            target = if (screen ==
                                "create-event"
                            ) {
                                QuickAddTarget.EVENT
                            } else {
                                QuickAddTarget.COLLECTION_ENTRY
                            },
                            onTargetChange = {
                            },
                            onDismiss = {},
                            onSubmitCollectionEntry = {},
                            onSubmitEvent = {},
                        )
                        "detail-event" -> EventDetailSheet(
                            event = Event(
                                id = "event",
                                title = "QA event",
                                eventType = EventType.RELEASE,
                                targetDate = "2027-01-01",
                                memo = "Last detail memo",
                                createdAt = "2026-01-01T00:00:00Z",
                                updatedAt = "2026-01-01T00:00:00Z",
                            ),
                            onDismiss = {},
                            onEdit = {},
                            onDelete = {},
                        )
                        else -> CollectionEntryDetailSheet(
                            entry = CollectionEntry(
                                id = "entry",
                                name = "QA goods",
                                category = "goods",
                                status = when (screen) {
                                    "detail-reserved" -> CollectionEntryStatus.RESERVED
                                    "detail-cleanup" -> CollectionEntryStatus.PLANNED_CLEANUP
                                    else -> CollectionEntryStatus.OWNED
                                },
                                note = "Last detail memo",
                                relatedLink = "https://example.com/footer",
                                createdAt = "2026-01-01T00:00:00Z",
                                updatedAt = "2026-01-01T00:00:00Z",
                            ),
                            onDismiss = {},
                            onEdit = {},
                            onDelete = {},
                            onMarkReceived = {},
                        )
                    }
                }
            }
        }
        if (screen == "create-reserved") compose.onNodeWithText("예약").performClick()
        val label = when {
            screen.startsWith("create") -> "저장"
            screen == "detail-reserved" -> "수령 완료 처리"
            else -> "수정"
        }
        val action = compose.onNodeWithText(label).fetchSemanticsNode().boundsInWindow
        val body = compose.onNode(hasScrollAction())
        assertTrue(
            body.fetchSemanticsNode().boundsInWindow.bottom >= action.bottom - 1f,
            "Body must scroll through the action area",
        )
        val footer = compose.onNodeWithTag("sheet_form_footer").fetchSemanticsNode().boundsInWindow
        assertEquals(footer.top, action.top, 1f, "$screen must have no upper action padding")
        body.performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, 100_000f) }
        val lastField = when {
            screen.startsWith("create") -> compose.onNodeWithContentDescription("메모")
            screen == "detail-owned" || screen == "detail-cleanup" -> compose.onNodeWithText(
                "https://example.com/footer",
            )
            else -> compose.onNodeWithText("Last detail memo")
        }
        lastField.assertIsDisplayed()
        assertTrue(
            lastField.fetchSemanticsNode().boundsInWindow.bottom <= action.top,
            "Last field must clear the fixed action",
        )
        if (screen.startsWith("create") || screen == "detail-event") {
            assertTrue(footer.bottom > action.bottom, "Keep existing lower action spacing")
        }
    }

    companion object {
        @JvmStatic
        @Parameterized.Parameters(name = "{0}")
        fun screens(): List<String> = listOf(
            "create-owned",
            "create-reserved",
            "create-event",
            "detail-owned",
            "detail-reserved",
            "detail-cleanup",
            "detail-event",
        )
    }
}
