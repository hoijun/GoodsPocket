package goods.pocket.app.presentation

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import goods.pocket.app.domain.collection.CollectionEntry
import goods.pocket.app.domain.collection.CollectionEntryStatus
import goods.pocket.app.domain.event.Event
import goods.pocket.app.domain.event.EventType
import goods.pocket.app.presentation.collection.editor.CollectionDraft
import goods.pocket.app.presentation.collection.editor.CollectionEntryEditorSheet
import goods.pocket.app.presentation.designsystem.GoodsPocketTheme
import goods.pocket.app.presentation.events.editor.EventDraft
import goods.pocket.app.presentation.events.editor.EventEditorSheet
import goods.pocket.app.presentation.i18n.ProvideLocalizedResources
import goods.pocket.app.presentation.navigation.QuickAddTarget
import goods.pocket.app.presentation.quickadd.QuickAddSheet
import goods.pocket.app.presentation.settings.SettingsPageHeader
import goods.pocket.app.presentation.settings.SettingsScreen
import goods.pocket.app.presentation.settings.SettingsUiState
import goods.pocket.app.testing.FontScaleTestActivity
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.Test

class FontScalingBehaviorTest {
    @get:Rule
    val compose = createAndroidComposeRule<FontScaleTestActivity>()

    @Test
    fun settingsRemainReadableAndInteractiveWithEnlargedFonts() {
        val scale = mutableStateOf(1f)
        val headerTitle = mutableStateOf("Settings")
        val showCards = mutableStateOf(false)
        var headerHeight = 0
        var defaultHeaderHeight = 0
        var density = 0f
        var backs = 0
        var requestedLanguage = ""
        var licenseOpens = 0
        show(scale = { scale.value }) {
            if (showCards.value) {
                SettingsScreen(
                    appVersion = "1.0",
                    onOpenLicenses = { licenseOpens++ },
                    state = SettingsUiState(isLoading = false, hasLoaded = true),
                    onLanguageChange = { requestedLanguage = it },
                    onBack = {},
                    onRetryLoad = {},
                    onRetrySave = {},
                )
            } else {
                density = LocalDensity.current.density
                Box(
                    Modifier.testTag("settings_header_host").onSizeChanged {
                        headerHeight =
                            it.height
                    },
                ) {
                    SettingsPageHeader(headerTitle.value, "Back") { backs++ }
                }
            }
        }
        compose.runOnIdle {
            assertTrue(headerHeight >= 56 * density - 1, "Shared page header must be at least 56dp")
            defaultHeaderHeight = headerHeight
            scale.value = 2f
        }
        compose.waitForIdle()
        compose.onNodeWithText("Settings").assertTextFits()
        val enlargedTitleHeight = compose.onNodeWithText("Settings")
            .fetchSemanticsNode().layoutInfo.height
        compose.runOnIdle {
            assertTrue(
                headerHeight >= defaultHeaderHeight,
                "Enlarged text must not shrink the shared header",
            )
            assertTrue(
                headerHeight >= enlargedTitleHeight,
                "Header $headerHeight must contain measured title height $enlargedTitleHeight",
            )
        }
        val wrappingTitle = "Settings and collection preferences"
        compose.runOnIdle { headerTitle.value = wrappingTitle }
        compose.onNodeWithText(wrappingTitle).assertTextFits()
        val header = compose.onNodeWithTag("settings_header_host").fetchSemanticsNode().boundsInRoot
        val title = compose.onNodeWithText(wrappingTitle).fetchSemanticsNode().boundsInRoot
        val back = compose.onNodeWithContentDescription("Back")
        val backTouch = back.fetchSemanticsNode().touchBoundsInRoot
        compose.runOnIdle {
            assertTrue(
                headerHeight > defaultHeaderHeight,
                "Header must grow when enlarged title wraps",
            )
            assertTrue(
                title.top >= header.top && title.bottom <= header.bottom,
                "Header must contain the full title",
            )
            assertTrue(backTouch.width >= 48 * density - 1 && backTouch.height >= 48 * density - 1)
            assertTrue(backTouch.top >= header.top && backTouch.bottom <= header.bottom)
            assertTrue(backTouch.left >= header.left && backTouch.right <= header.right)
        }
        back.assertIsDisplayed().performClick()
        compose.runOnIdle {
            assertEquals(1, backs)
            showCards.value = true
        }
        compose.onNodeWithText("Language").performScrollTo().assertTextFits()
        compose.onNodeWithContentDescription("English").performScrollTo().performClick()
        compose.runOnIdle { assertEquals("en", requestedLanguage) }
        compose.onNodeWithText("Currency: KRW").performScrollTo().assertTextFits()
        compose.onNodeWithText("Date format: yyyy-MM-dd").performScrollTo().assertTextFits()
        compose.onNodeWithText("App version").performScrollTo().assertTextFits()
        compose.onNodeWithText("1.0").assertTextFits()
        compose.onNodeWithText("Open-source licenses")
            .performScrollTo().assertTextFits().performClick()
        compose.runOnIdle { assertEquals(1, licenseOpens) }
    }

