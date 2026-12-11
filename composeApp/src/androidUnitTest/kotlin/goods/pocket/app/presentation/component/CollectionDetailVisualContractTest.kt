package goods.pocket.app.presentation.component

import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import goods.pocket.app.presentation.collection.detail.CollectionDetailReferenceMetrics
import kotlin.test.Test
import kotlin.test.assertEquals

class CollectionDetailVisualContractTest {
    @Test
    fun `detail sheet accommodates actions while media and metadata retain reference dimensions`() {
        assertEquals(634.dp, CollectionDetailReferenceMetrics.SheetHeight)
        assertEquals(24.dp, CollectionDetailReferenceMetrics.SheetCornerRadius)
        assertEquals(29.dp, CollectionDetailReferenceMetrics.HorizontalPadding)
        assertEquals(257.dp, CollectionDetailReferenceMetrics.MediaHeight)
        assertEquals(8.dp, CollectionDetailReferenceMetrics.MediaContentGap)
        assertEquals(10.dp, CollectionDetailReferenceMetrics.BadgeTitleGap)
        assertEquals(3.dp, CollectionDetailReferenceMetrics.TitleSubtitleGap)
        assertEquals(12.dp, CollectionDetailReferenceMetrics.OwnedTitleMetadataGap)
        assertEquals(15.dp, CollectionDetailReferenceMetrics.TitleMetadataGap)
        assertEquals(14.sp, CollectionDetailReferenceMetrics.TitleFontSize)
        assertEquals(10.sp, CollectionDetailReferenceMetrics.MetadataFontSize)
        assertEquals(25.dp, CollectionDetailReferenceMetrics.MetadataRowHeight)
    }

    @Test
    fun `detail notes retain reference dimensions and actions fill their touch targets`() {
        assertEquals(42.dp, CollectionDetailReferenceMetrics.NoteHeight)
        assertEquals(6.dp, CollectionDetailReferenceMetrics.OwnedNoteTopPadding)
        assertEquals(9.dp, CollectionDetailReferenceMetrics.NoteTopPadding)
        assertEquals(3.dp, CollectionDetailReferenceMetrics.NoteTextGap)
        assertEquals(48.dp, CollectionDetailReferenceMetrics.ActionHeight)
    }
}
