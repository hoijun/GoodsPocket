package goods.pocket.app.presentation.component

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.recalculateWindowInsets
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** 시트가 이동하기 전 고정된 다이얼로그 영역에서 안전 영역을 판정한다. */
@Composable
internal fun Modifier.sheetWindowInsets(): Modifier = fillMaxSize()
    .recalculateWindowInsets()
    .wrapContentSize(Alignment.TopCenter)
    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top))

/** 하단 안전 여백이 줄어들 때 본문이 늘어나 헤더만 먼저 움직이지 않도록 한다. */
@Composable
internal fun Modifier.sheetContentSize(maxHeight: Dp): Modifier {
    val systemBottom = WindowInsets.systemBars.union(WindowInsets.displayCutout)
        .asPaddingValues().calculateBottomPadding()
    val contentHeight = (maxHeight - systemBottom).coerceAtLeast(0.dp)

    return fillMaxWidth()
        .heightIn(max = maxHeight)
        .windowInsetsPadding(
            WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom),
        )
        .height(contentHeight)
}
