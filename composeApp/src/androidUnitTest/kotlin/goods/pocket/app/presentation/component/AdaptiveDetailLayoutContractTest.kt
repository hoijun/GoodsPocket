package goods.pocket.app.presentation.component

import java.io.File
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class AdaptiveDetailLayoutContractTest {
    @Test
    fun `detail actions and metadata grow with scaled or wrapped text`() {
        val collection = presentationSource("collection/detail/CollectionEntryDetailSheet.kt")
        assertTrue(
            collection.contains(".heightIn(min = CollectionDetailReferenceMetrics.ActionHeight)"),
        )
        assertFalse(collection.contains(".height(CollectionDetailReferenceMetrics.ActionHeight)"))
        assertTrue(
            collection.contains(
                ".heightIn(min = CollectionDetailReferenceMetrics.MetadataRowHeight)",
            ),
        )
        assertTrue(
            collection.contains(".heightIn(min = CollectionDetailReferenceMetrics.NoteHeight)"),
        )
        val metadataAndNote = collection.substringAfter("private fun CollectionMetadataRow(")
            .substringBefore("private fun CollectionDetailActions(")
        assertFalse(metadataAndNote.contains("maxLines = 1"))

        val event = presentationSource("events/detail/EventDetailSheet.kt")
        assertTrue(event.contains("Modifier.weight(1f).heightIn(min = 48.dp)"))
        assertFalse(event.contains("Modifier.weight(1f).height(48.dp)"))
    }

    @Test
    fun `sheet content keeps its height cap and safe areas within the dialog constraints`() {
        val sizing = presentationSource("component/SheetSizing.kt")
        assertTrue(sizing.contains(".heightIn(max = maxHeight)"))
        assertTrue(sizing.contains(".height(contentHeight)"))
        assertTrue(sizing.contains("WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom"))
        assertTrue(sizing.contains("WindowInsets.safeDrawing.only(WindowInsetsSides.Top)"))
        listOf(
            "collection/detail/CollectionEntryDetailSheet.kt" to
                "CollectionDetailReferenceMetrics.SheetHeight",
            "events/detail/EventDetailSheet.kt" to "428.dp",
            "quickadd/QuickAddReferenceComponents.kt" to "648.dp",
            "notifications/NotificationSettingsSheet.kt" to "648.dp",
        ).forEach { (name, maxHeight) ->
            val source = presentationSource(name)
            assertTrue(source.contains(".sheetWindowInsets()"), name)
            assertTrue(source.contains(".sheetContentSize($maxHeight)"), name)
        }
    }

    @Test
    fun `collection grid reserves footer space in its viewport not scroll content`() {
        val source = presentationSource("collection/CollectionScreen.kt")
        assertTrue(
            source.contains(
                "bottom = if (hasLoaded) {\n" +
                    "                        CollectionReferenceMetrics.GridBottomClearance",
            ),
        )
        assertFalse(source.contains("contentPadding = PaddingValues(bottom ="))
        assertTrue(source.contains(".clipToBounds()"))
    }
}

private fun presentationSource(path: String): String {
    val workingDirectory = File(checkNotNull(System.getProperty("user.dir")))
    val module = listOf(workingDirectory, workingDirectory.resolve("composeApp"))
        .first { it.resolve("src/commonMain").isDirectory }
    return module.resolve("src/commonMain/kotlin/goods/pocket/app/presentation/$path").readText()
}
