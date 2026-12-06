package goods.pocket.app.presentation.tutorial

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned

/** Coordinates are local to one actual Compose window, never to the tutorial state holder. */
class TutorialTargets {
    private val registrations = mutableStateMapOf<TutorialTarget, TargetRegistration>()

    fun bounds(target: TutorialTarget): Rect? = registrations[target]?.bounds

    internal fun update(target: TutorialTarget, owner: Any, coordinates: LayoutCoordinates) {
        val bounds = coordinates.takeIf { it.isAttached }?.boundsInWindow()
        if (bounds == null || bounds.isEmpty) {
            remove(target, owner)
        } else {
            registrations[target] = TargetRegistration(owner, bounds)
        }
    }

    internal fun remove(target: TutorialTarget, owner: Any) {
        if (registrations[target]?.owner === owner) registrations.remove(target)
    }
}

private data class TargetRegistration(val owner: Any, val bounds: Rect)

val LocalTutorialTargets = staticCompositionLocalOf<TutorialTargets?> { null }

@Composable
fun rememberTutorialTargets(): TutorialTargets = remember { TutorialTargets() }

fun Modifier.tutorialTarget(target: TutorialTarget): Modifier = composed {
    val targets = LocalTutorialTargets.current ?: return@composed this
    val owner = remember { Any() }
    DisposableEffect(targets, target, owner) {
        onDispose { targets.remove(target, owner) }
    }
    onGloballyPositioned { coordinates -> targets.update(target, owner, coordinates) }
}
