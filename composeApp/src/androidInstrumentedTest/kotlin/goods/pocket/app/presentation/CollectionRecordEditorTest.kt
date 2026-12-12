package goods.pocket.app.presentation

import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import goods.pocket.app.domain.collection.CollectionEntry
import goods.pocket.app.domain.collection.CollectionEntryStatus
import goods.pocket.app.domain.collection.ReservationDetails
import goods.pocket.app.presentation.collection.detail.CollectionEntryDetailSheet
import goods.pocket.app.presentation.collection.editor.CollectionDraft
import goods.pocket.app.presentation.collection.editor.CollectionEntryEditorSheet
import goods.pocket.app.presentation.component.RelatedLinkAction
import goods.pocket.app.presentation.designsystem.GoodsPocketTheme
import goods.pocket.app.presentation.i18n.ProvideLocalizedResources
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import org.junit.Rule
import org.junit.Test

class CollectionRecordEditorTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun ownedEditorScrollsToNewFieldsAndSubmitsEditedRecord() {
        verifyEditor(CollectionEntryStatus.OWNED, "구매일 (YYYY-MM-DD, 선택)")
    }

    @Test
    fun reservedEditorScrollsToNewFieldsAndSubmitsEditedRecord() {
        verifyEditor(CollectionEntryStatus.RESERVED, "주문일 (YYYY-MM-DD, 선택)")
    }

    private fun verifyEditor(status: CollectionEntryStatus, dateLabel: String) {
        var saved: CollectionDraft? = null
        val original = entry().copy(
            status = status,
            purchaseDate = "2026-04-31",
            reservation = ReservationDetails(orderDate = "2026-04-31", totalPrice = 24000L),
        )
        compose.setContent {
            ProvideLocalizedResources("ko", "KRW", "yyyy-MM-dd") {
                GoodsPocketTheme {
                    CollectionEntryEditorSheet(
                        entry = original,
                        onDismiss = {},
                        onSave = { saved = it },
                    )
                }
            }
        }
        compose.onNodeWithContentDescription("가격").performScrollTo().performTextReplacement("27000")
        compose.onNodeWithText("변경사항 저장").assertIsEnabled()
        val date = compose.onNodeWithContentDescription(dateLabel)
        date.performScrollTo().performTextReplacement("2026-02-30")
        compose.onNodeWithText("변경사항 저장").assertIsNotEnabled()
        date.performTextReplacement("2026-03-12")
        compose.onNodeWithContentDescription("보관 위치 (선택)")
            .performScrollTo().performTextReplacement("책장 두 번째 칸")
        compose.onNodeWithContentDescription("관련 링크 (http/https, 선택)")
            .performScrollTo().performTextReplacement("https://example.com/item")
        compose.onNodeWithContentDescription("메모").performScrollTo().performTextReplacement("새 메모")
        compose.onNodeWithText("변경사항 저장").assertIsDisplayed().performClick()
        compose.runOnIdle {
            val draft = assertNotNull(saved)
            assertEquals("27000", draft.price)
            assertEquals(
                "2026-03-12",
                if (status ==
                    CollectionEntryStatus.RESERVED
                ) {
                    draft.orderDate
                } else {
                    draft.purchaseDate
                },
            )
            assertEquals("책장 두 번째 칸", draft.storageLocationId)
            assertEquals("https://example.com/item", draft.relatedLink)
            assertEquals("새 메모", draft.note)
        }
    }

    @Test
    fun collectionRelatedLinkUsesWebHandlerAndReportsOpenFailure() {
        var opened: String? = null
        compose.setContent {
            ProvideLocalizedResources("ko", "KRW", "yyyy-MM-dd") {
                GoodsPocketTheme {
                    CompositionLocalProvider(
                        LocalUriHandler provides object : UriHandler {
                            override fun openUri(uri: String) {
                                opened = uri
                                throw IllegalArgumentException("No handler")
                            }
                        },
                    ) {
                        RelatedLinkAction(link = "https://example.com/item")
                    }
                }
            }
        }
        compose.onNodeWithText("https://example.com/item").performClick()
        compose.runOnIdle { assertEquals("https://example.com/item", opened) }
        compose.onNodeWithText("링크를 열지 못했어요. 주소를 확인하고 다시 시도해 주세요.")
            .assertIsDisplayed()
    }

    @Test
    fun collectionDetailScrollsToAnActionableWebLink() {
        compose.setContent {
            ProvideLocalizedResources("ko", "KRW", "yyyy-MM-dd") {
                GoodsPocketTheme {
                    CollectionEntryDetailSheet(
                        entry = entry().copy(relatedLink = "https://example.com/item"),
                        onDismiss = {},
                        onEdit = {},
                        onDelete = {},
                    )
                }
            }
        }
        compose.onNodeWithText("https://example.com/item")
            .performScrollTo().assertIsDisplayed().assertHasClickAction()
    }

    private fun entry() = CollectionEntry(
        id = "entry", name = "Figure", category = "goods", status = CollectionEntryStatus.OWNED,
        purchasePrice = 12000L, purchaseDate = "2026-02-01", releaseDate = "2026-12-01",
        reservationStore = "Store", storageLocationId = "Shelf A",
        reservation = ReservationDetails(orderDate = "2026-01-01", totalPrice = 24000L),
        createdAt = "2026-01-01T00:00:00Z", updatedAt = "2026-02-01T00:00:00Z",
    )
}
