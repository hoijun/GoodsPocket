package goods.pocket.app.presentation

import android.os.Build
import android.view.View
import androidx.activity.ComponentActivity
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.ViewRootForTest
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import goods.pocket.app.presentation.common.async.CommandState
import goods.pocket.app.presentation.component.SheetFormBody
import goods.pocket.app.presentation.component.SheetSubmitButton
import goods.pocket.app.presentation.designsystem.GoodsPocketTheme
import goods.pocket.app.presentation.i18n.ProvideLocalizedResources
import goods.pocket.app.presentation.navigation.QuickAddTarget
import goods.pocket.app.presentation.notifications.NotificationSettingsSheet
import goods.pocket.app.presentation.notifications.NotificationSettingsUiState
import goods.pocket.app.presentation.quickadd.QuickAddReferenceSheet
import goods.pocket.app.presentation.quickadd.QuickAddSheet
import goods.pocket.app.presentation.settings.SettingsFormat
import goods.pocket.app.presentation.settings.SettingsFormatEditor
import goods.pocket.app.presentation.settings.SettingsFormatSheet
import goods.pocket.app.testing.FontScaleTestActivity
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test

class SheetFormViewportTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun headerAndFooterMoveTogetherWhenKeyboardInsetsArriveAtDifferentTimes() {
        val command = mutableStateOf(CommandState())
        lateinit var hostView: View
        lateinit var sheetView: View
        compose.setContent {
            ProvideLocalizedResources("ko", "KRW", "yyyy-MM-dd") {
                GoodsPocketTheme {
                    hostView = LocalView.current
                    QuickAddReferenceSheet(
                        canSubmit = true,
                        commandState = command.value,
                        canDismiss = true,
                        fieldSpacing = 0.dp,
                        onDismiss = {},
                        onSubmit = {},
                    ) {
                        sheetView = LocalView.current
                    }
                }
            }
        }
        compose.waitForIdle()
        val nav = compose.navigationBottom(sheetView)
        val ime = keyboardInset(sheetView)
        val safeTop = compose.runOnIdle { sheetView.safeTopInset().toFloat() }

        fun buttonBottom(view: View, keyboard: Int): Float {
            compose.applyInsets(view, nav, keyboard)
            val label = if (command.value.hasFailure) "다시 시도" else "저장"
            val button = compose.onNodeWithText(label).assertIsDisplayed().fetchSemanticsNode()
            val footer = compose.onNodeWithTag("sheet_form_footer").fetchSemanticsNode()
            return compose.runOnIdle {
                val bottom = button.boundsInWindow.bottom
                val gap = with(compose.density) { 17.dp.toPx() }
                assertEquals(gap, footer.boundsInWindow.bottom - bottom, 1f, label)
                bottom
            }
        }

        fun headerTop() = compose.onNodeWithTag("sheet_header")
            .fetchSemanticsNode().boundsInWindow.top

        val initial = buttonBottom(sheetView, 0)
        val initialTop = headerTop()
        assertEquals(initial, buttonBottom(hostView, ime), 1f)
        assertEquals(initialTop, headerTop(), 1f)
        assertEquals(initial - maxOf(0, 1 - nav), buttonBottom(sheetView, 1), 1f)
        for (bottom in listOf(nav / 2, nav)) {
            assertEquals(initial, buttonBottom(sheetView, bottom), 1f)
            assertEquals(initialTop, headerTop(), 1f)
        }

        val raisedTop = maxOf(initialTop - (ime - nav), safeTop)
        assertEquals(initial - (ime - nav), buttonBottom(sheetView, ime), 1f)
        assertEquals(raisedTop, headerTop(), 1f)
        assertEquals(initial - (ime - nav), buttonBottom(hostView, 0), 1f)
        assertEquals(raisedTop, headerTop(), 1f)

        val saveBounds = compose.onNodeWithText("저장").fetchSemanticsNode().boundsInWindow
        compose.runOnIdle { command.value = CommandState(hasFailure = true) }
        compose.onNodeWithText("저장").assertDoesNotExist()
        val retry = compose.onNodeWithText("다시 시도").assertIsDisplayed()
        assertEquals(saveBounds, retry.fetchSemanticsNode().boundsInWindow)
        assertEquals(initial - (ime - nav), buttonBottom(hostView, ime), 1f)
        assertEquals(raisedTop, headerTop(), 1f)

