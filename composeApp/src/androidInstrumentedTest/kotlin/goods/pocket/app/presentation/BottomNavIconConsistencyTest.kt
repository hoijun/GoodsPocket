package goods.pocket.app.presentation

import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.performClick
import goods.pocket.app.presentation.designsystem.GoodsPocketImageLockedBottomBar
import goods.pocket.app.presentation.designsystem.GoodsPocketTheme
import goods.pocket.app.presentation.designsystem.GoodsPocketVisualTokens
import goods.pocket.app.presentation.i18n.ProvideLocalizedResources
import goods.pocket.app.presentation.navigation.AppDestination
import kotlin.math.abs
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.Parameterized

@RunWith(Parameterized::class)
class BottomNavIconConsistencyTest(
    private val destination: AppDestination,
    private val label: String,
) {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun selectingTabChangesColorWithoutChangingItsSilhouette() {
        compose.setContent {
            var selected by remember {
                mutableStateOf(
                    if (destination ==
                        AppDestination.Home
                    ) {
                        AppDestination.My
                    } else {
                        AppDestination.Home
                    },
                )
            }
            ProvideLocalizedResources("ko", "KRW", "yyyy-MM-dd") {
                GoodsPocketTheme {
                    GoodsPocketImageLockedBottomBar(selected, { selected = it }, {})
                }
            }
        }
        val tab = compose.onNode(
            hasText(label) and SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab),
        )
        val before = tab.captureToImage().toPixelMap()
        tab.performClick().assertIsSelected()
        val after = tab.captureToImage().toPixelMap()
        assertEquals(before.width, after.width)
        assertEquals(before.height, after.height)
        val inactive = Color(GoodsPocketVisualTokens.MUTED_INK)
        val active = Color(GoodsPocketVisualTokens.PRIMARY)
        val redChange = active.red - inactive.red
        var orangePixels = 0
        for (y in 0 until before.height) {
            for (x in 0 until before.width) {
                val old = before[x, y]
                val new = after[x, y]
                val coverage = (new.red - old.red) / redChange
                // The same shape changes only by its gray-to-orange tint times pixel coverage.
                // Unchanged chrome has zero coverage; allow only 8-bit color rounding error.
                val expectedGreen = old.green + coverage * (active.green - inactive.green)
                val expectedBlue = old.blue + coverage * (active.blue - inactive.blue)
                assertTrue(
                    abs(new.green - expectedGreen) <= 2f / 255f &&
                        abs(new.blue - expectedBlue) <= 2f / 255f,
                    "$label changed silhouette at ($x, $y)",
                )
                if (new.red > 0.95f && new.green < 0.6f && new.blue < 0.4f) orangePixels++
            }
        }
        assertTrue(orangePixels > 0, "Selected tab must use the primary orange")
    }

    companion object {
        @JvmStatic
        @Parameterized.Parameters(name = "{1}")
        fun tabs(): List<Array<Any>> = listOf(
            arrayOf(AppDestination.Home, "홈"),
            arrayOf(AppDestination.Collection, "컬렉션"),
            arrayOf(AppDestination.Events, "이벤트"),
            arrayOf(AppDestination.My, "마이"),
        )
    }
}
