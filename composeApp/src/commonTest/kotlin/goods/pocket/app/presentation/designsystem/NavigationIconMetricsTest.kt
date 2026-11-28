package goods.pocket.app.presentation.designsystem

import androidx.compose.ui.unit.Density
import kotlin.test.Test
import kotlin.test.assertEquals

class NavigationIconMetricsTest {
    @Test
    fun navigationArtworkKeepsItsLogicalSizeAcrossDensities() {
        for (density in listOf(1f, 2f, 2.625f, 3f, 4f)) {
            with(Density(density)) {
                assertEquals(24f * density, ImageLockedNavigationMetrics.IconSize.toPx())
            }
        }
    }
}
