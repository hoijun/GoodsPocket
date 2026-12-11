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
    fun editorSheetsReserveNavigationPaddingOnlyWhenKeyboardIsClosed() {
        listOf(
            "collection/editor/CollectionEntryEditorSheet.kt",
            "events/editor/EventEditorSheet.kt",
        ).forEach { file ->
            val source = source(file)
            assertTrue(
                source.contains("if (keyboardHeight == 0) Modifier.navigationBarsPadding()"),
                file,
            )
        }
    }

    @Test
    fun editorActionPaintKeepsReferenceSpacingWithoutDisablingMinimumTouchTargets() {
        listOf(
            "collection/editor/CollectionEntryEditorSheet.kt" to 11,
            "events/editor/EventEditorSheet.kt" to 21,
        ).forEach { (file, bottomPadding) ->
            val source = source(file)
            assertTrue(source.contains("bottom = $bottomPadding.dp"), file)
            assertFalse(source.contains("LocalMinimumInteractiveComponentSize"), file)
        }
    }

    private fun source(path: String): String = moduleDirectory
        .resolve("src/commonMain/kotlin/goods/pocket/app/presentation/$path")
        .readText()
}
