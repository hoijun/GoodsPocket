package goods.pocket.app.presentation

import java.io.File
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class FontScalingContractTest {
    private val moduleDirectory = File(checkNotNull(System.getProperty("user.dir"))).let { root ->
        listOf(root, root.resolve("composeApp")).first { it.resolve("src/commonMain").isDirectory }
    }

    @Test
    fun editorSheetsDelegateKeyboardAndNavigationInsetsToTheDialog() {
        listOf(
            "collection/editor/CollectionEntryEditorSheet.kt" to "648.dp",
            "events/editor/EventEditorSheet.kt" to "438.dp",
        ).forEach { (file, maxHeight) ->
            val source = source(file)
            assertTrue(source.contains(".sheetWindowInsets()"), file)
            assertTrue(source.contains(".sheetContentSize($maxHeight)"), file)
            assertFalse(source.contains("WindowInsets.ime"), file)
        }
    }

    @Test
    fun editorActionPaintKeepsReferenceSpacingWithoutDisablingMinimumTouchTargets() {
        val button = source("component/SheetSubmitButton.kt")
        assertTrue(button.contains(".padding(bottom = bottomPadding).heightIn(min = 48.dp)"))
        assertFalse(button.contains("LocalMinimumInteractiveComponentSize"))
        listOf(
            "collection/editor/CollectionEntryEditorSheet.kt" to 11,
            "events/editor/EventEditorSheet.kt" to 21,
        ).forEach { (file, bottomPadding) ->
            val source = source(file)
            assertTrue(source.contains("SheetSubmitButton("), file)
            assertTrue(source.contains("bottomPadding = $bottomPadding.dp"), file)
            assertFalse(source.contains("LocalMinimumInteractiveComponentSize"), file)
        }
    }

    private fun source(path: String): String = moduleDirectory
        .resolve("src/commonMain/kotlin/goods/pocket/app/presentation/$path")
        .readText()
}
