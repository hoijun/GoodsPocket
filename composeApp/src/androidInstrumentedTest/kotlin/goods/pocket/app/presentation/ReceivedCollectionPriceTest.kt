package goods.pocket.app.presentation

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import goods.pocket.app.domain.collection.CollectionEntry
import goods.pocket.app.domain.collection.CollectionEntryStatus
import goods.pocket.app.domain.collection.ReservationDetails
import goods.pocket.app.presentation.collection.detail.CollectionEntryDetailSheet
import goods.pocket.app.presentation.designsystem.GoodsPocketTheme
import goods.pocket.app.presentation.i18n.ProvideLocalizedResources
import kotlin.math.abs
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.Parameterized

@RunWith(Parameterized::class)
class ReceivedCollectionPriceTest(
    private val status: CollectionEntryStatus,
    private val amount: Long?,
    private val expected: String,
) {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun receivedDetailUsesReservationAmountInsteadOfConflictingPurchasePrice() {
        val entry = CollectionEntry(
            id = "received-price", name = "Figure", category = "goods", status = status,
            purchasePrice = 4000L, purchaseDate = "2026-11-01",
            reservation = ReservationDetails(
                orderDate = "2026-10-01",
                totalPrice = amount,
                receivedAt = "2026-11-01T09:00:00Z",
            ),
            createdAt = "2026-10-01T09:00:00Z", updatedAt = "2026-11-01T09:00:00Z",
        )
        compose.setContent {
            ProvideLocalizedResources("ko", "KRW", "yyyy-MM-dd") {
                GoodsPocketTheme {
                    CollectionEntryDetailSheet(
                        entry = entry,
                        onDismiss = {},
                        onEdit = {},
                        onDelete = {},
                    )
                }
            }
        }
        val label = compose.onNodeWithText("구매 금액").performScrollTo().assertIsDisplayed()
        val rowTop = label.fetchSemanticsNode().boundsInRoot.top
        assertTrue(
            compose.onAllNodesWithText(expected).fetchSemanticsNodes().any {
                abs(it.boundsInRoot.top - rowTop) <= 1f
            },
            "Purchase amount row must show $expected",
        )
    }

    companion object {
        @JvmStatic
        @Parameterized.Parameters(name = "{0}, total={1}")
        fun cases(): List<Array<Any?>> = listOf(
            CollectionEntryStatus.OWNED,
            CollectionEntryStatus.PLANNED_CLEANUP,
        ).flatMap { status ->
            listOf(
                arrayOf(status, 12000L, "12,000원"),
                arrayOf(status, 0L, "0원"),
                arrayOf(status, null, "미설정"),
            )
        }
    }
}