        // 상단에 닿기 전까지는 헤더와 버튼이 함께 이동한다.
        val travel = (ime - nav) / 10
        assertEquals(initial - travel, buttonBottom(sheetView, nav + travel), 1f)
        assertEquals(maxOf(initialTop - travel, safeTop), headerTop(), 1f)
        assertEquals(initial, buttonBottom(sheetView, nav / 2), 1f)
        assertEquals(initialTop, headerTop(), 1f)
        assertEquals(initial, buttonBottom(sheetView, 0), 1f)
        assertEquals(initial, buttonBottom(hostView, 0), 1f)
        assertEquals(initialTop, headerTop(), 1f)
    }

    @Test
    fun focusingPinnedButtonDoesNotScrollTheFields() = compose.withTouchMode(enabled = false) {
        compose.setContent {
            Column(Modifier.height(240.dp)) {
                SheetFormBody(
                    footer = { Button(onClick = {}) { Text("저장") } },
                ) {
                    repeat(10) { Text("항목 $it", Modifier.height(48.dp)) }
                }
            }
        }
        val body = compose.onNode(hasScrollAction()).fetchSemanticsNode()
        val range = body.config[SemanticsProperties.VerticalScrollAxisRange]
        val save = compose.onNodeWithText("저장").assertIsDisplayed()
        save.performSemanticsAction(SemanticsActions.RequestFocus) { it() }
        save.assertIsFocused()
        compose.runOnIdle { assertEquals(0f, range.value()) }
    }

    @Test
    fun shortViewportLetsContentAndActionScrollWithoutCoveringEachOther() {
        val height = mutableStateOf(240.dp)
        compose.setContent {
            Column(Modifier.height(height.value)) {
                SheetFormBody(
                    footer = {
                        Button(onClick = {}, modifier = Modifier.height(70.dp)) { Text("저장") }
                    },
                ) {
                    Text("첫 항목", Modifier.height(48.dp))
                    Text("마지막 항목", Modifier.height(48.dp))
                }
            }
        }
        val save = compose.onNodeWithText("저장")
        val first = compose.onNodeWithText("첫 항목")
        val last = compose.onNodeWithText("마지막 항목")
        val initialTop = save.fetchSemanticsNode().boundsInWindow.top
        compose.runOnIdle { height.value = 90.dp }
        first.assertIsDisplayed()
        save.assertIsNotDisplayed()
        last.performScrollTo().assertIsDisplayed()
        save.performScrollTo().assertIsDisplayed()
        val action = save.fetchSemanticsNode().boundsInWindow
        assertTrue(last.fetchSemanticsNode().boundsInWindow.bottom <= action.top)
        assertEquals(with(compose.density) { 70.dp.toPx() }, action.height, 1f)
        compose.runOnIdle { height.value = 240.dp }
        assertEquals(initialTop, save.fetchSemanticsNode().boundsInWindow.top, 1f)
    }

    @Test
    fun failureKeepsRetryVisibleWhenFeedbackNoLongerFitsAboveTheButton() {
        val command = mutableStateOf(CommandState())
        val height = mutableStateOf(120.dp)
        var fieldClicks = 0
        compose.setContent {
            ProvideLocalizedResources("ko", "KRW", "yyyy-MM-dd") {
                GoodsPocketTheme {
                    Column(Modifier.height(height.value)) {
                        SheetFormBody(
                            hasFailure = command.value.hasFailure,
                            footer = {
                                SheetSubmitButton(
                                    label = "저장",
                                    commandState = command.value,
                                    enabled = true,
                                    bottomPadding = 17.dp,
                                    onSubmit = { command.value = CommandState(hasFailure = true) },
                                )
                            },
                        ) {
                            repeat(10) {
                                Text(
                                    "항목 $it",
                                    Modifier.fillMaxWidth().height(48.dp)
                                        .clickable { fieldClicks++ },
                                )
                            }
                        }
                    }
                }
            }
        }
        val save = compose.onNodeWithText("저장").assertIsDisplayed()
        val initial = save.fetchSemanticsNode().boundsInWindow

        compose.onNodeWithTag("sheet_form_footer").performTouchInput {
            click(Offset(center.x, bottom - 4.dp.toPx()))
        }
        compose.runOnIdle { assertEquals(0, fieldClicks) }

        save.performClick()
        compose.onNodeWithText("작업을 완료하지 못했어요. 다시 시도해 주세요.").assertIsDisplayed()
        val retry = compose.onNodeWithText("다시 시도").assertIsDisplayed()
        assertEquals(initial, retry.fetchSemanticsNode().boundsInWindow)
        compose.onNodeWithText("항목 0").performScrollTo().assertIsDisplayed().performClick()
        compose.runOnIdle { assertEquals(1, fieldClicks) }

        compose.runOnIdle { height.value = 240.dp }
        retry.assertIsDisplayed()
        compose.runOnIdle { height.value = 120.dp }
        compose.onNodeWithText("항목 0").assertIsDisplayed()
        retry.performScrollTo().assertIsDisplayed()
    }

    @Test
    fun notificationFailureShowsMessageAndRetryWithKeyboardOpen() {
        val state = mutableStateOf(NotificationSettingsUiState(hasLoaded = true))
        var retries = 0
        compose.runOnUiThread { compose.activity.enableEdgeToEdge() }
        compose.setContent {
            ProvideLocalizedResources("ko", "KRW", "yyyy-MM-dd") {
                GoodsPocketTheme {
                    NotificationSettingsSheet(
                        state = state.value,
                        onSave = { state.value = state.value.copy(hasSaveFailure = true) },
                        onRetrySave = { retries++ },
                        onRetryLoad = {},
                        onRetrySync = {},
                        onOpenSystemSettings = {},
                        onDismiss = {},
                    )
                }
            }
        }
        val save = compose.onNodeWithText("저장")
        compose.limitBodyHeight(150.dp)
        val viewport = compose.onNodeWithTag("sheet_form_scroll").fetchSemanticsNode().boundsInRoot

        assertEquals(with(compose.density) { 150.dp.toPx() }, viewport.height, 1f)
        save.assertIsDisplayed().performClick()
        compose.onNodeWithText("알림 설정을 저장하지 못했어요. 입력한 내용은 유지돼요.").assertIsDisplayed()
        compose.onNodeWithText("다시 시도").assertIsDisplayed().performClick()
        compose.runOnIdle { assertEquals(1, retries) }
    }

    @Test
    fun formScrollsBehindSaveAreaAndLastFieldCanClearTheButton() {
        compose.setContentWithoutSystemIme {
            ProvideLocalizedResources("ko", "KRW", "yyyy-MM-dd") {
                GoodsPocketTheme {
                    QuickAddSheet(
                        target = QuickAddTarget.COLLECTION_ENTRY,
                        onTargetChange = {},
                        onDismiss = {},
                        onSubmitCollectionEntry = {},
                        onSubmitEvent = {},
                    )
                }
            }
        }
        val bodyNode = compose.onNode(hasScrollAction()).fetchSemanticsNode()
        val initialSaveNode = compose.onNodeWithText("저장").fetchSemanticsNode()
        val (body, save) = compose.runOnIdle {
            bodyNode.boundsInWindow to initialSaveNode.boundsInWindow
        }

        assertTrue(body.bottom > save.bottom, "Scroll viewport must extend through the save area")
        compose.onNode(hasScrollAction()).performSemanticsAction(SemanticsActions.ScrollBy) {
            it(0f, 100_000f)
        }
        val note = compose.onNodeWithContentDescription("메모").assertIsDisplayed()
        assertTrue(
            note.fetchSemanticsNode().boundsInWindow.bottom <= save.top,
            "Last field must scroll above the fixed save button",
        )
        note.performSemanticsAction(SemanticsActions.RequestFocus) { it() }
        val sheetView = (note.fetchSemanticsNode().root as ViewRootForTest).view
        val keyboard = keyboardInset(sheetView)
        compose.applyInsets(sheetView, compose.navigationBottom(sheetView), keyboard)
        val noteNode = note.assertIsFocused().assertIsDisplayed().fetchSemanticsNode()
        val saveNode = compose.onNodeWithText("저장").assertIsDisplayed().fetchSemanticsNode()
        // 키보드 전환 중 서로 다른 프레임의 좌표를 비교하지 않는다.
        compose.runOnIdle {
            val saveTop = saveNode.boundsInWindow.top
            assertTrue(saveTop < save.top, "IME must move the save button up")
            assertTrue(
                noteNode.boundsInWindow.bottom <= saveTop,
                "Focused last field must clear the button with IME open",
            )
        }
    }

    // 고정 동작을 검사할 때는 짧은 화면에도 폼을 표시할 공간을 남긴다.
    private fun keyboardInset(view: View): Int = compose.runOnIdle {
        minOf(with(compose.density) { 240.dp.roundToPx() }, view.rootView.height / 4)
    }
}

