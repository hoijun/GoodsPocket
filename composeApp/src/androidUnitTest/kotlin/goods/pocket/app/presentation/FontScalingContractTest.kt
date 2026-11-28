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
    fun settingsHeaderKeepsReferenceHeightAtDefaultFontScale() {
        val source = source("settings/SettingsScreenComponents.kt")

        assertTrue(source.contains("LocalDensity.current.fontScale > 1f"))
        assertTrue(source.contains("Modifier.height(SettingsReferenceMetrics.HeaderHeight)"))
        assertTrue(source.contains(".then(headerHeight)"))
    }

    @Test
    fun settingsTextContainersCanGrowWithFontScale() {
        val source = source("settings/SettingsScreenComponents.kt")

        assertTrue(source.contains(".heightIn(min = SettingsReferenceMetrics.HeaderHeight)"))
        assertTrue(source.contains(".heightIn(min = SettingsReferenceMetrics.FormatRowHeight)"))
        assertFalse(source.contains(".height(SettingsReferenceMetrics.LanguageCardHeight)"))
        assertFalse(source.contains(".height(SettingsReferenceMetrics.FormatCardHeight)"))
        assertTrue(source.contains("LocalDensity.current.fontScale"))
    }

    @Test
    fun formActionsAndHeadersDoNotClipScaledText() {
        listOf(
            "QuickAddReferenceComponents.kt" to 46,
            "CollectionEntryEditorSheet.kt" to 42,
            "EventEditorSheet.kt" to 42,
        ).forEach { (file, height) ->
            val source = source("component/$file")
            assertTrue(source.contains(".heightIn(min = $height.dp)"), file)
            assertFalse(source.contains("Box(Modifier.fillMaxWidth().height("), file)
        }
    }

    @Test
    fun editorSheetsReserveNavigationPaddingOnlyWhenKeyboardIsClosed() {
        listOf("CollectionEntryEditorSheet.kt", "EventEditorSheet.kt").forEach { file ->
            val source = source("component/$file")
            assertTrue(
                source.contains("if (keyboardHeight == 0) Modifier.navigationBarsPadding()"),
                file,
            )
        }
    }

    @Test
    fun editorActionPaintKeepsReferenceSpacingWithoutDisablingMinimumTouchTargets() {
        listOf(
            "CollectionEntryEditorSheet.kt" to 11,
            "EventEditorSheet.kt" to 21,
        ).forEach { (file, bottomPadding) ->
            val source = source("component/$file")
            assertTrue(source.contains("bottom = $bottomPadding.dp"), file)
            assertFalse(source.contains("LocalMinimumInteractiveComponentSize"), file)
        }
    }

    private fun source(path: String): String = moduleDirectory
        .resolve("src/commonMain/kotlin/goods/pocket/app/presentation/$path")
        .readText()
}
