package goods.pocket.app.presentation.component

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.gestures.BringIntoViewSpec
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Let the body scroll through the footer's clear spacing, with room to reveal its last field. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun ColumnScope.SheetFormBody(
    horizontalPadding: Dp = 20.dp,
    topPadding: Dp = 0.dp,
    footerTopSpacing: Dp = 0.dp,
    verticalArrangement: Arrangement.Vertical = Arrangement.Top,
    footer: @Composable ColumnScope.() -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    var footerHeight by remember { mutableIntStateOf(0) }
    val footerPadding = with(LocalDensity.current) { footerHeight.toDp() }
    val footerTop = with(LocalDensity.current) { footerTopSpacing.toPx() }
    val focusScroll = remember(footerHeight) {
        object : BringIntoViewSpec {
            override fun calculateScrollDistance(
                offset: Float,
                size: Float,
                containerSize: Float,
            ): Float = super.calculateScrollDistance(
                offset,
                size,
                (containerSize - footerHeight).coerceAtLeast(1f),
            )
        }
    }
    Box(Modifier.weight(1f).fillMaxWidth()) {
        CompositionLocalProvider(LocalBringIntoViewSpec provides focusScroll) {
            Column(
                modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState())
                    .padding(
                        start = horizontalPadding,
                        end = horizontalPadding,
                        top = topPadding,
                        bottom = footerPadding + 12.dp,
                    ).testTag("sheet_form_scroll"),
                verticalArrangement = verticalArrangement,
                content = content,
            )
        }
        Column(
            modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                .drawBehind {
                    // Keep the save button's lower backing; only its upper blank gap stays clear.
                    val top = footerTop.coerceIn(0f, size.height)
                    drawRect(
                        color = Color(0xFFFFFCF8),
                        topLeft = Offset(0f, top),
                        size = Size(size.width, size.height - top),
                    )
                }
                .onSizeChanged { footerHeight = it.height }.testTag("sheet_form_footer"),
            content = footer,
        )
    }
}