class LargeFontSheetFormViewportTest {
    @get:Rule val compose = createAndroidComposeRule<FontScaleTestActivity>()

    @Before
    fun useAppWindowInsets() {
        compose.runOnUiThread { compose.activity.enableEdgeToEdge() }
    }

    @Test
    fun longFeedbackAtLargeFontShowsTheWholeRetryButtonWithoutScrolling() {
        val command = mutableStateOf(CommandState())
        var submissions = 0
        compose.setContent {
            ProvideLocalizedResources("en", "USD", "yyyy-MM-dd") {
                GoodsPocketTheme {
                    Column(Modifier.width(240.dp).height(120.dp)) {
                        SheetFormBody(
                            hasFailure = command.value.hasFailure,
                            footer = {
                                SheetSubmitButton(
                                    label = "Save",
                                    commandState = command.value,
                                    enabled = true,
                                    bottomPadding = 12.dp,
                                ) {
                                    submissions++
                                    command.value = CommandState(hasFailure = true)
                                }
                            },
                        ) {
                            Text("Field", Modifier.height(160.dp))
                        }
                    }
                }
            }
        }
        compose.onNodeWithText("Save").assertIsDisplayed().performClick()
        tapFullyVisibleRetry()
        compose.runOnIdle { assertEquals(2, submissions) }
        compose.onNodeWithText("The operation could not be completed. Please try again.")
            .performScrollTo().assertIsDisplayed()
    }

