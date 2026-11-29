package goods.pocket.app.presentation.component

import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.test.Test
import kotlin.test.assertEquals

class CollectionDetailVisualContractTest {
    @Test
    fun `detail media and metadata retain their reference dimensions`() {
        assertEquals(602.dp, CollectionDetailReferenceMetrics.SheetHeight)
        assertEquals(24.dp, CollectionDetailReferenceMetrics.SheetCornerRadius)
        assertEquals(40.dp, CollectionDetailReferenceMetrics.HeaderHeight)
        assertEquals(29.dp, CollectionDetailReferenceMetrics.HorizontalPadding)
        assertEquals(257.dp, CollectionDetailReferenceMetrics.MediaHeight)
        assertEquals(8.dp, CollectionDetailReferenceMetrics.MediaContentGap)
        assertEquals(16.dp, CollectionDetailReferenceMetrics.CloseIconSize)
        assertEquals(10.dp, CollectionDetailReferenceMetrics.BadgeTitleGap)
        assertEquals(3.dp, CollectionDetailReferenceMetrics.TitleSubtitleGap)
        assertEquals(12.dp, CollectionDetailReferenceMetrics.OwnedTitleMetadataGap)
        assertEquals(15.dp, CollectionDetailReferenceMetrics.TitleMetadataGap)
        assertEquals(14.sp, CollectionDetailReferenceMetrics.TitleFontSize)
        assertEquals(10.sp, CollectionDetailReferenceMetrics.MetadataFontSize)
        assertEquals(25.dp, CollectionDetailReferenceMetrics.MetadataRowHeight)
    }

    @Test
    fun `detail notes and action faces retain their reference dimensions`() {
        assertEquals(42.dp, CollectionDetailReferenceMetrics.NoteHeight)
        assertEquals(6.dp, CollectionDetailReferenceMetrics.OwnedNoteTopPadding)
        assertEquals(9.dp, CollectionDetailReferenceMetrics.NoteTopPadding)
        assertEquals(3.dp, CollectionDetailReferenceMetrics.NoteTextGap)
        assertEquals(5.dp, CollectionDetailReferenceMetrics.ActionTopGap)
        assertEquals(38.dp, CollectionDetailReferenceMetrics.ActionHeight)
    }
}
