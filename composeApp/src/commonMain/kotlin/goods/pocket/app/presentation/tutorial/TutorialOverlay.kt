package goods.pocket.app.presentation.tutorial

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import goods.pocket.app.presentation.i18n.tr
import goodspocket.composeapp.generated.resources.Res
import goodspocket.composeapp.generated.resources.tutorial_continue_save
import goodspocket.composeapp.generated.resources.tutorial_progress
import goodspocket.composeapp.generated.resources.tutorial_retry
import goodspocket.composeapp.generated.resources.tutorial_save_failed
import goodspocket.composeapp.generated.resources.tutorial_skip
import goodspocket.composeapp.generated.resources.tutorial_start
import kotlin.math.roundToInt

internal val TutorialScrim: Color = Color.Black.copy(alpha = 0.58f)
internal val TutorialHighlightPadding: Dp = 3.dp

private val TutorialSurface = Color(0xFFFFFCF8)
private val TutorialInk = Color(0xFF202838)
private val TutorialMuted = Color(0xFF8A8F9B)
private val TutorialOrange = Color(0xFFFF7445)

/** Draw above content in the same window as [targets], preserving the original target's input. */
@Composable
fun TutorialOverlay(
    step: TutorialStep,
    targets: TutorialTargets,
    onSkip: () -> Unit,
    onFinish: () -> Unit,
    modifier: Modifier = Modifier,
    isBusy: Boolean = false,
    hasSaveFailure: Boolean = false,
    onRetrySave: () -> Unit = {},
    onContinue: () -> Unit = {},
) {
    var origin by remember { mutableStateOf(Offset.Zero) }
    var cardSize by remember { mutableStateOf(Size.Zero) }
    val density = LocalDensity.current
    val target = step.target
    val windowBounds = target?.let(targets::bounds)
    if (target != null && windowBounds == null) return
    BoxWithConstraints(
        modifier.fillMaxSize().onGloballyPositioned { origin = it.positionInWindow() }
            .testTag("tutorial_overlay"),
    ) {
        val width = constraints.maxWidth.toFloat()
        val height = constraints.maxHeight.toFloat()
        val viewport = Rect(0f, 0f, width, height)
        val bounds = windowBounds?.translate(-origin)?.intersect(viewport)
        if (target != null && (bounds == null || bounds.isEmpty)) return@BoxWithConstraints
        val margin = with(density) { 22.dp.toPx() }
        val gap = with(density) { 26.dp.toPx() }
        val haloPadding = with(density) { TutorialHighlightPadding.toPx() }
        val hole = bounds?.inflate(haloPadding)
        val desiredHeight = cardSize.height.takeIf { it > 0f } ?: with(density) { 136.dp.toPx() }
        val aboveSpace = hole?.let { (it.top - gap - margin).coerceAtLeast(0f) } ?: height
        val belowSpace =
            hole?.let { (height - margin - it.bottom - gap).coerceAtLeast(0f) } ?: height
        val above = hole != null &&
            when {
                aboveSpace >= desiredHeight -> true
                belowSpace >= desiredHeight -> false
                else -> aboveSpace >= belowSpace
            }
        val cardMaxHeight = if (hole ==
            null
        ) {
            height - margin * 2
        } else if (above) {
            aboveSpace
        } else {
            belowSpace
        }
        val cardTop = when {
            hole == null -> (height - cardSize.height) / 2f
            above -> hole.top - gap - cardSize.height
            else -> hole.bottom + gap
        }.coerceIn(margin, (height - margin - cardSize.height).coerceAtLeast(margin))
        val cardWidth = (width - margin * 2).coerceAtMost(with(density) { 560.dp.toPx() })
        val cardLeft = (width - cardWidth) / 2f
        val cardBounds = Rect(cardLeft, cardTop, cardLeft + cardWidth, cardTop + cardSize.height)
        val corner = with(density) { 12.dp.toPx() }
        Canvas(Modifier.fillMaxSize()) {
            val scrim = Path().apply {
                fillType = PathFillType.EvenOdd
                addRect(viewport)
                hole?.let {
                    val radius = if (target ==
                        TutorialTarget.QuickAdd
                    ) {
                        it.size.minDimension / 2f
                    } else {
                        corner
                    }
                    addRoundRect(RoundRect(it, CornerRadius(radius)))
                }
            }
            drawPath(scrim, TutorialScrim)
            bounds?.let {
                val ring = it
                val radius = if (target ==
                    TutorialTarget.QuickAdd
                ) {
                    ring.size.minDimension / 2f
                } else {
                    corner
                }
                drawRoundRect(
                    TutorialSurface,
                    topLeft = ring.topLeft,
                    size = ring.size,
                    cornerRadius = CornerRadius(radius),
                    style = Stroke(haloPadding * 2f),
                )
            }
            if (hole != null && cardSize.height > 0f) {
                val arrowHalf = with(density) { 9.dp.toPx() }
                val x = hole.center.x.coerceIn(
                    cardBounds.left + 20.dp.toPx(),
                    cardBounds.right - 20.dp.toPx(),
                )
                val y = if (above) cardBounds.bottom else cardBounds.top
                val tip = if (above) y + arrowHalf else y - arrowHalf
                drawPath(
                    Path().apply {
                        moveTo(x - arrowHalf, y)
                        lineTo(x, tip)
                        lineTo(x + arrowHalf, y)
                        close()
                    },
                    TutorialSurface,
                )
            }
        }
        val allowedTouches = if (isBusy || hasSaveFailure) {
            emptyList()
        } else {
            listOfNotNull(
                bounds,
                targets.bounds(
                    TutorialTarget.QuickAddHeader,
                )?.translate(-origin)?.intersect(viewport),
            )
        }
        TutorialTouchBlockers(allowedTouches, viewport)
        TutorialCard(
            step = step,
            isBusy = isBusy,
            hasSaveFailure = hasSaveFailure,
            onSkip = onSkip,
            onFinish = onFinish,
            onRetrySave = onRetrySave,
            onContinue = onContinue,
            modifier = Modifier.offset { IntOffset(cardLeft.roundToInt(), cardTop.roundToInt()) }
                .width(with(density) { cardWidth.toDp() })
                .graphicsLayer { alpha = if (cardSize.height > 0f) 1f else 0f }
                .onSizeChanged { cardSize = Size(it.width.toFloat(), it.height.toFloat()) },
            maxHeight = with(density) { cardMaxHeight.toDp() },
        )
    }
}

