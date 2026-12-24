package goods.pocket.app.presentation

import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import goods.pocket.app.domain.collection.CollectionEntry
import goods.pocket.app.domain.collection.CollectionEntryStatus
import goods.pocket.app.domain.collection.ReservationDetails
import goods.pocket.app.presentation.collection.CollectionGoodsCard
import goods.pocket.app.presentation.collection.CollectionScreen
import goods.pocket.app.presentation.collection.CollectionSegment
import goods.pocket.app.presentation.collection.detail.CollectionEntryDetailSheet
import goods.pocket.app.presentation.designsystem.GoodsPocketTheme
import goods.pocket.app.presentation.i18n.ProvideLocalizedResources
import java.util.Locale
import kotlin.math.roundToInt
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class CollectionVisualRegressionTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()
    private val originalLocale = Locale.getDefault()
    private var density = 1f

    @After
    fun restoreLocale() = Locale.setDefault(originalLocale)

    @Test
    fun longReservationStoreDoesNotHideReleaseDate() {
        showCollection(listOf(reserved))
        val date = compose.onNodeWithText("2026-05-15", useUnmergedTree = true)
            .fetchSemanticsNode().boundsInRoot
        val store = compose.onNodeWithText("아주 긴 예약 판매처 이름 · 발매", useUnmergedTree = true)
            .fetchSemanticsNode().boundsInRoot
        assertTrue(date.top >= store.bottom, "Release date needs its own visible line")
        assertTrue(date.height > 0)
    }

    @Test
    fun mediaHasRoundedTopCornersAndASquareGrayJoinToTheCardBody() {
        showCollection(listOf(reserved))
        val pixels = compose.onNode(hasText(reserved.name) and hasClickAction())
            .captureToImage().toPixelMap()
        val placeholder = Color(0xFFD7D2CC)
        fun isPlaceholder(color: Color): Boolean =
            kotlin.math.abs(color.red - placeholder.red) <= 2f / 255f &&
                kotlin.math.abs(color.green - placeholder.green) <= 2f / 255f &&
                kotlin.math.abs(color.blue - placeholder.blue) <= 2f / 255f

        val centerX = pixels.width / 2
        val mediaTop = (0 until pixels.height).first { isPlaceholder(pixels[centerX, it]) }
        val mediaBottom = (mediaTop + 1 until pixels.height).first {
            !isPlaceholder(pixels[centerX, it])
        }
        val inset = (2 * density).roundToInt().coerceAtLeast(1)
        listOf(inset, pixels.width - 1 - inset).forEach { x ->
            val topCorner = pixels[x, inset]
            val lowerCorner = pixels[x, mediaBottom - inset]
            assertTrue(topCorner.red > 0.95f, "Upper media corner must remain rounded: $topCorner")
            assertTrue(
                isPlaceholder(lowerCorner),
                "Lower media corner must stay square and gray through the join: $lowerCorner",
            )
        }
        val body = pixels[centerX, mediaBottom + inset]
        assertTrue(body.red > 0.95f, "Card surface must begin immediately below the media: $body")
    }

    @Test
    fun twoLineReservationNameKeepsFullBadgeHeight() {
        show {
            Box(Modifier.width(113.dp)) {
                CollectionGoodsCard(
                    entry = reserved.copy(name = "니지산지 애니버서리 배지 세트"),
                    metadata = "애니메이트 · 발매",
                    secondaryMetadata = "2026-05-15",
                    statusLabel = "예약중",
                    onClick = {},
                )
            }
        }
        val badge = compose.onNodeWithText("예약중", useUnmergedTree = true)
            .fetchSemanticsNode().boundsInRoot
        assertTrue(
            badge.height / density >= 10.5f,
            "Badge text must retain its 11sp line height: ${badge.height / density}",
        )
    }

    @Test
    fun emptyCollectionOffersAddingInsteadOfSearchFailureCopy() {
        showCollection(emptyList())
        compose.onNodeWithText("아직 등록한 굿즈가 없어요. + 버튼으로 첫 굿즈를 추가해 보세요.")
            .assertExists()
        compose.onNodeWithText("검색어나 상태를 바꿔 보세요.", substring = true).assertDoesNotExist()
    }

    @Test
    fun searchFieldKeepsItsAccessibleNameAndFocusesWhenMagnifierIsTapped() {
        showCollection(listOf(reserved), query = "NoMatch")
        val search = compose.onNodeWithContentDescription("컬렉션 검색")
        val bounds = search.fetchSemanticsNode().boundsInRoot
        val count = compose.onNodeWithText("총 0개").fetchSemanticsNode().boundsInRoot
        assertEquals(count.left, bounds.left)
        search.performTouchInput { click(Offset(20.dp.toPx(), center.y)) }
        search.assertIsFocused().assertTextEquals("NoMatch")
        // 다음 화면의 뒤로가기가 검색 키보드에 전달되지 않도록 입력을 끝낸다.
        compose.runOnIdle {
            val window = compose.activity.window
            WindowCompat.getInsetsController(window, window.decorView)
                .hide(WindowInsetsCompat.Type.ime())
        }
    }

    @Test
    fun noSearchResultsSuggestsChangingConditions() {
        showCollection(listOf(reserved), query = "없는 이름")
        compose.onNodeWithText("일치하는 굿즈가 없어요. 검색어나 상태를 바꿔 보세요.")
            .assertExists()
    }

    @Test
    fun shortOwnedMemoIsVisibleBeforeScrollingToRelatedLink() {
        val entry = reserved.copy(
            status = CollectionEntryStatus.OWNED,
            name = "보유 굿즈",
            note = "소중한 컬렉션",
            relatedLink = "https://example.com/item",
            reservation = null,
        )
        show {
            CollectionEntryDetailSheet(entry = entry, onDismiss = {}, onEdit = {}, onDelete = {})
        }

        val memo = compose.onNodeWithText("소중한 컬렉션")
        memo.assertIsDisplayed()
        val editTop = compose.onNodeWithText("수정").fetchSemanticsNode().boundsInRoot.top
        val memoBottom = memo.fetchSemanticsNode().boundsInRoot.bottom
        assertTrue(
            editTop - memoBottom >= 4 * density,
            "Memo must clear the fixed action row: " +
                "editTop=$editTop, memoBottom=$memoBottom, density=$density",
        )
        val link = compose.onNodeWithText("https://example.com/item")
        link.performScrollTo().assertIsDisplayed()
        assertTrue(
            memo.fetchSemanticsNode().boundsInRoot.bottom <=
                link.fetchSemanticsNode().boundsInRoot.top,
        )
    }

    @Test
    fun ownedDetailUsesTheReferenceScrimOverItsHost() {
        val hostColor = Color(0xFFFFFCF8)
        show {
            Box(Modifier.fillMaxSize().background(hostColor)) {
                CollectionEntryDetailSheet(
                    entry = reserved.copy(status = CollectionEntryStatus.OWNED, reservation = null),
                    onDismiss = {},
                    onEdit = {},
                    onDelete = {},
                )
            }
        }
        compose.onNodeWithText("수정").assertIsDisplayed()
        compose.waitForIdle()
        val screenshot = InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot()
        val pixel =
            Color(screenshot.getPixel((2 * density).roundToInt(), (100 * density).roundToInt()))
        screenshot.recycle()
        assertTrue(kotlin.math.abs(pixel.red * 255 - 119) <= 2, "Scrim red channel: $pixel")
        assertTrue(kotlin.math.abs(pixel.green * 255 - 118) <= 2, "Scrim green channel: $pixel")
        assertTrue(kotlin.math.abs(pixel.blue * 255 - 116) <= 2, "Scrim blue channel: $pixel")
    }

    @Test
    fun ownedActionsRetainFullTouchTargetsAndPaintToTheSafeBottomEdge() {
        val entry = reserved.copy(status = CollectionEntryStatus.OWNED, reservation = null)
        val actions = mutableListOf<String>()
        show {
            CollectionEntryDetailSheet(
                entry = entry,
                onDismiss = {},
                onEdit = { actions.add("edit") },
                onDelete = { actions.add("delete") },
            )
        }

        val edit = compose.onNode(hasClickAction() and hasText("수정")).fetchSemanticsNode()
        val coordinates = edit.layoutInfo.coordinates
        val rootOffset =
            coordinates.localToScreen(Offset.Zero) - coordinates.localToRoot(Offset.Zero)
        val x = (edit.touchBoundsInRoot.center.x + rootOffset.x).roundToInt()
        val y = (edit.touchBoundsInRoot.bottom + rootOffset.y - 2 * density).roundToInt()
        val automation = InstrumentationRegistry.getInstrumentation().uiAutomation
        val screenshot = automation.takeScreenshot()
        val pixel = Color(screenshot.getPixel(x, y))
        screenshot.recycle()
        assertTrue(
            pixel.red > 0.9f && pixel.green < 0.6f && pixel.blue < 0.4f,
            "Owned edit surface should extend to the bottom of the touch target: $pixel",
        )
        tapFooterEdge("수정", atTop = true)
        tapFooterEdge("삭제", atTop = false)
        compose.runOnIdle { assertEquals(listOf("edit", "delete"), actions) }
    }

    @Test
    fun receivingScrolledReservationOpensOwnedDetailAtTheTop() {
        val note = "배송 전 메모"
        val entry = mutableStateOf(reserved.copy(note = note, relatedLink = "https://example.com"))
        val actions = mutableListOf<String>()
        show {
            CollectionEntryDetailSheet(
                entry = entry.value,
                onDismiss = {},
                onEdit = { actions.add("edit") },
                onDelete = { actions.add("cancel") },
                onMarkReceived = {
                    entry.value = entry.value.copy(status = CollectionEntryStatus.OWNED)
                },
            )
        }
        fun scrollPosition() = compose.onNode(hasScrollAction() and hasAnyDescendant(hasText(note)))
            .fetchSemanticsNode().config[SemanticsProperties.VerticalScrollAxisRange].value()

        compose.onNode(hasScrollAction()).performSemanticsAction(SemanticsActions.ScrollBy) {
            it(0f, 100_000f)
        }
        compose.onNodeWithText(note).assertIsDisplayed()
        assertTrue(scrollPosition() > 0f)
        tapFooterEdge("수정", atTop = true)
        tapFooterEdge("예약 취소", atTop = false)
        compose.runOnIdle { assertEquals(listOf("edit", "cancel"), actions) }
        compose.onNodeWithText("수령 완료 처리").performClick()
        compose.onNodeWithText("보유 중").assertIsDisplayed()
        assertEquals(0f, scrollPosition())
    }

    @Test
    fun reservedDetailUsesReservationTotalInsteadOfPurchasePrice() {
        show {
            CollectionEntryDetailSheet(
                entry = reserved,
                onDismiss = {},
                onEdit = {},
                onDelete = {},
                onMarkReceived = {},
            )
        }
        compose.onNodeWithText("65,000원").performScrollTo().assertExists()
        compose.onNodeWithText("1,234원").assertDoesNotExist()
    }

    @Test
    fun unknownReservationTotalDoesNotBorrowAnUnrelatedPurchasePrice() {
        show {
            CollectionEntryDetailSheet(
                entry = reserved.copy(reservation = ReservationDetails()),
                onDismiss = {},
                onEdit = {},
                onDelete = {},
            )
        }
        compose.onNodeWithText("총 예약 금액").performScrollTo()
        compose.onNodeWithText("1,234원").assertDoesNotExist()
    }

    private fun tapFooterEdge(label: String, atTop: Boolean) {
        val button = compose.onNode(hasClickAction() and hasText(label)).fetchSemanticsNode()
        val bounds = button.touchBoundsInRoot
        val minimum = (48 * density).roundToInt()
        assertTrue(bounds.height >= minimum && bounds.width >= minimum, "$label: $bounds")
        val sheet = compose.onNode(isRoot() and hasAnyDescendant(hasText(label)))
        val origin = sheet.fetchSemanticsNode().boundsInRoot.topLeft
        val y = if (atTop) bounds.top + density else bounds.bottom - density
        sheet.performTouchInput { click(Offset(bounds.center.x, y) - origin) }
    }

    private fun showCollection(entries: List<CollectionEntry>, query: String = "") = show {
        Scaffold(contentWindowInsets = WindowInsets.safeDrawing) { padding ->
            Box(Modifier.padding(padding).consumeWindowInsets(padding)) {
                CollectionScreen(
                    entries = entries, selectedSegment = CollectionSegment.RESERVED, query = query,
                    isLoading = false, hasLoadFailure = false, hasLoaded = true,
                    onRetry = {}, onSegmentChange = {}, onQueryChange = {}, onEntryClick = {},
                )
            }
        }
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

    private val reserved = CollectionEntry(
        id = "reservation", name = "예약 굿즈", category = "reserved",
        status = CollectionEntryStatus.RESERVED, reservationStore = "아주 긴 예약 판매처 이름",
        releaseDate = "2026-05-15", purchasePrice = 1234,
        reservation = ReservationDetails(totalPrice = 65000),
        createdAt = "2026-04-01T00:00:00Z", updatedAt = "2026-04-01T00:00:00Z",
    )
}
