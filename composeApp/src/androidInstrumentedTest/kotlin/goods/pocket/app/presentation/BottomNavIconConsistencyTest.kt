package goods.pocket.app.presentation

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.performClick
import androidx.test.platform.app.InstrumentationRegistry
import goods.pocket.app.presentation.designsystem.GoodsPocketImageLockedBottomBar
import goods.pocket.app.presentation.designsystem.GoodsPocketTheme
import goods.pocket.app.presentation.designsystem.GoodsPocketVisualTokens
import goods.pocket.app.presentation.i18n.ProvideLocalizedResources
import goods.pocket.app.presentation.navigation.AppDestination
import java.io.File
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min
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
        val beforeImage = tab.captureToImage()
        val tabBounds = tab.fetchSemanticsNode().boundsInRoot
        val labelBounds = compose.onNode(hasText(label), useUnmergedTree = true)
            .fetchSemanticsNode().boundsInRoot
        tab.performClick().assertIsSelected()
        val afterImage = tab.captureToImage()
        val before = beforeImage.toPixelMap()
        val after = afterImage.toPixelMap()
        assertEquals(before.width, after.width)
        assertEquals(before.height, after.height)
        assertEquals(tabBounds, tab.fetchSemanticsNode().boundsInRoot)
        assertEquals(
            labelBounds,
            compose.onNode(hasText(label), useUnmergedTree = true)
                .fetchSemanticsNode().boundsInRoot,
        )
        val inactive = Color(GoodsPocketVisualTokens.MUTED_INK)
        val active = Color(GoodsPocketVisualTokens.PRIMARY)
        val background = Color(GoodsPocketVisualTokens.BACKGROUND)
        val density = compose.activity.resources.displayMetrics.density
        val captureDetails = "size=${before.width}x${before.height} tab=$tabBounds " +
            "label=$labelBounds density=$density inactive=${inactive.describe()} " +
            "active=${active.describe()} background=${background.describe()}"
        // The one-dp outer border is chrome; the band above the label contains the icon.
        val iconBand = ceil(density).toInt() until (labelBounds.top - tabBounds.top).toInt()
        val inactiveContrast = background.red - inactive.red
        val activeContrast = background.blue - active.blue
        val maskError = CAPTURE_CHANNEL_ERROR / abs(inactiveContrast) +
            CAPTURE_CHANNEL_ERROR / abs(activeContrast)
        var orangePixels = 0
        for (y in 0 until before.height) {
            for (x in 0 until before.width) {
                val old = before[x, y]
                val new = after[x, y]
                if (old != new || y in iconBand) {
                    val oldCoverage = coverageInterval(old, inactive, background)
                    val newCoverage = coverageInterval(new, active, background)
                    val common = CoverageInterval(
                        max(oldCoverage.lower, newCoverage.lower),
                        min(oldCoverage.upper, newCoverage.upper),
                    )
                    // Infer the masks independently from each image's strongest tint contrast.
                    // This also checks unchanged icon pixels, so an untinted or shifted icon fails.
                    val oldMask = (background.red - old.red) / inactiveContrast
                    val newMask = (background.blue - new.blue) / activeContrast
                    val hasSameMask = abs(oldMask - newMask) <= maskError + COVERAGE_EPSILON
                    if (common.lower > common.upper + COVERAGE_EPSILON || !hasSameMask) {
                        val captures = saveCapturedImages(beforeImage, afterImage)
                        assertTrue(
                            false,
                            "$label changed silhouette at ($x, $y): old=${old.describe()} " +
                                "new=${new.describe()} oldCoverage=$oldCoverage " +
                                "newCoverage=$newCoverage common=$common " +
                                "oldMask=$oldMask newMask=$newMask maskError=$maskError; " +
                                "$captureDetails captures=$captures",
                        )
                    }
                }
                if (new.red > 0.95f && new.green < 0.6f && new.blue < 0.4f) orangePixels++
            }
        }
        assertTrue(orangePixels > 0, "Selected tab must use the primary orange")
    }

    private fun saveCapturedImages(before: ImageBitmap, after: ImageBitmap): String {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        check(context.packageName == "goods.pocket.app.qa")
        val directory = File(context.getExternalFilesDir(null), "bottom-nav-diagnostics")
        check(directory.isDirectory || directory.mkdirs())
        val name = destination.route.replace('/', '-')
        File(directory, "$name-before.png").outputStream().use { stream ->
            check(before.asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, stream))
        }
        File(directory, "$name-after.png").outputStream().use { stream ->
            check(after.asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, stream))
        }
        return directory.absolutePath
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

private fun Color.describe(): String = "#${toArgb().toUInt().toString(16).padStart(8, '0')} " +
    "rgba8=(${red * 255f},${green * 255f},${blue * 255f},${alpha * 255f}) " +
    "space=$colorSpace"

private const val CAPTURE_CHANNEL_ERROR = 1f / 255f
private const val COVERAGE_EPSILON = 0.000001f

private data class CoverageInterval(val lower: Float, val upper: Float)

private fun coverageInterval(sample: Color, tint: Color, background: Color): CoverageInterval {
    var lower = 0f
    var upper = 1f
    val pixels = floatArrayOf(sample.red, sample.green, sample.blue)
    val colors = floatArrayOf(tint.red, tint.green, tint.blue)
    val backdrop = floatArrayOf(background.red, background.green, background.blue)
    for (channel in pixels.indices) {
        val contrast = backdrop[channel] - colors[channel]
        if (abs(contrast) < COVERAGE_EPSILON) {
            if (abs(pixels[channel] - backdrop[channel]) > CAPTURE_CHANNEL_ERROR) {
                return CoverageInterval(1f, 0f)
            }
        } else {
            val coverage = (backdrop[channel] - pixels[channel]) / contrast
            // Quantizing the source and destination contributions allows one byte per sample.
            // Propagate that uncertainty through coverage instead of treating sampled red as exact.
            val error = CAPTURE_CHANNEL_ERROR / abs(contrast)
            lower = max(lower, coverage - error)
            upper = min(upper, coverage + error)
        }
    }
    return CoverageInterval(lower, upper)
}