@Composable
private fun TutorialTouchBlockers(allowed: List<Rect>, viewport: Rect) {
    // The original header remains draggable; only highlighted controls remain clickable.
    val regions = allowed.fold(listOf(viewport)) { blocked, hole ->
        blocked.flatMap { region ->
            val overlap = region.intersect(hole)
            if (overlap.isEmpty) {
                listOf(region)
            } else {
                listOf(
                    Rect(region.left, region.top, region.right, overlap.top),
                    Rect(region.left, overlap.bottom, region.right, region.bottom),
                    Rect(region.left, overlap.top, overlap.left, overlap.bottom),
                    Rect(overlap.right, overlap.top, region.right, overlap.bottom),
                ).filterNot { it.isEmpty }
            }
        }
    }
    val density = LocalDensity.current
    regions.filterNot { it.isEmpty }.forEach { region ->
        Box(
            Modifier.offset { IntOffset(region.left.roundToInt(), region.top.roundToInt()) }
                .size(with(density) { region.width.toDp() }, with(density) { region.height.toDp() })
                .clearAndSetSemantics { }
                .pointerInput(Unit) {
                    awaitEachGesture {
                        awaitFirstDown(requireUnconsumed = false).consume()
                        do {
                            val event = awaitPointerEvent()
                            event.changes.forEach { it.consume() }
                        } while (event.changes.any { it.pressed })
                    }
                },
        )
    }
}

@Composable
private fun TutorialCard(
    step: TutorialStep,
    isBusy: Boolean,
    hasSaveFailure: Boolean,
    onSkip: () -> Unit,
    onFinish: () -> Unit,
    onRetrySave: () -> Unit,
    onContinue: () -> Unit,
    modifier: Modifier,
    maxHeight: androidx.compose.ui.unit.Dp,
) {
    val copy = tutorialCopy(step)
    Surface(
        modifier = modifier.heightIn(max = maxHeight.coerceAtLeast(48.dp))
            .testTag("tutorial_card").semantics { liveRegion = LiveRegionMode.Polite },
        shape = RoundedCornerShape(16.dp),
        color = TutorialSurface,
        contentColor = TutorialInk,
        border = BorderStroke(1.dp, Color(0xFFEFEDEC)),
        shadowElevation = 1.dp,
    ) {
        Box {
            Column(
                Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
                    .padding(start = 20.dp, end = 20.dp, top = 15.dp, bottom = 25.dp),
            ) {
                Text(
                    tr(Res.string.tutorial_progress, step.ordinal + 1, TutorialStep.entries.size),
                    color = TutorialMuted,
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                    modifier = Modifier.padding(bottom = 9.dp),
                )
                Text(
                    copy.title,
                    fontWeight = FontWeight.Bold,
                    fontSize = 19.sp,
                    lineHeight = 24.sp,
                    modifier = Modifier.semantics { heading() }.padding(bottom = 4.dp),
                )
                Text(copy.body, fontSize = 14.sp, lineHeight = 22.sp)
                if (isBusy) {
                    CircularProgressIndicator(
                        Modifier.padding(top = 12.dp).size(24.dp),
                        color = TutorialOrange,
                        strokeWidth = 2.dp,
                    )
                }
                if (hasSaveFailure) {
                    Column(
                        Modifier.padding(top = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(tr(Res.string.tutorial_save_failed), color = TutorialOrange)
                        TextButton(onRetrySave, Modifier.testTag("tutorial_retry")) {
                            Text(tr(Res.string.tutorial_retry), color = TutorialOrange)
                        }
                        TextButton(onContinue, Modifier.testTag("tutorial_continue")) {
                            Text(tr(Res.string.tutorial_continue_save), color = TutorialOrange)
                        }
                    }
                } else if (step == TutorialStep.Finish) {
                    Button(
                        onClick = onFinish,
                        enabled = !isBusy,
                        modifier = Modifier.fillMaxWidth().padding(top = 12.dp)
                            .testTag("tutorial_finish"),
                    ) { Text(tr(Res.string.tutorial_start)) }
                }
            }
            TextButton(
                onClick = onSkip,
                enabled = !isBusy && !hasSaveFailure,
                modifier = Modifier.align(Alignment.TopEnd).padding(top = 2.dp, end = 18.dp)
                    .testTag("tutorial_skip"),
                contentPadding = PaddingValues(0.dp),
            ) {
                Text(tr(Res.string.tutorial_skip), color = TutorialOrange, fontSize = 12.sp)
            }
        }
    }
}
