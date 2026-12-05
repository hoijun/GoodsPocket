package goods.pocket.app.presentation.home

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import goods.pocket.app.presentation.i18n.tr
import goodspocket.composeapp.generated.resources.Res
import goodspocket.composeapp.generated.resources.goodspocket_wordmark
import goodspocket.composeapp.generated.resources.home_brand_title
import goodspocket.composeapp.generated.resources.home_notification_label
import goodspocket.composeapp.generated.resources.ic_bell
import goodspocket.composeapp.generated.resources.ic_chevron
import goodspocket.composeapp.generated.resources.mascot_home
import org.jetbrains.compose.resources.imageResource
import org.jetbrains.compose.resources.painterResource

@Composable
internal fun HomeBrandWordmark(modifier: Modifier = Modifier) {
    val bitmap = imageResource(Res.drawable.goodspocket_wordmark)
    val painter = remember(bitmap) {
        // Display the wordmark bounds without the generated PNG's transparent canvas margins.
        BitmapPainter(bitmap, srcOffset = IntOffset(81, 192), srcSize = IntSize(2046, 327))
    }
    Image(
        painter = painter,
        contentDescription = tr(Res.string.home_brand_title),
        modifier = modifier.width(168.dp).height(30.dp),
        contentScale = ContentScale.Fit,
        alignment = Alignment.CenterStart,
    )
}

@Composable
internal fun HomeBellGlyph(modifier: Modifier = Modifier) {
    val color = MaterialTheme.colorScheme.onSurfaceVariant
    Icon(
        painterResource(Res.drawable.ic_bell),
        contentDescription = tr(Res.string.home_notification_label),
        modifier = modifier.size(24.dp),
        tint = color,
    )
}

@Composable
internal fun HomeHeroIllustration(modifier: Modifier = Modifier) {
    Image(
        painter = painterResource(Res.drawable.mascot_home),
        contentDescription = null,
        modifier = modifier,
    )
}

@Composable
internal fun HomeRecentGoodsMediaPlaceholder(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        drawRoundRect(
            color = Color(0xFFD7D2CC),
            size = size,
        )
    }
}

@Composable
internal fun HomeScheduleMediaPlaceholder(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        drawRoundRect(
            color = Color(0xFFD7D2CC),
            size = size,
        )
    }
}

@Composable
internal fun HomeViewAllChevron(modifier: Modifier = Modifier) {
    Icon(painterResource(Res.drawable.ic_chevron), null, modifier, tint = HomeMuted)
}

@Composable
internal fun HomeSpendingBars(fractions: List<Float>, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier
            .width(HomeReferenceMetrics.SpendingChartWidth)
            .height(HomeReferenceMetrics.SpendingChartHeight),
        horizontalArrangement = Arrangement.spacedBy(7.dp),
        verticalAlignment = androidx.compose.ui.Alignment.Bottom,
    ) {
        val colors = listOf(
            Color(0xFFFFE7CE),
            Color(0xFFFFA071),
            Color(0xFFFFB579),
            Color(0xFFFFEBDD),
            MaterialTheme.colorScheme.tertiary,
            Color(0xFFFFD39A),
            Color(0xFFFFEBDD),
            Color(0xFFFFDDB7),
            MaterialTheme.colorScheme.primary,
        )
        colors.zip(fractions).forEach { (color, heightFraction) ->
            Surface(
                modifier = Modifier
                    .width(7.dp)
                    .fillMaxHeight(heightFraction),
                shape = CircleShape,
                color = color,
            ) {}
        }
    }
}
