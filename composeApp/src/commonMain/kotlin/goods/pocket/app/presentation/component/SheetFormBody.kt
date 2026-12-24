package goods.pocket.app.presentation.component

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.BringIntoViewSpec
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun ColumnScope.SheetFormBody(
    hasFailure: Boolean = false,
    horizontalPadding: Dp = 20.dp,
    topPadding: Dp = 0.dp,
    containerColor: Color = Color(0xFFFFFCF8),
    verticalArrangement: Arrangement.Vertical = Arrangement.Top,
    footer: @Composable ColumnScope.() -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
        var footerHeightPx by remember { mutableIntStateOf(0) }

        // 입력란 하나가 들어가지 않으면 하단 동작도 본문과 함께 스크롤한다.
        val footerHeight = with(LocalDensity.current) { footerHeightPx.toDp() }
        val pinned = maxHeight >= footerHeight + 48.dp
        val covered = if (pinned) footerHeightPx else 0
        val focusScroll = remember(covered) {
            object : BringIntoViewSpec {
                override fun calculateScrollDistance(
                    offset: Float,
                    size: Float,
                    containerSize: Float,
                ) = super.calculateScrollDistance(offset, size, containerSize - covered)
            }
        }

        val scroll = rememberScrollState()
        val actions = Modifier.fillMaxWidth().background(containerColor)
            .onSizeChanged { footerHeightPx = it.height }.testTag("sheet_form_footer")

        // 오류로 하단 영역이 커지면 재시도 버튼을 보여 준다. 키보드 전환만으로 편집 중인 항목을 벗어나지 않는다.
        if (hasFailure) {
            LaunchedEffect(footerHeight) {
                if (!pinned) scroll.scrollTo(scroll.maxValue)
            }
        }

        CompositionLocalProvider(LocalBringIntoViewSpec provides focusScroll) {
            Column(
                Modifier.fillMaxSize()
                    .verticalScroll(scroll, overscrollEffect = null)
                    .testTag("sheet_form_scroll"),
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(
                        start = horizontalPadding,
                        end = horizontalPadding,
                        top = topPadding,
                        bottom = if (pinned) footerHeight + 12.dp else 12.dp,
                    ),
                    verticalArrangement = verticalArrangement,
                    content = content,
                )
                if (!pinned) {
                    Column(actions, content = footer)
                }
            }
        }

        if (pinned) {
            // 버튼 주변 여백을 눌러도 아래에 가려진 입력란이 선택되지 않는다.
            Column(actions.align(Alignment.BottomCenter).pointerInput(Unit) {}, content = footer)
        }
    }
}
