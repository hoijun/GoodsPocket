package goods.pocket.app.presentation

import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.DpRect
import androidx.test.ext.junit.runners.AndroidJUnit4
import goods.pocket.app.presentation.designsystem.GoodsPocketTheme
import goods.pocket.app.presentation.i18n.ProvideLocalizedResources
import goods.pocket.app.presentation.navigation.QuickAddTarget
import goods.pocket.app.presentation.quickadd.QuickAddSheet
import kotlin.math.abs
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class QuickAddSharedGeometryTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun reservationKeepsOwnedFieldGeometryAndFixedSheetChrome() {
        compose.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, 1f)) {
                ProvideLocalizedResources("ko", "KRW", "yyyy-MM-dd") {
                    GoodsPocketTheme {
                        QuickAddSheet(
                            target = QuickAddTarget.COLLECTION_ENTRY,
                            onTargetChange = {},
                            onDismiss = {},
                            onSubmitCollectionEntry = {},
                            onSubmitEvent = {},
                        )
                    }
                }
            }
        }

        val owned = geometry(storeLabel = "판매처")
        assertInputLabels(
            listOf(
                "굿즈명", "카테고리", "시리즈", "캐릭터", "판매처", "가격",
                "구매일 (YYYY-MM-DD, 선택)", "보관 위치 (선택)", "관련 링크 (http/https, 선택)", "메모",
            ),
        )
        compose.onNodeWithContentDescription("발매 예정일").assertDoesNotExist()

        compose.onNode(tab("예약")).performClick()

        val reserved = geometry(storeLabel = "예약 판매처")
        assertInputLabels(
            listOf(
                "굿즈명", "카테고리", "시리즈", "캐릭터", "예약 판매처", "가격", "발매 예정일",
                "주문일 (YYYY-MM-DD, 선택)", "보관 위치 (선택)", "관련 링크 (http/https, 선택)", "메모",
            ),
        )
        owned.forEach { (element, bounds) ->
            assertSameBounds(bounds, reserved.getValue(element), element)
        }

        val releaseDate = compose.onNodeWithContentDescription("발매 예정일")
        releaseDate.performScrollTo().assertIsDisplayed()
        compose.onNodeWithContentDescription("메모").performScrollTo().assertIsDisplayed()
        assertSameBounds(
            owned.getValue("header"),
            bounds(hasText("빠른 추가")),
            "header after scrolling",
        )
        assertSameBounds(owned.getValue("save"), bounds(hasText("저장")), "save after scrolling")
    }

    private fun geometry(storeLabel: String): Map<String, DpRect> = linkedMapOf(
        "header" to bounds(hasText("빠른 추가")),
        "close" to bounds(hasContentDescription("닫기")),
        "collection target" to bounds(tab("컬렉션")),
        "event target" to bounds(tab("이벤트")),
        "name" to bounds(hasContentDescription("굿즈명")),
        "category" to bounds(hasContentDescription("카테고리")),
        "status label" to bounds(hasText("상태")),
        "owned status" to bounds(tab("보유")),
        "reserved status" to bounds(tab("예약")),
        "cleanup status" to bounds(tab("정리 예정")),
        "series" to bounds(hasContentDescription("시리즈")),
        "character" to bounds(hasContentDescription("캐릭터")),
        "store" to bounds(hasContentDescription(storeLabel)),
        "price" to bounds(hasContentDescription("가격")),
        "save" to bounds(hasText("저장")),
    )

    private fun assertInputLabels(expected: List<String>) {
        val inputs = compose.onAllNodes(hasSetTextAction())
        inputs.assertCountEquals(expected.size)
        val labels = inputs.fetchSemanticsNodes().flatMap { node ->
            node.config[SemanticsProperties.ContentDescription]
        }
        assertEquals(
            expected,
            labels,
            "Quick add exposes its named fields including dates, storage, and related links",
        )
    }

    private fun tab(label: String): SemanticsMatcher = hasText(label) and
        SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab)

    private fun bounds(matcher: SemanticsMatcher): DpRect =
        compose.onNode(matcher).getUnclippedBoundsInRoot()

    private fun assertSameBounds(expected: DpRect, actual: DpRect, element: String) {
        assertTrue(
            abs(expected.left.value - actual.left.value) <= 0.5f &&
                abs(expected.top.value - actual.top.value) <= 0.5f &&
                abs(expected.right.value - actual.right.value) <= 0.5f &&
                abs(expected.bottom.value - actual.bottom.value) <= 0.5f,
            "$element must keep owned bounds: expected=$expected, actual=$actual",
        )
    }
}
