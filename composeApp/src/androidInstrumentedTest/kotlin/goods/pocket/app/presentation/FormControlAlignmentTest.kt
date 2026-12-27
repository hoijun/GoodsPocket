package goods.pocket.app.presentation

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Density
import goods.pocket.app.domain.collection.CollectionEntry
import goods.pocket.app.domain.collection.CollectionEntryStatus
import goods.pocket.app.presentation.collection.CollectionUiState
import goods.pocket.app.presentation.component.EditorField
import goods.pocket.app.presentation.designsystem.GoodsPocketTheme
import goods.pocket.app.presentation.events.editor.EventLinkedEntryPicker
import goods.pocket.app.presentation.i18n.ProvideLocalizedResources
import goods.pocket.app.presentation.quickadd.QuickAddField
import goods.pocket.app.presentation.quickadd.QuickAddSegments
import kotlin.math.abs
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.Test

class FormControlAlignmentTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val loaded = CollectionUiState(isLoading = false, hasLoaded = true)

    @Test
    fun singleLineInputsAndLinkedGoodsUseMatchingMinimumHeightAndGrowWithFonts() {
        val fontScale = mutableStateOf(1f)
        compose.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(
                LocalDensity provides Density(density.density, fontScale.value),
            ) {
                ProvideLocalizedResources("ko", "KRW", "yyyy-MM-dd") {
                    GoodsPocketTheme {
                        Column(Modifier.fillMaxWidth()) {
                            QuickAddField("굿즈", "빠른 입력", {})
                            EditorField("굿즈", "편집 입력", {})
                            EventLinkedEntryPicker(loaded, null, true, {}) {}
                        }
                    }
                }
            }
        }
        listOf("빠른 입력", "편집 입력", "연결된 굿즈").forEach { label ->
            val bounds = compose.onNodeWithContentDescription(label).getUnclippedBoundsInRoot()
            val height = bounds.bottom - bounds.top
            assertTrue(abs(height.value - 42f) <= 0.5f, "$label height: $height")
        }
        compose.runOnIdle { fontScale.value = 2f }
        listOf("빠른 입력", "편집 입력", "연결된 굿즈").forEach { label ->
            val bounds = compose.onNodeWithContentDescription(label).getUnclippedBoundsInRoot()
            val height = bounds.bottom - bounds.top
            assertTrue(height.value > 42f, "$label must grow with text: $height")
        }
    }

    @Test
    fun enteredTextPlaceholdersAndSelectionLabelsStayVerticallyCentered() {
        val fontScale = mutableStateOf(1f)
        var densityValue = 1f
        compose.setContent {
            val density = LocalDensity.current
            densityValue = density.density
            CompositionLocalProvider(
                LocalDensity provides Density(density.density, fontScale.value),
            ) {
                ProvideLocalizedResources("ko", "KRW", "yyyy-MM-dd") {
                    GoodsPocketTheme {
                        Column(Modifier.fillMaxWidth()) {
                            QuickAddField("가나다", "빠른 입력", {})
                            QuickAddField("", "가나다", {})
                            EditorField("가나다", "편집 입력", {})
                            EditorField("", "라마바", {})
                            QuickAddSegments(listOf("보유", "예약"), 0, {}, outlined = true)
                            EventLinkedEntryPicker(loaded, null, true, {}) {}
                        }
                    }
                }
            }
        }
        fun assertRenderedCenters() {
            listOf("빠른 입력", "가나다", "편집 입력", "라마바", "연결된 굿즈").forEach { label ->
                compose.onNodeWithContentDescription(label).assertInkCentered(densityValue, label)
            }
            val tab = SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab)
            compose.onNode(hasText("예약") and tab).assertInkCentered(densityValue, "예약")
        }
        listOf(0.9f, 1f, 2f).forEach { scale ->
            compose.runOnIdle { fontScale.value = scale }
            assertRenderedCenters()
        }
    }

    @Test
    fun emptyCollectionShowsGuidanceWithoutAnActivePicker() {
        val canceled = entry("canceled", "취소된 굿즈").copy(canceledAt = "canceled")
        val collection = mutableStateOf(loaded)
        var selections = 0
        compose.setContent {
            ProvideLocalizedResources("ko", "KRW", "yyyy-MM-dd") {
                GoodsPocketTheme {
                    EventLinkedEntryPicker(collection.value, null, true, {}) { selections++ }
                }
            }
        }
        fun assertEmptyPicker() {
            compose.onNodeWithContentDescription("연결된 굿즈").assertIsNotEnabled()
            compose.onNodeWithText("연결할 굿즈가 없어요").assertExists()
            compose.onNodeWithText("컬렉션에 굿즈를 추가하면 연결할 수 있어요.").assertExists()
            compose.onNodeWithText("연결 안 함").assertDoesNotExist()
        }
        assertEmptyPicker()
        compose.runOnIdle { collection.value = loaded.copy(entries = listOf(canceled)) }
        assertEmptyPicker()
        compose.runOnIdle { assertEquals(0, selections) }
    }

    @Test
    fun unavailableLinkCanBeClearedEvenWhenCollectionIsEmpty() {
        val selectedId = mutableStateOf<String?>("deleted-entry")
        compose.setContent {
            ProvideLocalizedResources("ko", "KRW", "yyyy-MM-dd") {
                GoodsPocketTheme {
                    Column {
                        QuickAddField("행사", "이벤트 이름", {})
                        EventLinkedEntryPicker(loaded, selectedId.value, true, {}) {
                            selectedId.value = it
                        }
                    }
                }
            }
        }
        val name = compose.onNodeWithContentDescription("이벤트 이름")
        name.performClick().assertIsFocused()
        compose.onNodeWithText("연결된 굿즈를 불러올 수 없어요").assertExists()
        compose.onNodeWithContentDescription("연결된 굿즈").performClick()
        compose.onNodeWithText("연결 안 함").performClick()
        compose.onNodeWithContentDescription("연결된 굿즈").assertIsNotEnabled()
        name.assertIsNotFocused()
        compose.onNodeWithText("연결할 굿즈가 없어요").assertExists()
        compose.runOnIdle { assertEquals(null, selectedId.value) }
    }

    @Test
    fun linkedGoodsRetainsUnavailableSelectionAndOnlyOffersActiveStableIds() {
        val active = entry("active", "활성 굿즈")
        val canceled = entry("canceled", "취소된 굿즈").copy(canceledAt = "canceled")
        val selectedId = mutableStateOf<String?>("missing")
        val enabled = mutableStateOf(true)
        val selected = mutableListOf<String?>()
        compose.setContent {
            ProvideLocalizedResources("ko", "KRW", "yyyy-MM-dd") {
                GoodsPocketTheme {
                    EventLinkedEntryPicker(
                        loaded.copy(entries = listOf(active, canceled)),
                        selectedId.value,
                        enabled.value,
                        onRetry = {},
                    ) {
                        selected += it
                        selectedId.value = it
                    }
                }
            }
        }
        compose.onNodeWithText("연결된 굿즈를 불러올 수 없어요").assertExists()
        compose.onNodeWithContentDescription("연결된 굿즈").performClick()
        compose.onNodeWithText("취소된 굿즈 · 보유 중").assertDoesNotExist()
        compose.onNodeWithText("활성 굿즈 · 보유 중").performClick()
        compose.onNodeWithContentDescription("연결된 굿즈").performClick()
        compose.onNodeWithText("연결 안 함").performClick()
        compose.runOnIdle {
            assertEquals(listOf("active", null), selected)
            enabled.value = false
        }
        compose.onNodeWithContentDescription("연결된 굿즈").assertIsNotEnabled()
    }

    @Test
    fun linkedGoodsKeepsDropdownInteractionAndSingleSelection() = compose.withTouchMode(true) {
        verifyLinkedGoodsSelection()
    }

    @Test
    fun linkedGoodsMovesFocusOffTheNameInKeyboardMode() = compose.withTouchMode(false) {
        verifyLinkedGoodsSelection()
    }

    private fun verifyLinkedGoodsSelection() {
        val collection = loaded.copy(entries = listOf(entry("direct", "바로 선택")))
        val chosen = mutableStateOf<String?>(null)
        compose.setContent {
            ProvideLocalizedResources("ko", "KRW", "yyyy-MM-dd") {
                GoodsPocketTheme {
                    Column {
                        QuickAddField("행사", "이벤트 이름", {})
                        EventLinkedEntryPicker(collection, chosen.value, true, {}) {
                            chosen.value = it
                        }
                    }
                }
            }
        }
        val name = compose.onNodeWithContentDescription("이벤트 이름")
        name.performClick().assertIsFocused()
        compose.onNodeWithText("바로 선택 · 보유 중").assertDoesNotExist()
        compose.onNodeWithContentDescription("연결된 굿즈").performClick()
        name.assertIsNotFocused()
        compose.onNodeWithText("바로 선택 · 보유 중").performClick()
        name.assertIsNotFocused()
        compose.runOnIdle { assertEquals("direct", chosen.value) }
        compose.onNodeWithContentDescription("연결된 굿즈").performClick()
        compose.onNodeWithText("연결 안 함").performClick()
        name.assertIsNotFocused()
        compose.runOnIdle { assertEquals(null, chosen.value) }
    }

    @Test
    fun manyLinkedGoodsKeepCurrentLabelAndAllowClearingThroughMenu() {
        val collection = loaded.copy(entries = List(8) { entry("item-$it", "굿즈 $it") })
        val chosen = mutableStateOf<String?>("item-7")
        compose.setContent {
            ProvideLocalizedResources("ko", "KRW", "yyyy-MM-dd") {
                GoodsPocketTheme {
                    EventLinkedEntryPicker(collection, chosen.value, true, {}) { chosen.value = it }
                }
            }
        }
        compose.onNodeWithText("굿즈 7 · 보유 중").assertExists()
        compose.onNodeWithContentDescription("연결된 굿즈").performClick()
        compose.onNodeWithText("연결 안 함").performClick()
        compose.runOnIdle { assertEquals(null, chosen.value) }
    }

    private fun SemanticsNodeInteraction.assertInkCentered(density: Float, label: String) {
        val pixels = captureToImage().toPixelMap()
        val inkRows = mutableListOf<Int>()
        val horizontalInset = (8 * density).toInt()
        for (y in 0 until pixels.height) {
            for (x in horizontalInset until pixels.width - horizontalInset) {
                val color = pixels[x, y]
                if (color.alpha > 0.9f &&
                    color.red < 0.7f &&
                    color.green < 0.7f &&
                    color.blue < 0.75f
                ) {
                    inkRows += y
                    break
                }
            }
        }
        assertTrue(inkRows.isNotEmpty(), "$label must render visible text")
        val inkCenter = (inkRows.first() + inkRows.last() + 1) / 2f
        val offset = abs(inkCenter - pixels.height / 2f) / density
        assertTrue(offset <= 2.5f, "$label ink must be vertically centered; offset=$offset dp")
    }

    private fun entry(id: String, name: String) = CollectionEntry(
        id,
        name,
        "goods",
        CollectionEntryStatus.OWNED,
        createdAt = "created",
        updatedAt = "updated",
    )
}
