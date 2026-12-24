package goods.pocket.app.presentation

import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import goods.pocket.app.domain.settings.AppPreference
import goods.pocket.app.domain.settings.SettingsRepository
import goods.pocket.app.presentation.designsystem.GoodsPocketTheme
import goods.pocket.app.presentation.i18n.ProvideLocalizedResources
import goods.pocket.app.presentation.settings.SettingsRoute
import goods.pocket.app.presentation.settings.SettingsViewModel
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SettingsFeedbackTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val repository = SettingsFeedbackRepository()
    private val stored = AppPreference(currencyCode = "USD", dateFormat = "dd/MM/yyyy")

    @After
    fun close() {
        scope.cancel()
        repository.reads.close()
    }

    @Test
    fun unavailablePreferencesKeepBackReachableAndAppearOnlyAfterSuccessfulRead() {
        var backCount = 0
        showSettings { backCount++ }
        compose.onNodeWithText("설정을 불러오는 중이에요").assertIsDisplayed()
        compose.onNodeWithContentDescription("영어").assertDoesNotExist()
        compose.onNodeWithText("통화: KRW").assertDoesNotExist()

        repository.reads.trySend(Result.failure(IllegalStateException("Fixture read failure")))
        waitForText("설정을 불러오지 못했어요")
        val retry = compose.onNodeWithText("다시 불러오기")
        val header = compose.onNodeWithText("설정").fetchSemanticsNode().boundsInRoot
        assertTrue(retry.fetchSemanticsNode().boundsInRoot.top >= header.bottom)
        compose.onNodeWithContentDescription("뒤로").assertIsDisplayed().performClick()
        compose.runOnIdle { assertEquals(1, backCount) }
        compose.onNodeWithContentDescription("한국어").assertDoesNotExist()

        retry.performClick()
        retry.assertDoesNotExist()
        compose.onNodeWithText("설정을 불러오는 중이에요").assertIsDisplayed()
        compose.onNodeWithContentDescription("한국어").assertDoesNotExist()
        repository.reads.trySend(Result.success(stored))
        waitForText("통화: USD")
        compose.onNodeWithContentDescription("한국어").assertIsSelected()
        compose.runOnIdle { assertTrue(repository.attempts.isEmpty()) }
    }

    @Test
    fun headerAndSystemBackStayOnSettingsUntilLanguageWriteFinishes() {
        val writeGate = CompletableDeferred<Unit>()
        repository.firstWrite = { writeGate.await() }
        repository.reads.trySend(Result.success(stored))
        var backCount = 0
        showSettings { backCount++ }
        waitForText("통화: USD")
        compose.onNodeWithContentDescription("영어").performClick()
        waitForText("설정을 저장하는 중이에요")

        compose.onNodeWithContentDescription("뒤로").performClick()
        InstrumentationRegistry.getInstrumentation().sendKeyDownUpSync(KeyEvent.KEYCODE_BACK)
        compose.runOnIdle {
            assertEquals(0, backCount)
            writeGate.complete(Unit)
        }

        compose.onNodeWithContentDescription("영어").assertIsSelected()
        compose.onNodeWithContentDescription("뒤로").performClick()
        compose.runOnIdle {
            assertEquals(1, backCount)
            assertEquals(listOf(stored.copy(languageCode = "en")), repository.attempts)
        }
    }

    @Test
    fun failedLanguageWriteRetainsSelectionAndRetriesOnlyTheRequestedWrite() {
        repository.firstWrite = { error("Fixture write failure") }
        repository.reads.trySend(Result.success(stored))
        showSettings()
        waitForText("통화: USD")
        compose.onNodeWithContentDescription("영어").performClick()
        waitForText("설정을 저장하지 못했어요")
        compose.onNodeWithContentDescription("한국어").assertIsSelected()
        val updated = stored.copy(languageCode = "en")
        compose.runOnIdle { assertEquals(listOf(updated), repository.attempts) }

        compose.onNodeWithText("다시 시도").performClick()
        compose.onNodeWithContentDescription("영어").assertIsSelected()
        compose.onNodeWithText("다시 시도").assertDoesNotExist()
        compose.onNodeWithText("통화: USD").assertIsDisplayed()
        compose.runOnIdle { assertEquals(listOf(updated, updated), repository.attempts) }
    }

    @Test
    fun failedReadAndLanguageWriteHaveIndependentRetries() {
        repository.firstWrite = { error("Fixture write failure") }
        repository.reads.trySend(Result.success(stored))
        showSettings()
        waitForText("통화: USD")
        repository.reads.trySend(Result.failure(IllegalStateException("Fixture read failure")))
        waitForText("설정을 불러오지 못했어요")
        compose.onNodeWithContentDescription("영어").performClick()
        waitForText("설정을 저장하지 못했어요")
        compose.onNodeWithText("다시 시도").assertIsDisplayed()
        compose.onNodeWithText("다시 불러오기").performClick()
        repository.reads.trySend(Result.success(stored))
        compose.waitUntil(5_000) {
            compose.onAllNodes(hasText("설정을 불러오지 못했어요")).fetchSemanticsNodes().isEmpty()
        }
        compose.runOnIdle { assertEquals(1, repository.attempts.size) }
        compose.onNodeWithText("다시 시도").performClick()
        compose.onNodeWithContentDescription("영어").assertIsSelected()
        compose.runOnIdle {
            assertEquals(List(2) { stored.copy(languageCode = "en") }, repository.attempts)
        }
    }

    @Test
    fun versionAndLicensesAreAvailableWithoutLoadingPreferences() {
        showSettings()
        compose.onNodeWithText("앱 버전").performScrollTo().assertIsDisplayed()
        val version = compose.activity.packageManager
            .getPackageInfo(compose.activity.packageName, 0).versionName.orEmpty()
        compose.onNodeWithText(version).assertIsDisplayed()
        compose.onNodeWithText("오픈소스 라이선스").performScrollTo().performClick()
        waitForText("Kotlin")
        InstrumentationRegistry.getInstrumentation().sendKeyDownUpSync(KeyEvent.KEYCODE_BACK)
        compose.waitUntil(5_000) { compose.onAllNodes(isDialog()).fetchSemanticsNodes().isEmpty() }
        compose.onNodeWithText("앱 버전").assertIsDisplayed()
        compose.onNodeWithText("오픈소스 라이선스").performClick()
        waitForText("Kotlin")
        compose.onNodeWithText("Kotlin").performClick()
        waitForText("Apache License", substring = true)
        compose.onNodeWithText("목록으로").performClick()
        val libraryRow = hasText("Guava ListenableFuture") and hasClickAction()
        compose.onNodeWithTag("licenses_content").performScrollToNode(libraryRow)
        compose.onNode(libraryRow).performClick()
        compose.onNodeWithText("목록으로").performClick()
        compose.onNode(libraryRow).assertIsDisplayed()
        compose.onNodeWithText("닫기").assertDoesNotExist()
        compose.onNodeWithContentDescription("닫기").assertIsDisplayed().performClick()
        compose.onNodeWithText("앱 버전").assertIsDisplayed()
        compose.runOnIdle { assertTrue(repository.attempts.isEmpty()) }
    }

    private fun waitForText(text: String, substring: Boolean = false) {
        compose.waitUntil(5_000) {
            compose.onAllNodes(
                hasText(text, substring = substring),
            ).fetchSemanticsNodes().isNotEmpty()
        }
    }

    private fun showSettings(onBack: () -> Unit = {}) {
        val holder = SettingsViewModel(repository, scope)
        compose.setContent {
            GoodsPocketTheme {
                ProvideLocalizedResources("ko", "KRW", "yyyy-MM-dd") {
                    SettingsRoute(holder, onBack)
                }
            }
        }
    }
}

private class SettingsFeedbackRepository : SettingsRepository {
    val reads = Channel<Result<AppPreference>>(Channel.UNLIMITED)
    val attempts = mutableListOf<AppPreference>()
    var firstWrite: suspend () -> Unit = {}

    override fun observePreferences(): Flow<AppPreference> = reads.receiveAsFlow().map {
        it.getOrThrow()
    }

    override suspend fun getAppPreferences(): AppPreference = error("Route observes preferences")

    override suspend fun updateAppPreferences(preferences: AppPreference) {
        attempts.add(preferences)
        if (attempts.size == 1) firstWrite()
        reads.send(Result.success(preferences))
    }
}
