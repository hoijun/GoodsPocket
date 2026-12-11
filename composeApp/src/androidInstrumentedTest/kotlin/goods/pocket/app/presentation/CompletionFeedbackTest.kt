package goods.pocket.app.presentation

import androidx.activity.ComponentActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import goods.pocket.app.domain.collection.CollectionEntry
import goods.pocket.app.domain.collection.CollectionEntryStatus
import goods.pocket.app.domain.event.Event
import goods.pocket.app.domain.event.EventType
import goods.pocket.app.presentation.collection.detail.CollectionEntryDetailSheet
import goods.pocket.app.presentation.component.CompletionFeedback
import goods.pocket.app.presentation.designsystem.GoodsPocketTheme
import goods.pocket.app.presentation.events.detail.EventDetailSheet
import goods.pocket.app.presentation.i18n.ProvideLocalizedResources
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.Parameterized

@RunWith(Parameterized::class)
class CompletionFeedbackTest(private val isEvent: Boolean) {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun successIsVisibleInsideTheModalWithoutBlockingItsEditAction() {
        var edited = false
        compose.setContent {
            ProvideLocalizedResources("ko", "KRW", "yyyy-MM-dd") {
                GoodsPocketTheme {
                    var showCompletion by remember { mutableStateOf(true) }
                    val feedback: @Composable () -> Unit = {
                        if (showCompletion) {
                            CompletionFeedback("저장했어요", onDismiss = { showCompletion = false })
                        }
                    }
                    if (isEvent) {
                        EventDetailSheet(
                            event = Event(
                                id = "event",
                                title = "QA event",
                                eventType = EventType.RELEASE,
                                targetDate = "2026-12-01",
                                createdAt = "2026-11-01",
                                updatedAt = "2026-11-01",
                            ),
                            onDismiss = {},
                            onEdit = { edited = true },
                            onDelete = {},
                            completionFeedback = feedback,
                        )
                    } else {
                        CollectionEntryDetailSheet(
                            entry = CollectionEntry(
                                id = "entry",
                                name = "QA entry",
                                category = "goods",
                                status = CollectionEntryStatus.OWNED,
                                createdAt = "2026-11-01",
                                updatedAt = "2026-11-01",
                            ),
                            onDismiss = {},
                            onEdit = { edited = true },
                            onDelete = {},
                            completionFeedback = feedback,
                        )
                    }
                }
            }
        }

        compose.onNodeWithText("저장했어요").assertIsDisplayed()
        compose.onNodeWithText("수정").assertIsDisplayed().performClick()
        compose.runOnIdle { assertTrue(edited) }
    }

    companion object {
        @JvmStatic
        @Parameterized.Parameters(name = "event={0}")
        fun cases(): List<Array<Boolean>> = listOf(arrayOf(false), arrayOf(true))
    }
}
