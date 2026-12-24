package goods.pocket.app.presentation

import androidx.activity.ComponentActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.Density
import androidx.test.ext.junit.runners.AndroidJUnit4
import goods.pocket.app.domain.collection.CollectionEntry
import goods.pocket.app.domain.collection.CollectionEntryStatus
import goods.pocket.app.domain.event.Event
import goods.pocket.app.domain.event.EventType
import goods.pocket.app.presentation.collection.CollectionUiState
import goods.pocket.app.presentation.designsystem.GoodsPocketImageLockedBottomBar
import goods.pocket.app.presentation.designsystem.GoodsPocketTheme
import goods.pocket.app.presentation.designsystem.GoodsPocketVisualTokens
import goods.pocket.app.presentation.events.detail.EventDetailSheet
import goods.pocket.app.presentation.i18n.ProvideLocalizedResources
import goods.pocket.app.presentation.navigation.AppDestination
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class EventsVisualRegressionTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()
    private var density = 1f

    @Test
    fun selectedCalendarKeepsAnOrangeOutlineAndAnUnfilledBody() {
        show {
            GoodsPocketImageLockedBottomBar(AppDestination.Events, {}, {})
        }
        val pixels = compose.onNode(hasText("이벤트") and hasClickAction())
            .captureToImage().toPixelMap()
        fun isOrange(color: Color): Boolean =
            color.red > 0.9f && color.green < 0.6f && color.blue < 0.4f
        fun rowHasOrange(y: Int): Boolean = (0 until pixels.width).any { isOrange(pixels[it, y]) }

        // The icon is the first continuous band of orange rows, above the separated tab label.
        val iconTop = (0 until pixels.height).first(::rowHasOrange)
        val iconBottom = (iconTop + 1 until pixels.height).first { !rowHasOrange(it) } - 1
        val bodyY = iconTop + (iconBottom - iconTop) * 3 / 4
        val outlineXs = (0 until pixels.width).filter { isOrange(pixels[it, bodyY]) }
        assertTrue(
            outlineXs.size >= 2,
            "Calendar body must have orange outline strokes on both sides",
        )
        val centerX = (outlineXs.first() + outlineXs.last()) / 2
        assertTrue(outlineXs.first() < centerX && outlineXs.last() > centerX)
        val body = pixels[centerX, bodyY]
        val background = Color(GoodsPocketVisualTokens.BACKGROUND)
        assertTrue(
            kotlin.math.abs(body.red - background.red) <= 2f / 255f &&
                kotlin.math.abs(body.green - background.green) <= 2f / 255f &&
                kotlin.math.abs(body.blue - background.blue) <= 2f / 255f,
            "Calendar interior must expose the navigation background: $body",
        )
    }

    @Test
    fun detailCloseGlyphIsCompactAndKeepsItsTouchTarget() {
        var dismissed = false
        show {
            EventDetailSheet(
                event = Event(
                    "event",
                    "결제 마감",
                    EventType.PAYMENT_DUE,
                    "2026-04-01",
                    createdAt = "2026-04-01T00:00:00Z",
                    updatedAt = "2026-04-01T00:00:00Z",
                ),
                onDismiss = { dismissed = true },
                onEdit = {},
                onDelete = {},
            )
        }
        val close = compose.onNodeWithContentDescription("닫기")
        val bounds = close.fetchSemanticsNode().boundsInRoot
        assertTrue(
            bounds.width / density >= 39.5f,
            "IconButton visual container must not shrink: ${bounds.width / density}",
        )
        val pixels = close.captureToImage().toPixelMap()
        val inkXs = mutableListOf<Int>()
        for (y in 0 until pixels.height) {
            for (x in 0 until pixels.width) {
                val color = pixels[x, y]
                if (color.red < 0.75f && color.green < 0.75f && color.blue < 0.8f) inkXs.add(x)
            }
        }
        val inkWidth = (inkXs.max() - inkXs.min() + 1) / density
        assertTrue(inkWidth in 14f..17f, "Reference close glyph spans about 15dp: $inkWidth")
        close.performClick()
        compose.runOnIdle { assertTrue(dismissed) }
    }

    @Test
    fun singleLineDetailRowsKeepMemoAtReferenceDistanceFromDate() {
        show {
            EventDetailSheet(
                event = Event(
                    id = "payment",
                    title = "잔금 결제",
                    eventType = EventType.PAYMENT_DUE,
                    targetDate = "2026-03-22",
                    relatedEntryId = "item",
                    locationOrStore = "멜론북스",
                    memo = "배송 주소 확인",
                    createdAt = "2026-03-01",
                    updatedAt = "2026-03-01",
                ),
                collection = CollectionUiState(isLoading = false, hasLoaded = true),
                onDismiss = {},
                onEdit = {},
                onDelete = {},
            )
        }
        fun top(text: String) = compose.onNodeWithText(text).fetchSemanticsNode().boundsInRoot.top
        val distance = (top("배송 주소 확인") - top("2026-03-22")) / density
        assertTrue(distance in 132.5f..135.5f, "Expected about 134dp from date to memo: $distance")
    }

    @Test
    fun largeTextKeepsFailedLinkRetryReachableAndShowsResolvedPreorder() {
        val event = Event(
            id = "delivery",
            title = "배송 예정",
            eventType = EventType.DELIVERY,
            targetDate = "2026-03-22",
            relatedEntryId = "linked-id",
            createdAt = "2026-03-01",
            updatedAt = "2026-03-01",
        )

        val preorder = CollectionEntry(
            id = "linked-id",
            name = "예약 피규어",
            category = "피규어",
            status = CollectionEntryStatus.RESERVED,
            createdAt = "2026-03-01",
            updatedAt = "2026-03-01",
        )

        val failure = CollectionUiState(isLoading = false, hasLoadFailure = true)
        val collection = mutableStateOf(failure)
        var retries = 0
        show {
            CompositionLocalProvider(LocalDensity provides Density(density, fontScale = 2f)) {
                EventDetailSheet(
                    event = event,
                    collection = collection.value,
                    onRetryCollection = {
                        retries++
                        collection.value = CollectionUiState()
                    },
                    onDismiss = {},
                    onEdit = {},
                    onDelete = {},
                )
            }
        }
        repeat(2) {
            compose.onNodeWithText("linked-id").assertDoesNotExist()
            compose.onNodeWithText("컬렉션을 불러오지 못했어요").assertExists()
            compose.scrollAboveFooter(compose.onNodeWithText("다시 불러오기"))
                .performTouchInput { click() }
            compose.onNodeWithText("컬렉션을 불러오고 있어요").assertExists()
            compose.onNodeWithText("다시 불러오기").assertDoesNotExist()
            if (it == 0) compose.runOnIdle { collection.value = failure }
        }
        compose.runOnIdle {
            assertEquals(2, retries)
            collection.value = CollectionUiState(
                entries = listOf(preorder),
                isLoading = false,
                hasLoaded = true,
            )
        }
        compose.scrollAboveFooter(compose.onNodeWithText("연결된 예약"))
        compose.onNodeWithText("예약 피규어").assertIsDisplayed()
        compose.onNodeWithText("컬렉션을 불러오지 못했어요").assertDoesNotExist()
    }

    private fun show(content: @Composable () -> Unit) {
        compose.setContent {
            GoodsPocketTheme {
                ProvideLocalizedResources("ko", "KRW", "yyyy-MM-dd") {
                    density = LocalDensity.current.density
                    content()
                }
            }
        }
    }
}
