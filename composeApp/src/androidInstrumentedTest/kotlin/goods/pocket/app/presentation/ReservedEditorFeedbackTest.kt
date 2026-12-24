package goods.pocket.app.presentation

import androidx.activity.ComponentActivity
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import goods.pocket.app.domain.collection.CollectionEntry
import goods.pocket.app.domain.collection.CollectionEntryStatus
import goods.pocket.app.domain.collection.RESERVED_COLLECTION_CATEGORY_CODE
import goods.pocket.app.presentation.collection.editor.CollectionEntryEditorSheet
import goods.pocket.app.presentation.common.async.CommandState
import goods.pocket.app.presentation.designsystem.GoodsPocketTheme
import goods.pocket.app.presentation.i18n.ProvideLocalizedResources
import kotlin.test.assertEquals
import org.junit.Rule
import org.junit.Test

class ReservedEditorFeedbackTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun editingMemoKeepsCategoryCodeAndShowsRetryWithoutScrolling() {
        val entry = CollectionEntry(
            id = "reserved-1",
            name = "키링",
            category = RESERVED_COLLECTION_CATEGORY_CODE,
            status = CollectionEntryStatus.RESERVED,
            reservationStore = "예약처",
            releaseDate = "not-a-date",
            createdAt = "2026-11-29",
            updatedAt = "2026-11-29",
        )
        val command = mutableStateOf(CommandState())
        var submittedCategory: String? = null
        var submittedNote: String? = null
        compose.setContent {
            ProvideLocalizedResources("ko", "KRW", "yyyy-MM-dd") {
                GoodsPocketTheme {
                    CollectionEntryEditorSheet(
                        entry = entry,
                        commandState = command.value,
                        onDismiss = {},
                        onSave = { draft ->
                            submittedCategory = draft.category
                            submittedNote = draft.note
                            command.value = CommandState(hasFailure = true)
                        },
                    )
                }
            }
        }

        val category = compose.onNodeWithContentDescription("카테고리")
        category.assertTextEquals("예약 굿즈")
        val save = compose.onNodeWithText("변경사항 저장")
        save.assertIsNotEnabled()
        val date = compose.onNodeWithContentDescription("발매 예정일").performScrollTo()
        date.performTextReplacement("2027-02-29")
        save.assertIsNotEnabled()
        date.performTextReplacement("2028-02-29")
        save.assertIsEnabled()
        compose.onNodeWithContentDescription("메모").performScrollTo().performTextReplacement("배송 확인")
        save.performClick()
        save.assertDoesNotExist()
        compose.onNodeWithText("다시 시도").assertIsDisplayed()
        compose.runOnIdle {
            assertEquals(RESERVED_COLLECTION_CATEGORY_CODE, submittedCategory)
            assertEquals("배송 확인", submittedNote)
        }

        category.performScrollTo().performTextReplacement("")
        compose.onNodeWithText("다시 시도").assertIsNotEnabled()
        category.performScrollTo().performTextReplacement("아크릴")
        compose.onNodeWithText("다시 시도").assertIsEnabled().performClick()
        compose.runOnIdle { assertEquals("아크릴", submittedCategory) }

        compose.runOnIdle { command.value = CommandState(isRunning = true) }
        category.assertIsNotEnabled()
        compose.onNodeWithContentDescription("메모").assertIsNotEnabled()
        val tabRole = SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab)
        compose.onNode(hasText("예약") and tabRole).assertIsNotEnabled()
    }
}