    @Test
    fun enlargedFormsKeepActionsReadableAndDeliverCompleteDrafts() {
        val currentForm = mutableStateOf(Form.QUICK_ADD)
        val entry = CollectionEntry(
            id = "font-owned",
            name = "Figure",
            category = "goods",
            status = CollectionEntryStatus.OWNED,
            note = "Original memo",
            createdAt = "2026-01-01T00:00:00Z",
            updatedAt = "2026-01-01T00:00:00Z",
        )
        val event = Event(
            id = "font-event",
            title = "Release",
            targetDate = "2028-02-29",
            eventType = EventType.RELEASE,
            createdAt = "2026-01-01T00:00:00Z",
            updatedAt = "2026-01-01T00:00:00Z",
        )
        var submittedEntry: CollectionDraft? = null
        var submittedEvent: EventDraft? = null
        show {
            when (currentForm.value) {
                Form.QUICK_ADD -> QuickAddSheet(
                    target = QuickAddTarget.COLLECTION_ENTRY,
                    onTargetChange = {},
                    onDismiss = {},
                    onSubmitCollectionEntry = { submittedEntry = it },
                    onSubmitEvent = {},
                )
                Form.COLLECTION_EDITOR -> CollectionEntryEditorSheet(
                    entry = entry,
                    onDismiss = {},
                    onSave = { submittedEntry = it },
                )
                Form.EVENT_EDITOR -> EventEditorSheet(
                    event = event,
                    onDismiss = {},
                    onSave = { submittedEvent = it },
                )
            }
        }
        compose.onNodeWithText("Quick Add").assertTextFits()
        compose.onNodeWithContentDescription("Item name").performScrollTo()
            .performTextReplacement("Preview figure")
        compose.onNodeWithContentDescription("Category").performScrollTo()
            .performTextReplacement("goods")
        compose.onNodeWithText("Save").assertIsEnabled().assertTextFits().performClick()
        compose.runOnIdle {
            val draft = assertNotNull(submittedEntry)
            assertEquals("Preview figure", draft.name)
            assertEquals("goods", draft.category)
            submittedEntry = null
            currentForm.value = Form.COLLECTION_EDITOR
        }
        compose.onNodeWithText("Edit Collection").assertTextFits()
        compose.onNodeWithText("Save Changes").assertTextFits().performClick()
        compose.runOnIdle {
            val draft = assertNotNull(submittedEntry)
            assertEquals(entry.name, draft.name)
            assertEquals(entry.note, draft.note)
            currentForm.value = Form.EVENT_EDITOR
        }
        compose.onNodeWithText("Edit Event").assertTextFits()
        compose.onNodeWithText("Save Changes").assertTextFits().performClick()
        compose.runOnIdle {
            assertEquals(EventDraft(event.title, event.targetDate, event.eventType), submittedEvent)
        }
    }

    private enum class Form { QUICK_ADD, COLLECTION_EDITOR, EVENT_EDITOR }

    private fun show(scale: () -> Float = { 2f }, content: @Composable () -> Unit) {
        compose.setContent {
            val density = LocalDensity.current
            assertEquals(
                2f,
                density.fontScale,
                "Activity Compose density must receive the system font scale",
            )
            CompositionLocalProvider(LocalDensity provides Density(density.density, scale())) {
                GoodsPocketTheme {
                    ProvideLocalizedResources("en", "KRW", "yyyy-MM-dd", content)
                }
            }
        }
    }

    private fun SemanticsNodeInteraction.assertTextFits(): SemanticsNodeInteraction {
        assertIsDisplayed()
        val layouts = mutableListOf<TextLayoutResult>()
        performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
        assertTrue(layouts.isNotEmpty())
        layouts.forEach { layout ->
            val paragraph = layout.multiParagraph
            val diagnostic = "text=${layout.layoutInput.text.text}, size=${layout.size}, " +
                "paragraph=${paragraph.width}x${paragraph.height}, " +
                "constraints=${layout.layoutInput.constraints}, " +
                "fontScale=${layout.layoutInput.density.fontScale}, " +
                "fontSize=${layout.layoutInput.style.fontSize}, " +
                "lineHeight=${layout.layoutInput.style.lineHeight}"
            assertEquals(2f, layout.layoutInput.density.fontScale, diagnostic)
            // Intrinsic text can reuse a wider paragraph; inspect painted lines instead.
            assertTrue(paragraph.height <= layout.size.height + 1f, diagnostic)
            assertEquals(
                layout.layoutInput.text.length,
                layout.getLineEnd(layout.lineCount - 1),
                diagnostic,
            )
            for (line in 0 until layout.lineCount) {
                val left = layout.getLineLeft(line)
                val right = layout.getLineRight(line)
                val lineDiagnostic = "$diagnostic, line=$line, left=$left, right=$right"
                assertTrue(left >= -1f, lineDiagnostic)
                assertTrue(right <= layout.size.width + 1f, lineDiagnostic)
                assertFalse(layout.isLineEllipsized(line), lineDiagnostic)
            }
        }

        return this
    }
}