    private fun tapFullyVisibleRetry(
        body: SemanticsNodeInteraction = compose.onNodeWithTag("sheet_form_scroll"),
    ) {
        val retry = compose.onNodeWithText("Retry").assertIsDisplayed()
        assertEquals(2f, retry.fetchSemanticsNode().layoutInfo.density.fontScale)
        val button = retry.getUnclippedBoundsInRoot()
        val viewport = body.fetchSemanticsNode().boundsInRoot

        with(compose.density) {
            assertTrue(button.top.toPx() >= viewport.top && button.bottom.toPx() <= viewport.bottom)
        }
        retry.performTouchInput { click() }
    }

    @Test
    fun currencyFailureKeepsRetryInShortViewport() {
        checkFormatRetry(SettingsFormat.CURRENCY, "USD")
    }

    @Test
    fun dateFailureKeepsRetryInShortViewport() {
        checkFormatRetry(SettingsFormat.DATE, "dd/MM/yyyy")
    }

    private fun checkFormatRetry(format: SettingsFormat, selected: String) {
        val command = mutableStateOf(CommandState())
        var retries = 0
        compose.setContent {
            ProvideLocalizedResources("en", "USD", "yyyy-MM-dd") {
                GoodsPocketTheme {
                    SettingsFormatSheet(
                        editor = SettingsFormatEditor(format, selected),
                        command = command.value,
                        onSelect = {},
                        onSave = { command.value = CommandState(hasFailure = true) },
                        onRetry = { retries++ },
                        onDismiss = {},
                    )
                }
            }
        }
        val save = compose.onNodeWithText("Save")
        compose.limitBodyHeight(130.dp)
        val body = compose.onNode(hasScrollAction())
        val viewport = body.fetchSemanticsNode()
        val range = viewport.config[SemanticsProperties.VerticalScrollAxisRange]

        assertEquals(with(compose.density) { 130.dp.toPx() }, viewport.boundsInRoot.height, 1f)
        assertTrue(range.maxValue() > 0)
        save.performScrollTo().assertIsDisplayed().performClick()
        tapFullyVisibleRetry(body)
        compose.runOnIdle { assertEquals(1, retries) }
        compose.onNodeWithText("Couldn’t save preferences").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText(selected).performScrollTo().assertIsDisplayed()
    }

