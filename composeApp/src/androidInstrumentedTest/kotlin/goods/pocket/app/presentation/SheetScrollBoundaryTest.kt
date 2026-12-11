package goods.pocket.app.presentation

import android.util.Log
import androidx.activity.ComponentActivity
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeWithVelocity
import androidx.test.ext.junit.runners.AndroidJUnit4
import goods.pocket.app.presentation.designsystem.GoodsPocketTheme
import goods.pocket.app.presentation.i18n.ProvideLocalizedResources
import goods.pocket.app.presentation.navigation.QuickAddTarget
import goods.pocket.app.presentation.quickadd.QuickAddSheet
import kotlin.math.abs
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SheetScrollBoundaryTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun bottomFlingKeepsSheetHeaderAndSaveButtonStationaryThroughoutAnimation() {
        compose.setContent {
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
        val body = compose.onNode(
            hasScrollAction() and hasAnyDescendant(hasContentDescription("굿즈명")),
        )
        // Reach the bottom without a fling so the baseline has no settling animation.
        body.performSemanticsAction(SemanticsActions.ScrollBy) { scrollBy ->
            scrollBy(0f, 100_000f)
        }
        compose.waitForIdle()
        val header = compose.onNodeWithText("빠른 추가")
        val save = compose.onNodeWithText("저장")
        // Keep node references: fetching nodes synchronizes with Espresso, which can wait on the
        // paused fling. Read their coordinates directly on the UI thread while sampling instead.
        val headerNode = header.fetchSemanticsNode()
        val saveNode = save.fetchSemanticsNode()
        val initialHeader = headerNode.boundsInWindow
        val initialSave = saveNode.boundsInWindow
        val headerSamples = mutableListOf<Rect>()
        val saveSamples = mutableListOf<Rect>()

        Log.i("SheetScrollBoundaryTest", "Starting bottom fling from header=$initialHeader")
        compose.mainClock.autoAdvance = false
        try {
            body.performTouchInput {
                swipeWithVelocity(
                    start = Offset(centerX, height * 0.8f),
                    end = Offset(centerX, height * 0.2f),
                    endVelocity = 7_000f,
                )
            }
            Log.i("SheetScrollBoundaryTest", "Sampling bottom-fling animation frames")
            repeat(60) {
                compose.mainClock.advanceTimeByFrame()
                compose.runOnUiThread {
                    headerSamples += headerNode.boundsInWindow
                    saveSamples += saveNode.boundsInWindow
                }
            }
        } finally {
            compose.mainClock.autoAdvance = true
        }

        Log.i(
            "SheetScrollBoundaryTest",
            "Header baseline=$initialHeader, top samples=${headerSamples.map { it.top }}; " +
                "save baseline=$initialSave, top samples=${saveSamples.map { it.top }}",
        )
        assertStationary(initialHeader, headerSamples, "Sheet header")
        assertStationary(initialSave, saveSamples, "Save button")
    }

    private fun assertStationary(initial: Rect, samples: List<Rect>, element: String) {
        val maximumMovement = samples.maxOf { sample ->
            maxOf(
                abs(initial.left - sample.left),
                abs(initial.top - sample.top),
                abs(initial.right - sample.right),
                abs(initial.bottom - sample.bottom),
            )
        }
        assertTrue(
            maximumMovement <= 1f,
            "$element moved $maximumMovement px when flinging at the bottom: " +
                "baseline=$initial, samples=$samples",
        )
    }
}
