package goods.pocket.app.presentation.tutorial

import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.IntSize

class TutorialInteraction(
    val state: TutorialUiState,
    val onActionCompleted: (TutorialStep) -> Unit,
    val onSkip: () -> Unit,
    val onFinish: () -> Unit,
    val onRetrySave: () -> Unit,
    val onContinue: () -> Unit,
) {
    fun allows(target: TutorialTarget?): Boolean = !state.isActive ||
        (!state.isSaving && !state.hasSaveFailure && target != null && state.step?.target == target)
}

val LocalTutorialInteraction = staticCompositionLocalOf<TutorialInteraction?> { null }

@Composable
fun tutorialAllows(target: TutorialTarget? = null): Boolean =
    LocalTutorialInteraction.current?.allows(target) ?: true

/** Keep unrelated accessibility actions out of the active guide, without changing their appearance. */
fun Modifier.tutorialSemantics(target: TutorialTarget? = null): Modifier = composed {
    if (tutorialAllows(target)) this else clearAndSetSemantics { }
}

/** Scroll the real target into view when its step begins, using the form's existing viewport. */
fun Modifier.tutorialBringIntoView(target: TutorialTarget): Modifier = composed {
    val interaction = LocalTutorialInteraction.current
    val requester = remember { BringIntoViewRequester() }
    val active = interaction?.state?.step?.target == target
    val windowSize = LocalWindowInfo.current.containerSize
    val halo = with(LocalDensity.current) { TutorialHighlightPadding.toPx() }
    var targetSize by remember { mutableStateOf(IntSize.Zero) }
    LaunchedEffect(active, windowSize, targetSize) {
        if (active && targetSize != IntSize.Zero) {
            requester.bringIntoView(
                Rect(-halo, -halo, targetSize.width + halo, targetSize.height + halo),
            )
        }
    }
    bringIntoViewRequester(requester).onSizeChanged { targetSize = it }
}
