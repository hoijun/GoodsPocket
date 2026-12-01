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
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import goods.pocket.app.presentation.i18n.tr
import goodspocket.composeapp.generated.resources.Res
import goodspocket.composeapp.generated.resources.home_notification_label
import goodspocket.composeapp.generated.resources.ic_bell
import goodspocket.composeapp.generated.resources.ic_chevron
import goodspocket.composeapp.generated.resources.illustration_home_bookshelves
import org.jetbrains.compose.resources.painterResource

@Composable
internal fun HomeBellGlyph(modifier: Modifier = Modifier) {
    val color = MaterialTheme.colorScheme.onSurfaceVariant
    Icon(
        painterResource(Res.drawable.ic_bell),
        contentDescription = tr(Res.string.home_notification_label),
        modifier = modifier.size(30.dp),
        tint = color,
    )
}

@Composable
internal fun HomeHeroIllustration(modifier: Modifier = Modifier) {
    Image(
        painter = painterResource(Res.drawable.illustration_home_bookshelves),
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
