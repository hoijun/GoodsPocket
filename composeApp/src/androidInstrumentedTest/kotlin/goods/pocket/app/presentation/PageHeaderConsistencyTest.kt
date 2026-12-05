package goods.pocket.app.presentation

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Density
import goods.pocket.app.presentation.collection.CollectionHeader
import goods.pocket.app.presentation.designsystem.GoodsPocketTheme
import goods.pocket.app.presentation.events.EventsHeader
import goods.pocket.app.presentation.i18n.ProvideLocalizedResources
import goods.pocket.app.presentation.my.MyPageHeader
import goods.pocket.app.presentation.settings.SettingsPageHeader
import kotlin.math.abs
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.Test

class PageHeaderConsistencyTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun pageTitlesKeepTheSameTopAndHorizontalCenterAcrossScreensAndFontScales() {
        val selectedHeader = mutableStateOf(Header.Collection)
        val fontScale = mutableStateOf(1f)
        compose.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(
                LocalDensity provides Density(density.density, fontScale.value),
            ) {
                ProvideLocalizedResources("ko", "KRW", "yyyy-MM-dd") {
                    GoodsPocketTheme {
                        Box(Modifier.fillMaxWidth().testTag("header_host")) {
                            when (selectedHeader.value) {
                                Header.Collection -> CollectionHeader(
                                    title = "같은 제목",
                                    segments = listOf("보유품", "예약중", "전체"),
                                    selectedSegmentIndex = 0,
                                    query = "",
                                    searchPlaceholder = "검색",
                                    resultCount = null,
                                    onSegmentChange = {},
                                    onQueryChange = {},
                                )
                                Header.Events -> EventsHeader(
                                    pageTitle = "같은 제목",
                                    monthLabel = "2026.12",
                                    overviewTitle = "다가오는 일정",
                                    count = null,
                                    filterLabels = listOf("전체", "발매"),
                                    selectedFilterIndex = 0,
                                    onFilterSelected = {},
                                )
                                Header.My -> MyPageHeader("같은 제목")
                                Header.Settings -> SettingsPageHeader("같은 제목", "뒤로", {})
                            }
                        }
                    }
                }
            }
        }
        listOf(0.9f, 1f, 2f).forEach { scale ->
            compose.runOnIdle { fontScale.value = scale }
            var expectedTop: Float? = null
            Header.entries.forEach { header ->
                compose.runOnIdle { selectedHeader.value = header }
                val host = compose.onNodeWithTag("header_host").getUnclippedBoundsInRoot()
                val title = compose.onNodeWithText("같은 제목").getUnclippedBoundsInRoot()
                val titleTop = (title.top - host.top).value
                val previousTop = expectedTop
                if (previousTop == null) {
                    expectedTop = titleTop
                } else {
                    assertTrue(
                        abs(titleTop - previousTop) <= 0.5f,
                        "$header title top $titleTop differs from $previousTop at scale $scale",
                    )
                }
                val titleCenter = (title.left + title.right).value / 2f
                val hostCenter = (host.left + host.right).value / 2f
                assertTrue(
                    abs(titleCenter - hostCenter) <= 0.5f,
                    "$header title must remain horizontally centered at scale $scale",
                )
            }
        }
    }

    @Test
    fun settingsBackActionStaysInsideTheHeaderWithAnAccessibleTouchTarget() {
        val fontScale = mutableStateOf(1f)
        var backCalls = 0
        compose.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(
                LocalDensity provides Density(density.density, fontScale.value),
            ) {
                ProvideLocalizedResources("ko", "KRW", "yyyy-MM-dd") {
                    GoodsPocketTheme {
                        Box(Modifier.fillMaxWidth().testTag("header_host")) {
                            SettingsPageHeader("같은 제목", "뒤로", { backCalls++ })
                        }
                    }
                }
            }
        }
        listOf(0.9f, 1f, 2f).forEachIndexed { index, scale ->
            compose.runOnIdle { fontScale.value = scale }
            val host = compose.onNodeWithTag("header_host").getUnclippedBoundsInRoot()
            val back = compose.onNodeWithContentDescription("뒤로")
            val bounds = back.getUnclippedBoundsInRoot()
            assertTrue((bounds.right - bounds.left).value >= 48f)
            assertTrue((bounds.bottom - bounds.top).value >= 48f)
            assertTrue(bounds.top >= host.top && bounds.bottom <= host.bottom)
            assertTrue(bounds.left >= host.left && bounds.right <= host.right)
            back.performClick()
            compose.runOnIdle { assertEquals(index + 1, backCalls) }
        }
    }

    private enum class Header {
        Collection,
        Events,
        My,
        Settings,
    }
}
