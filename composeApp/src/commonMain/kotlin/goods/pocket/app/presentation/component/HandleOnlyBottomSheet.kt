package goods.pocket.app.presentation.component

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ModalBottomSheetProperties
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import goods.pocket.app.presentation.i18n.tr
import goods.pocket.app.presentation.tutorial.TutorialTarget
import goods.pocket.app.presentation.tutorial.tutorialAllows
import goods.pocket.app.presentation.tutorial.tutorialSemantics
import goods.pocket.app.presentation.tutorial.tutorialTarget
import goodspocket.composeapp.generated.resources.Res
import goodspocket.composeapp.generated.resources.action_close
import goodspocket.composeapp.generated.resources.ic_close
import goodspocket.composeapp.generated.resources.sheet_handle_close
import kotlin.math.roundToInt
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.painterResource

private class HandleDrag(val modifier: Modifier, val close: () -> Unit, val enabled: Boolean)
private val LocalHandleDrag = staticCompositionLocalOf<HandleDrag> { error("Missing sheet owner") }
private val LocalHeaderOwnsDrag = staticCompositionLocalOf { false }

/** Body scroll never feeds residual fling velocity into the sheet's expanded anchor. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun HandleOnlyBottomSheet(
    onDismissRequest: () -> Unit,
    canDismiss: Boolean = true,
    dragHandle: (@Composable () -> Unit)? = { SheetDismissHeader() },
    shape: Shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
    containerColor: Color = MaterialTheme.colorScheme.surface,
    contentColor: Color = MaterialTheme.colorScheme.onSurface,
    scrimColor: Color = Color.Black.copy(alpha = 0.32f),
    tonalElevation: Dp = 0.dp,
    contentWindowInsets: @Composable () -> WindowInsets = { WindowInsets.safeDrawing },
    content: @Composable ColumnScope.() -> Unit,
) {
    val scope = rememberCoroutineScope()
    val currentDismiss by rememberUpdatedState(onDismissRequest)
    val currentCanDismiss by rememberUpdatedState(canDismiss)
    val threshold = with(LocalDensity.current) { 64.dp.toPx() }
    var offset by remember { mutableFloatStateOf(0f) }
    var height by remember { mutableIntStateOf(1) }
    var animation by remember { mutableStateOf<Job?>(null) }
    LaunchedEffect(canDismiss) {
        if (!canDismiss) {
            animation?.cancel()
            offset = 0f
        }
    }
    val drag = Modifier.draggable(
        state = rememberDraggableState { delta ->
            offset =
                (offset + delta).coerceIn(0f, height.toFloat())
        },
        orientation = Orientation.Vertical,
        enabled = canDismiss,
        onDragStarted = { animation?.cancel() },
        onDragStopped = { velocity ->
            animation = scope.launch {
                val dismiss = currentCanDismiss && (offset >= threshold || velocity > 1000f)
                val motion = Animatable(offset)
                motion.animateTo(if (dismiss) height.toFloat() else 0f) { offset = value }
                if (dismiss && currentCanDismiss) currentDismiss()
            }
        },
    )
    ModalBottomSheet(
        onDismissRequest = { if (currentCanDismiss) currentDismiss() },
        modifier = Modifier.offset { IntOffset(0, offset.roundToInt()) }
            .onSizeChanged { height = it.height }.testTag("handle_only_sheet"),
        sheetState = rememberModalBottomSheetState(
            skipPartiallyExpanded = true,
            confirmValueChange = { it != SheetValue.Hidden || currentCanDismiss },
        ),
        sheetGesturesEnabled = false,
        properties = ModalBottomSheetProperties(
            shouldDismissOnBackPress = true,
            shouldDismissOnClickOutside = false,
        ),
        dragHandle = null,
        shape = shape,
        containerColor = containerColor,
        contentColor = contentColor,
        scrimColor = scrimColor,
        tonalElevation = tonalElevation,
        contentWindowInsets = contentWindowInsets,
    ) {
        CompositionLocalProvider(
            LocalHandleDrag provides
                HandleDrag(drag, { if (currentCanDismiss) currentDismiss() }, canDismiss),
        ) {
            dragHandle?.invoke()
            content()
        }
    }
}

@Composable
internal fun SheetDismissHandle(
    modifier: Modifier = Modifier,
    barWidth: Dp = 43.dp,
    barHeight: Dp = 5.dp,
    topPadding: Dp = 11.dp,
) {
    val drag = LocalHandleDrag.current
    val label = tr(Res.string.sheet_handle_close)
    Box(
        modifier = modifier.size(width = 72.dp, height = 48.dp)
            .then(if (LocalHeaderOwnsDrag.current) Modifier else drag.modifier)
            .testTag("sheet_dismiss_handle").semantics {
                contentDescription = label
                role = Role.Button
                if (!drag.enabled) disabled()
                onClick(label) {
                    if (drag.enabled) drag.close()
                    drag.enabled
                }
            },
        contentAlignment = Alignment.TopCenter,
    ) {
        Box(
            Modifier.padding(top = topPadding).width(barWidth).height(barHeight)
                .clip(RoundedCornerShape(3.dp)).background(Color(0xFFC8C9CC)),
        )
    }
}

@Composable
internal fun SheetDismissHeader(
    modifier: Modifier = Modifier,
    title: String? = null,
    tutorialTarget: TutorialTarget? = null,
) {
    val drag = LocalHandleDrag.current
    Box(
        modifier.fillMaxWidth().heightIn(min = if (title == null) 48.dp else 72.dp)
            .then(drag.modifier).testTag("sheet_header"),
    ) {
        CompositionLocalProvider(LocalHeaderOwnsDrag provides true) {
            SheetDismissHandle(Modifier.align(Alignment.TopCenter).tutorialSemantics())
        }
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp)
                .padding(top = if (title == null) 0.dp else 24.dp).heightIn(min = 48.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (title != null) {
                Text(
                    text = title,
                    modifier = Modifier.weight(1f).tutorialSemantics(),
                    color = Color(0xFF202838),
                    fontSize = 22.sp,
                    lineHeight = 27.sp,
                    fontWeight = FontWeight.Bold,
                )
            } else {
                Box(Modifier.weight(1f))
            }
            IconButton(
                onClick = drag.close,
                enabled = drag.enabled && tutorialAllows(tutorialTarget),
                modifier = Modifier.size(48.dp)
                    .then(tutorialTarget?.let { Modifier.tutorialTarget(it) } ?: Modifier)
                    .tutorialSemantics(tutorialTarget),
            ) {
                Icon(
                    painterResource(Res.drawable.ic_close),
                    tr(Res.string.action_close),
                    Modifier.size(20.dp),
                    tint = Color(0xFF8A8F9B),
                )
            }
        }
    }
}