    @Test
    fun notificationRetryFitsBelowLongFeedbackWithLargeFontAndKeyboard() {
        val state = mutableStateOf(NotificationSettingsUiState(hasLoaded = true))
        var retries = 0
        compose.setContent {
            ProvideLocalizedResources("en", "USD", "yyyy-MM-dd") {
                GoodsPocketTheme {
                    NotificationSettingsSheet(
                        state = state.value,
                        onSave = { state.value = state.value.copy(hasSaveFailure = true) },
                        onRetrySave = { retries++ },
                        onRetryLoad = {},
                        onRetrySync = {},
                        onOpenSystemSettings = {},
                        onDismiss = {},
                    )
                }
            }
        }
        val save = compose.onNodeWithText("Save")
        compose.limitBodyHeight(130.dp)
        save.assertIsDisplayed().performClick()
        val footer = compose.onNodeWithTag("sheet_form_footer").fetchSemanticsNode()
        val viewport = compose.onNodeWithTag("sheet_form_scroll").fetchSemanticsNode().boundsInRoot

        assertEquals(with(compose.density) { 130.dp.toPx() }, viewport.height, 1f)
        assertTrue(footer.size.height > viewport.height)
        tapFullyVisibleRetry()
        compose.runOnIdle { assertEquals(1, retries) }
        compose.onNodeWithText("Could not save notification settings. Your changes have been kept.")
            .performScrollTo().assertIsDisplayed()
    }
}

private fun ComposeTestRule.limitBodyHeight(height: Dp) {
    val header = onNodeWithTag("sheet_header").fetchSemanticsNode()
    val view = (header.root as ViewRootForTest).view
    val keyboard = runOnIdle {
        val body = with(density) { height.roundToPx() }

        view.rootView.height - view.safeTopInset() - header.size.height - body
    }

    applyInsets(view, navigationBottom(view), keyboard)
}

private fun View.safeTopInset(): Int {
    val types = WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout()
    return checkNotNull(ViewCompat.getRootWindowInsets(this)).getInsets(types).top
}

private fun ComposeTestRule.navigationBottom(view: View): Int = runOnIdle {
    val insets = checkNotNull(ViewCompat.getRootWindowInsets(view))
    insets.getInsetsIgnoringVisibility(WindowInsetsCompat.Type.navigationBars()).bottom
}

private fun ComposeTestRule.applyInsets(view: View, nav: Int, keyboard: Int) {
    runOnIdle {
        val original = checkNotNull(ViewCompat.getRootWindowInsets(view))
        // API 29 이하에서는 하단 시스템 영역이 내비게이션과 키보드를 함께 나타낸다.
        val bottom = if (Build.VERSION.SDK_INT < 30) maxOf(nav, keyboard) else nav
        val insets = WindowInsetsCompat.Builder(original)
            .setInsets(WindowInsetsCompat.Type.navigationBars(), Insets.of(0, 0, 0, bottom))
            .setInsets(WindowInsetsCompat.Type.ime(), Insets.of(0, 0, 0, keyboard))
            .setVisible(WindowInsetsCompat.Type.ime(), keyboard > 0)
            .build()

        if (Build.VERSION.SDK_INT < 30) {
            // AndroidX가 창에 인셋을 다시 요청해도 같은 단계의 값을 유지한다.
            ViewCompat.setOnApplyWindowInsetsListener(view.parent as View) { _, _ -> insets }
            ViewCompat.setWindowInsetsAnimationCallback(view, null)
        }
        ViewCompat.dispatchApplyWindowInsets(view, insets)
    }
}
