package goods.pocket.app.presentation

import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import goods.pocket.app.domain.settings.AppPreference
import goods.pocket.app.domain.settings.SettingsRepository
import goods.pocket.app.presentation.designsystem.GoodsPocketTheme
import goods.pocket.app.presentation.i18n.ProvideLocalizedResources
import goods.pocket.app.presentation.settings.SettingsRoute
import goods.pocket.app.presentation.settings.SettingsStateHolder
import kotlin.test.assertEquals
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SettingsFormatInteractionTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val repository = FormatInteractionRepository()

    @After
    fun close() = scope.cancel()

    @Test
    fun currencyAndDateSelectionsRequireSaveAndCancellationLeavesStoredValue() {
        val holder = SettingsStateHolder(repository, scope)
        compose.setContent {
            GoodsPocketTheme {
                ProvideLocalizedResources("ko", "KRW", "yyyy-MM-dd") {
                    SettingsRoute(holder, onBack = {})
                }
            }
        }
        waitForText("통화: KRW")
        compose.onNodeWithText("통화: KRW").performClick()
        compose.onNodeWithText("USD").performClick().assertIsSelected()
        compose.runOnIdle { assertEquals("KRW", repository.stored.value.currencyCode) }
        InstrumentationRegistry.getInstrumentation().sendKeyDownUpSync(KeyEvent.KEYCODE_BACK)
        compose.onNodeWithText("USD").assertIsSelected()
        compose.onNodeWithText("취소").assertDoesNotExist()
        compose.onNodeWithContentDescription("닫기").assertIsDisplayed().performClick()
        compose.onNodeWithText("통화: KRW").assertIsDisplayed().performClick()
        compose.onNodeWithText("USD").performClick()
        compose.onNodeWithText("저장").performScrollTo().performClick()
        waitForText("통화: USD")
        compose.onNodeWithText("날짜 형식: yyyy-MM-dd").performClick()
        compose.onNodeWithText("dd/MM/yyyy").performClick().assertIsSelected()
        compose.runOnIdle { assertEquals("yyyy-MM-dd", repository.stored.value.dateFormat) }
        compose.onNodeWithText("저장").performScrollTo().performClick()
        waitForText("날짜 형식: dd/MM/yyyy")
        compose.runOnIdle {
            assertEquals(
                AppPreference(currencyCode = "USD", dateFormat = "dd/MM/yyyy"),
                repository.stored.value,
            )
        }
    }

    private fun waitForText(text: String) {
        compose.waitUntil(5_000) {
            compose.onAllNodes(hasText(text)).fetchSemanticsNodes().isNotEmpty()
        }
    }
}

private class FormatInteractionRepository : SettingsRepository {
    val stored = MutableStateFlow(AppPreference())
    override fun observePreferences(): Flow<AppPreference> = stored
    override suspend fun getAppPreferences(): AppPreference = stored.value
    override suspend fun updateAppPreferences(preferences: AppPreference) {
        stored.value = preferences
    }
}
